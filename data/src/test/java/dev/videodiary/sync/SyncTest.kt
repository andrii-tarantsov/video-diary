package dev.videodiary.sync

import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncTest {
    private val server = MockWebServer()
    private val chunk = 256 * 1024
    private val bytes = ByteArray(chunk * 2 + 100) { (it % 251).toByte() }
    private val file = File.createTempFile("upload", ".mp4").apply { writeBytes(bytes) }
    private val uploader = ResumableUploader(chunk)

    @After
    fun stop() {
        server.shutdown()
        file.delete()
    }

    private fun incomplete(lastByte: Int?) = MockResponse().setResponseCode(308)
        .apply { if (lastByte != null) setHeader("Range", "bytes=0-$lastByte") }

    private fun upload() = runBlocking { uploader.upload(file, server.url("/session").toString()) }

    @Test
    fun checksumMatchesTheReferenceValue() {
        assertEquals(0xE3069283.toInt(), Crc32c().apply { update("123456789".toByteArray()) }.value)
        file.writeText("123456789")
        assertEquals("4waSgw==", Crc32c.ofFile(file))
    }

    @Test
    fun uploadContinuesFromTheStoredByte() {
        // One chunk is already stored; the server then keeps only a part of the next one.
        server.enqueue(incomplete(chunk - 1))
        server.enqueue(incomplete(chunk + 199))
        server.enqueue(MockResponse().setResponseCode(200))
        assertTrue(upload())
        val total = bytes.size
        assertEquals("bytes */$total", server.takeRequest().getHeader("Content-Range"))
        assertEquals("bytes $chunk-${2 * chunk - 1}/$total", server.takeRequest().getHeader("Content-Range"))
        val last = server.takeRequest()
        assertEquals("bytes ${chunk + 200}-${total - 1}/$total", last.getHeader("Content-Range"))
        assertArrayEquals(bytes.copyOfRange(chunk + 200, total), last.body.readByteArray())
    }

    @Test
    fun progressCountsTheStoredAndTheSentBytes() {
        server.enqueue(incomplete(chunk - 1))
        server.enqueue(MockResponse().setResponseCode(200))
        val sent = mutableListOf<Long>()
        val rest = minOf(chunk, bytes.size - chunk)
        server.enqueue(MockResponse().setResponseCode(200))
        runBlocking { uploader.upload(file, server.url("/session").toString()) { sent += it } }
        assertEquals((chunk + rest).toLong(), sent.last())
        assertTrue(sent.first() > chunk)
    }

    @Test
    fun aFinishedUploadIsNotSentAgainAndAnExpiredSessionIsReported() {
        server.enqueue(MockResponse().setResponseCode(200))
        assertTrue(upload())
        assertEquals(1, server.requestCount)
        server.enqueue(MockResponse().setResponseCode(410))
        assertFalse(upload())
    }

    @Test
    fun tagsChangedOnBothSidesAreCombined() {
        val base = listOf("work", "home")
        assertEquals(listOf("work", "auto", "new"), mergeTags(base, listOf("work", "new"), listOf("work", "home", "auto")))
        assertEquals(listOf("work"), mergeTags(base, base, listOf("work")))
        // The server keeps the spelling of an existing tag.
        assertEquals(listOf("work"), mergeTags(listOf("Work"), listOf("Work"), listOf("work")))
    }
}
