package dev.videodiary.sync

import android.content.Context
import dev.videodiary.data.SettingsStore
import dev.videodiary.domain.LiveText
import dev.videodiary.domain.ProcessingMode
import kotlinx.coroutines.TimeoutCancellationException
import dev.videodiary.domain.Recognizer
import dev.videodiary.speech.AudioTrack
import dev.videodiary.speech.PhoneSpeech
import java.io.File
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Gets the tags of a new recording in the chosen way and records how long each step took. */
internal class QuickProcessing(
    private val context: Context,
    private val settings: SettingsStore,
    private val api: ServerApi,
    private val engine: SyncEngine,
    private val speech: PhoneSpeech,
    private val chatGpt: ChatGpt,
    private val log: (String, String) -> Unit,
) {
    private val prefs = context.getSharedPreferences("processing", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(prefs.getString(RUNS, "").orEmpty().lines().filter { it.isNotEmpty() })
    val runs: StateFlow<List<String>> = state

    private val current = MutableStateFlow<String?>(null)
    val now: StateFlow<String?> = current

    fun startLive(): LiveText? {
        if (ProcessingMode.of(settings.processingMode.value) != ProcessingMode.PhoneLive) return null
        return runCatching { speech.live(Recognizer.of(settings.recognizer.value), settings.speechLanguage.value) }
            .onFailure { log("processing", "live recognition did not start: ${it.message}") }
            .getOrNull()
    }

    /** [liveText] is the recognition that ran during the recording, if one did. */
    suspend fun process(noteId: Long, liveText: LiveText?) {
        val mode = ProcessingMode.of(settings.processingMode.value)
        val recognizer = Recognizer.of(settings.recognizer.value)
        val language = settings.speechLanguage.value
        val started = System.currentTimeMillis()
        fun since(time: Long) = String.format(Locale.getDefault(), "%.1f s", (System.currentTimeMillis() - time) / 1000.0)
        val steps = mutableListOf<String>()
        var length = 0L
        fun step(name: String) {
            current.value = "${mode.label.substringBefore('.')}: $name"
        }
        log("processing", "start: ${mode.name}, ${recognizer.name}, $language")
        step("uploading the note")
        try {
            val note = checkNotNull(engine.register(noteId)) { "The recording is gone" }
            length = note.durationMs / 1000
            val file = File(note.filePath)
            when (mode) {
                ProcessingMode.Server -> {
                    step("waiting for the server")
                    waitForServer(note.uuid)
                }
                ProcessingMode.AudioFirst -> {
                    val audio = File.createTempFile("audio", ".m4a", context.cacheDir)
                    try {
                        withContext(Dispatchers.IO) { AudioTrack.copy(file, audio) }
                        steps += "audio ${audio.length() / 1024} KB"
                        step("sending the sound")
                        val result = api.sendAudio(note.uuid, audio)
                        steps += "server: speech ${result.transcriptionMs} ms, tags ${result.tagsMs} ms"
                        engine.take(note.uuid, result.video)
                    } finally {
                        audio.delete()
                    }
                }
                ProcessingMode.PhoneAfter, ProcessingMode.PhoneLive, ProcessingMode.PhoneChatGpt -> {
                    val speechStarted = System.currentTimeMillis()
                    var live: String? = null
                    step("speech to text on the phone")
                    if (liveText != null) {
                        try {
                            live = liveText.finish().ifBlank { null }
                        } catch (e: TimeoutCancellationException) {
                            steps += "live recognition did not end"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            steps += "live recognition: ${e.message.orEmpty().take(120)}"
                        }
                    }
                    if (mode == ProcessingMode.PhoneLive && live == null) steps += "no live text, read the file"
                    val text = live ?: speech.transcribe(file, recognizer, language)
                    steps += "${recognizer.label} $language: ${since(speechStarted)}, ${text.length} characters"
                    val tagsStarted = System.currentTimeMillis()
                    var analysis = RemoteAnalysis(text, language.substringBefore('-'), "${recognizer.name} $language")
                    if (mode == ProcessingMode.PhoneChatGpt && text.isNotBlank()) {
                        step("asking ChatGPT for tags")
                        val (model, json) = chatGpt.tags(api.taggingSetup(), text)
                        val tags = json.getValue("tags").jsonArray.map { it.jsonObject }.map {
                            RemoteSuggestedTag(
                                it.getValue("name").jsonPrimitive.content.trim().take(100),
                                it.getValue("confidence").jsonPrimitive.float.coerceIn(0f, 1f),
                            )
                        }.filter { it.name.isNotEmpty() }.take(10)
                        val mood = json.getValue("mood").jsonPrimitive.content.takeIf { it != "unclear" }
                        val reason = json["mood_reason"]?.jsonPrimitive?.content?.trim()?.ifEmpty { null }
                        analysis = analysis.copy(tags = tags, mood = mood, moodReason = reason)
                        steps += "ChatGPT $model"
                    }
                    step("sending the text to the server")
                    engine.take(note.uuid, api.sendAnalysis(note.uuid, analysis).video)
                    steps += "tags ${since(tagsStarted)}"
                }
            }
            add(mode, "$length s video: tags after ${since(started)}", steps)
        } catch (e: CancellationException) {
            current.value = null
            throw e
        } catch (e: Exception) {
            val reason = if (e is ApiException) "server: ${e.code}" else e.message ?: e.javaClass.simpleName
            add(mode, "$length s video: failed after ${since(started)}: ${reason.take(200)}", steps)
        }
    }

    /** Way A: the upload and the processing run as before; only the time is measured. */
    private suspend fun waitForServer(uuid: String) {
        repeat(180) {
            delay(1000)
            val video = api.video(uuid)
            if (video.transcript.status == "ready" && video.status == "ready") return
            check(video.status != "failed" && video.transcript.status !in setOf("failed", "disabled")) {
                "server processing: ${video.status}, transcript ${video.transcript.status}"
            }
        }
        error("No tags within 3 minutes; the video may be waiting for Wi-Fi")
    }

    private fun add(mode: ProcessingMode, result: String, steps: List<String>) {
        val line = "${mode.label.substringBefore('.')}. $result" + if (steps.isEmpty()) "" else " (${steps.joinToString("; ")})"
        log("processing", line)
        val lines = (listOf(line) + state.value).take(20)
        state.value = lines
        current.value = null
        prefs.edit().putString(RUNS, lines.joinToString("\n")).apply()
    }

    private companion object {
        const val RUNS = "runs"
    }
}
