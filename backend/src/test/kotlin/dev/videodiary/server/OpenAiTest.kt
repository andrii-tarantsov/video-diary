package dev.videodiary.server

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenAiTest {
    private var status = 200
    private var answer = ""
    private var received = ""
    private var path = ""
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            path = exchange.requestURI.path
            received = exchange.requestBody.readBytes().decodeToString()
            val bytes = answer.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }
    private val client = OpenAiClient("key", "http://127.0.0.1:${server.address.port}")

    @AfterTest
    fun stop() = server.stop(0)

    @Test
    fun transcriptHasTextAndLanguage() {
        val audio = Files.createTempFile("audio", ".m4a").also { Files.writeString(it, "AUDIO-BYTES") }
        answer = """{"text":" Hello. ","languages":[{"code":"en"}],"usage":{}}"""
        assertEquals(TranscriptText("Hello.", "en", "openai", "gpt-transcribe"), OpenAiTranscriber(client).transcribe(audio))
        assertEquals("/audio/transcriptions", path)
        assertTrue("name=\"model\"\r\n\r\ngpt-transcribe\r\n" in received && "AUDIO-BYTES" in received)
        answer = """{"text":"","languages":[]}"""
        assertNull(OpenAiTranscriber(client).transcribe(audio).language)
        status = 500
        assertFailsWith<IllegalStateException> { OpenAiTranscriber(client).transcribe(audio) }
    }

    private fun message(content: String, status: String = "completed") =
        """{"status":"$status","output":[{"type":"reasoning"},{"type":"message","content":[$content]}]}"""

    @Test
    fun tagsAreCleanedAndLimited() {
        val tags = (listOf("Work", " work ", "") + (1..9).map { "t$it" })
            .joinToString(",") { """{\"name\":\"$it\",\"confidence\":0.5}""" }
        answer = message("""{"type":"output_text","text":"{\"tags\":[$tags],\"mood\":\"good\",\"mood_reason\":\"A pleasant day.\"}"}""")
        val result = OpenAiTagger(client).suggest("text", null, listOf("Work"))
        assertEquals(listOf("Work", "t1", "t2", "t3", "t4", "t5", "t6"), result.tags.map { it.name })
        assertEquals("good", result.mood)
        assertEquals("A pleasant day.", result.moodReason)
        assertEquals("/responses", path)
        assertTrue("\"store\":false" in received && "\"strict\":true" in received)
    }

    @Test
    fun refusalGivesNoTagsAndIncompleteResponseFails() {
        answer = message("""{"type":"refusal","refusal":"no"}""")
        assertEquals(Analysis(emptyList()), OpenAiTagger(client).suggest("text", null, emptyList()))
        answer = message("", status = "incomplete")
        assertFailsWith<IllegalStateException> { OpenAiTagger(client).suggest("text", null, emptyList()) }
    }
}
