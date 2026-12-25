package dev.videodiary.server

import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InsightsTest {
    private val db = TestDatabase.dataSource
    private val videos = VideoRepository(db)

    /** Two topics as the two axes of a vector. */
    private val embedder = object : Embedder {
        override val model = "test"
        var documents = 0
        private fun vector(text: String) =
            floatArrayOf(if ("dentist" in text) 1f else 0.01f, if ("garden" in text) 1f else 0.01f)

        override fun documents(texts: List<String>) = texts.map { documents++; vector(it) }
        override fun query(text: String) = vector(text)
    }

    private val insights = Insights(
        ProcessingRepository(db), SearchRepository(db), videos,
        { TranscriptText("I saw the dentist.", "en", "test", "test") },
        object : Tagger {
            override val model = "test"
            override fun suggest(text: String, placeName: String?, existing: List<String>) =
                Analysis(listOf(SuggestedTag("health", 0.9f)), "good", "A calm visit.")
        },
        { _, passages -> Answer(true, passages.first().text, listOf(1)) },
        mapOf("openai" to embedder),
        keepLog = true,
    )

    @BeforeTest
    fun clean() = TestDatabase.clean()

    private fun account(name: String) =
        AccountRepository(db, "test").resolve(Identity("test", name, "$name@example.com")).id

    private fun video(account: UUID): UUID {
        val id = UUID.randomUUID()
        videos.create(account, NewVideo(id.toString(), "2026-12-22T08:15:30Z", 1000, 10, "video/mp4"))
        return id
    }

    @Test
    fun `audio gives transcript, tags and mood before the file is uploaded`() {
        val account = account("a")
        val id = video(account)
        insights.analyseAudio(account, id, null, byteArrayOf(1))
        val stored = videos.find(account, id)!!
        assertEquals(listOf("health"), stored.tags.map { it.name })
        assertEquals("good", stored.mood.detected)
        assertEquals("A calm visit.", stored.mood.reason)
        val output = db.connection.use { c ->
            c.createStatement().executeQuery("SELECT output FROM processing_log").use { it.next(); it.getString(1) }
        }
        assertEquals("mood: good\nmood reason: A calm visit.\nhealth (0.9)", output)
        assertEquals("ready", stored.transcript.status)
        assertTrue(stored.version > 1)
    }

    @Test
    fun `a question finds the passage, answers from it and never crosses accounts`() {
        val account = account("a")
        val dentist = video(account)
        val garden = video(account)
        val other = video(account("b"))
        insights.analyseText(account, dentist, null, PhoneAnalysis("The dentist was fine.", "en", "test"))
        insights.analyseText(account, garden, null, PhoneAnalysis("I worked in the garden.", "en", "test"))
        insights.analyseText(account("b"), other, null, PhoneAnalysis("My dentist is new.", "en", "test"))

        val result = insights.ask(account, AskRequest("What about the dentist?"))
        assertEquals(listOf(dentist.toString(), garden.toString()), result.items.map { it.videoId })
        assertEquals(listOf(dentist.toString()), result.sources)
        assertEquals(2, embedder.documents)

        // Unchanged recordings are not embedded again, and a deleted one is gone.
        videos.delete(account, dentist, null)
        val after = insights.ask(account, AskRequest("What about the dentist?", answer = false))
        assertEquals(listOf(garden.toString()), after.items.map { it.videoId })
        assertEquals(2, embedder.documents)
    }

    @Test
    fun `long transcripts are cut at sentence ends`() {
        val parts = split("One two three. ".repeat(200), maxLength = 300)
        assertTrue(parts.size > 5 && parts.all { it.length <= 300 && it.endsWith(".") })
    }
}
