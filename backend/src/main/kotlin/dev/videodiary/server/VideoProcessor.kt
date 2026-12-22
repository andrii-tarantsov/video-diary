package dev.videodiary.server

import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.UUID
import org.slf4j.LoggerFactory

/**
 * Processes one uploaded video: audio track, thumbnail, transcript, tags.
 * Finished steps are skipped, so a repeated run continues where the previous one failed.
 */
class VideoProcessor(
    private val state: ProcessingRepository,
    private val objects: ObjectStore,
    private val media: MediaTool,
    /** Null while no AI provider is configured; transcript and tags are then skipped. */
    private val transcriber: Transcriber?,
    private val tagger: Tagger?,
) {
    private val log = LoggerFactory.getLogger(VideoProcessor::class.java)

    /**
     * Throws if a step fails and [lastAttempt] is false; the caller then repeats the whole task.
     * After the last attempt the failure is recorded and the method returns normally.
     */
    fun process(account: UUID, video: UUID, lastAttempt: Boolean) {
        val input = state.begin(account, video) ?: return
        val directory = Files.createTempDirectory("video")
        try {
            val mediaDone = attempt(video, lastAttempt) { extractMedia(account, video, input, directory) }
            if (mediaDone) attempt(video, lastAttempt) { analyse(account, video, input, directory) }
            // A failed transcript or tag step leaves the video usable.
            state.finish(video, if (mediaDone) "ready" else "failed")
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    private fun extractMedia(account: UUID, video: UUID, input: ProcessingInput, directory: Path) {
        // ffmpeg reads the original over HTTPS, so a file of up to 2 GiB is not copied into the memory of the worker.
        val source by lazy { objects.signedUrl(ObjectKeys.original(account, video), Duration.ofHours(1)) }
        step(video, "thumb", input) {
            val file = directory.resolve("thumb.jpg")
            media.extractThumbnail(source, file, Duration.ofMillis(minOf(1000, input.durationMs / 2)))
            objects.upload(ObjectKeys.thumbnail(account, video), "image/jpeg", file)
            "done"
        }
        step(video, "audio", input) {
            if (media.hasAudio(source)) {
                val file = directory.resolve("audio.m4a")
                media.extractAudio(source, file)
                objects.upload(ObjectKeys.audio(account, video), "audio/mp4", file)
                "done"
            } else {
                "skipped"
            }
        }
    }

    private fun analyse(account: UUID, video: UUID, input: ProcessingInput, directory: Path) {
        val audioKey = ObjectKeys.audio(account, video)
        // Without the user's consent nothing is sent to the AI provider.
        if (transcriber == null || tagger == null || !input.aiEnabled || objects.stat(audioKey) == null) {
            listOf("stt", "tags").filter { it !in input.done }.forEach { state.setStep(video, it, "skipped") }
            return
        }
        step(video, "stt", input) {
            val file = directory.resolve("speech.m4a")
            objects.download(audioKey, file)
            state.saveTranscript(video, transcriber.transcribe(file))
            "done"
        }
        step(video, "tags", input) {
            val text = state.transcript(account, video)?.text.orEmpty()
            val tags = if (text.isEmpty()) {
                emptyList()
            } else {
                tagger.suggest(text, input.placeName, state.frequentTags(account))
            }
            state.saveAutoTags(account, video, tags)
            "done"
        }
    }

    private fun step(video: UUID, name: String, input: ProcessingInput, block: () -> String) {
        if (name in input.done) return
        state.setStep(video, name, "running")
        try {
            state.setStep(video, name, block())
        } catch (e: Exception) {
            state.setStep(video, name, "failed", e.message ?: e.javaClass.simpleName)
            throw e
        }
    }

    private fun attempt(video: UUID, lastAttempt: Boolean, block: () -> Unit): Boolean = try {
        block()
        true
    } catch (e: Exception) {
        log.warn("Processing of {} failed, last attempt: {}", video, lastAttempt, e)
        if (!lastAttempt) throw e
        false
    }
}
