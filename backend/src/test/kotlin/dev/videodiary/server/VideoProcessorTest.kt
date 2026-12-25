package dev.videodiary.server

import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Runs the real ffmpeg on generated videos; storage is a local folder and the AI provider is a fake. */
class VideoProcessorTest {
    private val db = TestDatabase.dataSource
    private val videos = VideoRepository(db)
    private val accounts = AccountRepository(db, "test")
    private val state = ProcessingRepository(db)
    private val storage = Files.createTempDirectory("store")
    private val store = FolderObjectStore(storage) { storage.resolve(it).toString() }
    private val id = UUID.randomUUID()
    private var transcriptions = 0
    private var taggerFails = false
    private var knownTags = emptyList<String>()
    private val processor = VideoProcessor(
        state, store, MediaTool(),
        transcriber = { transcriptions++; TranscriptText("Planned the project", "en", "test", "test") },
        tagger = { _, _, existing ->
            knownTags = existing
            check(!taggerFails) { "tagger is down" }
            Analysis(listOf(SuggestedTag("Work", 0.9f), SuggestedTag("planning", 0.8f)), "bad")
        },
    )

    @BeforeTest
    fun clean() = TestDatabase.clean()

    private fun uploaded(ai: Boolean, sound: Boolean = true): UUID {
        val account = accounts.resolve(Identity("test", "user", null)).id
        accounts.update(account, AccountPatch(aiProcessingEnabled = ai))
        val tags = listOf("work", "22.12.2026 10:00")
        videos.create(account, NewVideo(id.toString(), "2026-12-22T08:00:00Z", 2_000, 1, "video/mp4", tags = tags))
        val file = store.path(ObjectKeys.original(account, id))
        Files.createDirectories(file.parent)
        val audio = if (sound) arrayOf("-f", "lavfi", "-i", "sine=frequency=440") else emptyArray()
        val process = ProcessBuilder(
            "ffmpeg", "-v", "error", "-f", "lavfi", "-i", "testsrc=size=1280x720:rate=30", *audio,
            "-t", "2", "-pix_fmt", "yuv420p", file.toString(),
        ).inheritIO().start()
        assertEquals(0, process.waitFor())
        videos.markUploading(account, id)
        videos.markUploaded(account, id, "x")
        return account
    }

    private fun video(account: UUID) = checkNotNull(videos.find(account, id))

    @Test
    fun theInputAndOutputOfTheAiStepsAreKeptIfAskedFor() {
        val account = uploaded(ai = true)
        val logging = VideoProcessor(
            state, store, MediaTool(), { TranscriptText("Planned the project", "en", "test", "speech") },
            { _, _, _ -> Analysis(listOf(SuggestedTag("planning", 0.8f)), "good") }, keepLog = true,
        )
        logging.process(account, id, lastAttempt = false)

        val result = AdminRepository(TestDatabase.dataSource).videos(account).single()
        assertEquals("Planned the project", result.transcript)
        assertEquals(listOf("stt", "tags"), result.log.map { it.step })
        assertEquals("language: en\nPlanned the project", result.log[0].output)
        assertEquals("speech", result.log[0].model)
        assertEquals("mood: good\nplanning (0.8)", result.log[1].output)
        assertEquals(Mood(detected = "good"), result.mood)
    }

    @Test
    fun theUsersMoodDoesNotReplaceTheDetectedOne() {
        val account = uploaded(ai = true)
        processor.process(account, id, lastAttempt = false)

        videos.update(account, id, video(account).version, VideoPatch(mood = "very_good"))
        assertEquals(Mood(detected = "bad", user = "very_good"), video(account).mood)
        videos.update(account, id, video(account).version, VideoPatch(mood = ""))
        assertEquals(Mood(detected = "bad"), video(account).mood)

        val edits = AdminRepository(TestDatabase.dataSource).videos(account).single().moodEdits
        assertEquals(listOf("very_good", null), edits.map { it.mood })
    }

    @Test
    fun withConsentAVideoGetsATranscriptAndTags() {
        val account = uploaded(ai = true)
        processor.process(account, id, lastAttempt = false)
        val video = video(account)
        assertEquals("ready", video.status)
        assertEquals(TranscriptState("ready", "en"), video.transcript)
        assertEquals(
            listOf("work" to "user", "22.12.2026 10:00" to "user", "planning" to "auto"),
            video.tags.map { it.name to it.source },
        )
        assertEquals(listOf("work"), knownTags)
        assertEquals("Planned the project", state.transcript(account, id)?.text)
        checkNotNull(store.stat(ObjectKeys.thumbnail(account, id)))
    }

    @Test
    fun withoutConsentNothingIsSentAndReprocessingAfterConsentCompletesTheVideo() {
        val account = uploaded(ai = false)
        processor.process(account, id, lastAttempt = false)
        assertEquals("ready" to "disabled", video(account).let { it.status to it.transcript.status })
        assertEquals(0, transcriptions)
        accounts.update(account, AccountPatch(aiProcessingEnabled = true))
        processor.process(account, id, lastAttempt = false)
        assertEquals("ready" to "ready", video(account).let { it.status to it.transcript.status })
    }

    @Test
    fun aRepeatedAttemptSkipsFinishedSteps() {
        val account = uploaded(ai = true)
        taggerFails = true
        assertFailsWith<IllegalStateException> { processor.process(account, id, lastAttempt = false) }
        assertEquals("processing", video(account).status)
        processor.process(account, id, lastAttempt = true)
        assertEquals("ready", video(account).status)
        taggerFails = false
        processor.process(account, id, lastAttempt = false)
        assertEquals(1, transcriptions)
        assertEquals(3, video(account).tags.size)
    }

    @Test
    fun aVideoWithoutSoundIsReadyWithoutATranscript() {
        val account = uploaded(ai = true, sound = false)
        processor.process(account, id, lastAttempt = false)
        assertEquals("ready" to "disabled", video(account).let { it.status to it.transcript.status })
        assertEquals(0, transcriptions)
    }

    @Test
    fun aBrokenFileFailsAfterTheLastAttempt() = testApplication {
        val account = uploaded(ai = true)
        Files.writeString(store.path(ObjectKeys.original(account, id)), "not a video")
        application { workerModule(processor, Maintenance(db, store), maxAttempts = 2) }
        suspend fun deliver(retry: Int) = client.post("/internal/process-video") {
            header("X-CloudTasks-TaskRetryCount", retry)
            contentType(ContentType.Application.Json)
            setBody("""{"account_id":"$account","video_id":"$id"}""")
        }.status
        assertEquals(HttpStatusCode.InternalServerError, deliver(0))
        assertEquals("processing", video(account).status)
        assertEquals(HttpStatusCode.NoContent, deliver(1))
        assertEquals("failed", video(account).status)
    }
}
