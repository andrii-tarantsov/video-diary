package dev.videodiary.sync

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink

/**
 * Sends a file to a Cloud Storage session URI in chunks and continues after an interruption.
 * Protocol: https://docs.cloud.google.com/storage/docs/performing-resumable-uploads
 */
class ResumableUploader(private val chunkSize: Int = 8 * 1024 * 1024) {
    // 308 means "Resume Incomplete" here, not a redirect.
    private val http = OkHttpClient.Builder()
        .followRedirects(false)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    init {
        require(chunkSize % (256 * 1024) == 0) { "Chunks must be a multiple of 256 KiB" }
    }

    /** Returns false if the session no longer exists, so that a new one is needed. */
    /** [onProgress] receives the number of bytes of the file that are sent so far. */
    suspend fun upload(file: File, sessionUrl: String, onProgress: (Long) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        val size = file.length()
        var state = put(sessionUrl, "bytes */$size", EmptyBody)
        while (state is State.Incomplete) {
            ensureActive()
            val from = state.persisted
            val length = minOf(chunkSize.toLong(), size - from)
            state = put(sessionUrl, "bytes $from-${from + length - 1}/$size", FilePart(file, from, length, onProgress))
        }
        state == State.Complete
    }

    private sealed interface State {
        data class Incomplete(val persisted: Long) : State
        data object Complete : State
        data object Gone : State
    }

    private fun put(url: String, contentRange: String, body: RequestBody): State {
        val request = Request.Builder().url(url).header("Content-Range", contentRange).put(body).build()
        return http.newCall(request).execute().use { response ->
            when (response.code) {
                200, 201 -> State.Complete
                308 -> State.Incomplete(persisted(response))
                404, 410 -> State.Gone
                else -> throw IOException("Upload returned ${response.code}")
            }
        }
    }

    /** "Range: bytes=0-N" gives the last stored byte; without the header nothing is stored. */
    private fun persisted(response: Response): Long =
        response.header("Range")?.substringAfterLast('-')?.toLong()?.plus(1) ?: 0

    private object EmptyBody : RequestBody() {
        override fun contentType(): MediaType? = null
        override fun contentLength() = 0L
        override fun writeTo(sink: BufferedSink) = Unit
    }

    private class FilePart(
        private val file: File,
        private val from: Long,
        private val length: Long,
        private val onProgress: (Long) -> Unit,
    ) : RequestBody() {
        override fun contentType(): MediaType? = null
        override fun contentLength() = length
        override fun writeTo(sink: BufferedSink) {
            RandomAccessFile(file, "r").use { input ->
                input.seek(from)
                val buffer = ByteArray(64 * 1024)
                var left = length
                while (left > 0) {
                    val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                    if (read < 0) throw IOException("The file became shorter during the upload")
                    sink.write(buffer, 0, read)
                    left -= read
                    onProgress(from + length - left)
                }
            }
        }
    }
}
