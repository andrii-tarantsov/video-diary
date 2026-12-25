package dev.videodiary.server

import com.google.auth.oauth2.GoogleCredentials
import com.google.cloud.storage.BlobId
import com.google.cloud.storage.BlobInfo
import com.google.cloud.storage.Storage
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit

data class StoredObject(val sizeBytes: Long, val crc32c: String)

/** Object names. The account prefix makes the deletion of an account a prefix operation. */
object ObjectKeys {
    fun accountPrefix(account: UUID) = "u/$account/"
    fun videoPrefix(account: UUID, video: UUID) = "u/$account/v/$video/"
    fun original(account: UUID, video: UUID) = "u/$account/v/$video/original.mp4"
    fun thumbnail(account: UUID, video: UUID) = "u/$account/v/$video/thumb.jpg"
    fun audio(account: UUID, video: UUID) = "u/$account/v/$video/audio.m4a"
}

interface ObjectStore {
    /** Opens a resumable upload and returns the session URI, to which the phone sends the bytes. */
    fun startUpload(key: String, contentType: String, sizeBytes: Long): String
    fun stat(key: String): StoredObject?
    fun signedUrl(key: String, validFor: Duration): String
    fun download(key: String, target: Path)
    fun upload(key: String, contentType: String, source: Path)
    fun deletePrefix(prefix: String)
}

class CloudObjectStore(
    private val storage: Storage,
    private val credentials: GoogleCredentials,
    private val bucket: String,
    private val http: HttpClient = HttpClient.newHttpClient(),
) : ObjectStore {

    // https://docs.cloud.google.com/storage/docs/performing-resumable-uploads
    override fun startUpload(key: String, contentType: String, sizeBytes: Long): String {
        credentials.refreshIfExpired()
        val name = URLEncoder.encode(key, Charsets.UTF_8)
        val uri = "https://storage.googleapis.com/upload/storage/v1/b/$bucket/o?uploadType=resumable&name=$name"
        val request = HttpRequest.newBuilder(URI.create(uri))
            .timeout(Duration.ofSeconds(30))
            .header("Authorization", "Bearer ${checkNotNull(credentials.accessToken).tokenValue}")
            .header("X-Upload-Content-Type", contentType)
            .header("X-Upload-Content-Length", sizeBytes.toString())
            .POST(HttpRequest.BodyPublishers.noBody())
            .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "Cloud Storage returned ${response.statusCode()} for a new upload" }
        return response.headers().firstValue("Location").orElseThrow()
    }

    override fun stat(key: String): StoredObject? =
        storage.get(BlobId.of(bucket, key))?.let { StoredObject(it.size, it.crc32c) }

    override fun signedUrl(key: String, validFor: Duration): String = storage.signUrl(
        BlobInfo.newBuilder(BlobId.of(bucket, key)).build(),
        validFor.seconds,
        TimeUnit.SECONDS,
        Storage.SignUrlOption.withV4Signature(),
    ).toString()

    override fun download(key: String, target: Path) = storage.downloadTo(BlobId.of(bucket, key), target)

    override fun upload(key: String, contentType: String, source: Path) {
        storage.createFrom(BlobInfo.newBuilder(BlobId.of(bucket, key)).setContentType(contentType).build(), source)
    }

    override fun deletePrefix(prefix: String) {
        storage.list(bucket, Storage.BlobListOption.prefix(prefix)).iterateAll().forEach { storage.delete(it.blobId) }
    }
}
