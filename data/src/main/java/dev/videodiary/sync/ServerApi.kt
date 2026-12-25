package dev.videodiary.sync

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class RemoteLocation(
    val lat: Double,
    val lon: Double,
    val precision: String,
    @SerialName("place_name") val placeName: String? = null,
)

@Serializable
data class RemoteNewVideo(
    val id: String,
    @SerialName("recorded_at") val recordedAt: String,
    @SerialName("duration_ms") val durationMs: Long,
    @SerialName("size_bytes") val sizeBytes: Long,
    @SerialName("content_type") val contentType: String,
    val tags: List<String>,
    val location: RemoteLocation? = null,
)

@Serializable
data class RemoteTag(val name: String, val source: String)

@Serializable
data class RemoteTranscriptState(val status: String)

@Serializable
data class RemoteMood(val detected: String? = null, val user: String? = null, val reason: String? = null)

@Serializable
data class RemoteVideo(
    val id: String,
    val status: String,
    val version: Int,
    @SerialName("recorded_at") val recordedAt: String,
    @SerialName("duration_ms") val durationMs: Long,
    val tags: List<RemoteTag> = emptyList(),
    val transcript: RemoteTranscriptState = RemoteTranscriptState("none"),
    val mood: RemoteMood = RemoteMood(),
    val location: RemoteLocation? = null,
)

@Serializable
data class RemoteAccount(
    val id: String,
    val email: String? = null,
    @SerialName("ai_processing_enabled") val aiProcessingEnabled: Boolean,
    /** What the plan includes. Null from a server without plans, which allows everything. */
    val features: List<String>? = null,
) {
    fun has(feature: String) = features?.contains(feature) ?: true
}

@Serializable
data class RemoteChange(val id: String, val op: String, val version: Int)

@Serializable
data class RemoteChanges(val items: List<RemoteChange>, @SerialName("next_cursor") val nextCursor: String? = null)

@Serializable
data class RemotePlayback(
    @SerialName("video_url") val videoUrl: String,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
)

@Serializable
data class RemoteTranscript(val status: String, val text: String? = null)

@Serializable
data class RemoteSuggestedTag(val name: String, val confidence: Float)

/** A transcript made on the phone, with tags and mood if the phone also asked the text model. */
@Serializable
data class RemoteAnalysis(
    val transcript: String,
    val language: String?,
    val model: String,
    val tags: List<RemoteSuggestedTag>? = null,
    val mood: String? = null,
    @SerialName("mood_reason") val moodReason: String? = null,
)

@Serializable
data class RemoteAnalysisResult(
    val video: RemoteVideo,
    @SerialName("transcription_ms") val transcriptionMs: Long,
    @SerialName("tags_ms") val tagsMs: Long,
)

@Serializable
data class RemoteTaggingSetup(
    val model: String,
    val instructions: String,
    val schema: String,
    @SerialName("existing_tags") val existingTags: List<String>,
)

@Serializable
data class RemoteAsk(val q: String, val embeddings: String)

@Serializable
data class RemoteAnswer(val answer: String? = null, val sources: List<String> = emptyList())

@Serializable
data class RemoteSearchHit(@SerialName("video_id") val videoId: String)

@Serializable
data class RemoteSearch(val items: List<RemoteSearchHit>)

/** The server refused the request (4xx). [code] is the machine-readable code of the problem document. */
class ApiException(val status: Int, val code: String) : Exception("Server returned $status ($code)")

/** Client of the REST API. A network failure or a 5xx response is an IOException, which is worth retrying. */
class ServerApi(baseUrl: String, private val token: suspend () -> String) {
    private val base = baseUrl.toHttpUrl()
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()

    suspend fun account(): RemoteAccount = call("GET", "v1/me")

    suspend fun setAiProcessing(enabled: Boolean): RemoteAccount =
        call("PATCH", "v1/me", """{"ai_processing_enabled":$enabled}""")

    suspend fun deleteAccount() {
        request("DELETE", "v1/me")
    }

    suspend fun create(video: RemoteNewVideo): RemoteVideo = call("POST", "v1/videos", json.encodeToString(video))

    suspend fun video(id: String): RemoteVideo = call("GET", "v1/videos/$id")

    suspend fun setTags(id: String, version: Int, tags: List<String>): RemoteVideo =
        call("PATCH", "v1/videos/$id", """{"tags":${json.encodeToString(tags)}}""", ifMatch = version)

    /** An empty [mood] returns to the automatic one. */
    suspend fun setMood(id: String, version: Int, mood: String): RemoteVideo =
        call("PATCH", "v1/videos/$id", """{"mood":${json.encodeToString(mood)}}""", ifMatch = version)

    suspend fun setLocation(id: String, version: Int, location: RemoteLocation): RemoteVideo =
        call("PATCH", "v1/videos/$id", """{"location":${json.encodeToString(location)}}""", ifMatch = version)

    suspend fun sendEvents(batch: ClientEventBatch) {
        request("POST", "v1/client-events", json.encodeToString(batch))
    }

    suspend fun delete(id: String) {
        request("DELETE", "v1/videos/$id")
    }

    suspend fun startUpload(id: String): String = call<UploadSession>("POST", "v1/videos/$id/upload-session", "").uploadUrl

    suspend fun completeUpload(id: String, sizeBytes: Long, crc32c: String): RemoteVideo =
        call("POST", "v1/videos/$id/complete", """{"size_bytes":$sizeBytes,"crc32c":"$crc32c"}""")

    suspend fun reprocess(id: String): RemoteVideo = call("POST", "v1/videos/$id/reprocess", "")

    suspend fun playback(id: String): RemotePlayback = call("GET", "v1/videos/$id/playback")

    suspend fun transcript(id: String): RemoteTranscript = call("GET", "v1/videos/$id/transcript")

    suspend fun search(text: String): RemoteSearch =
        call("POST", "v1/search", json.encodeToString(mapOf("q" to text)), query = mapOf("limit" to "200"))

    suspend fun sendAudio(id: String, audio: File): RemoteAnalysisResult = json.decodeFromString(
        request("POST", "v1/videos/$id/audio", content = audio.asRequestBody("audio/mp4".toMediaType())),
    )

    suspend fun sendAnalysis(id: String, analysis: RemoteAnalysis): RemoteAnalysisResult =
        call("POST", "v1/videos/$id/analysis", json.encodeToString(analysis))

    suspend fun taggingSetup(): RemoteTaggingSetup = call("GET", "v1/tagging")

    suspend fun ask(question: String, embeddings: String): RemoteAnswer =
        call("POST", "v1/ask", json.encodeToString(RemoteAsk(question, embeddings)))

    suspend fun changes(since: String?): RemoteChanges =
        call("GET", "v1/changes", query = mapOf("limit" to "200", "since" to since))

    @Serializable
    private data class UploadSession(@SerialName("upload_url") val uploadUrl: String)

    @Serializable
    private data class Problem(val code: String)

    private suspend inline fun <reified T> call(
        method: String,
        path: String,
        body: String? = null,
        ifMatch: Int? = null,
        query: Map<String, String?> = emptyMap(),
    ): T = json.decodeFromString(request(method, path, body, ifMatch, query))

    private suspend fun request(
        method: String,
        path: String,
        body: String? = null,
        ifMatch: Int? = null,
        query: Map<String, String?> = emptyMap(),
        content: RequestBody? = null,
    ): String {
        val url = base.newBuilder().addPathSegments(path)
        query.forEach { (name, value) -> if (value != null) url.addQueryParameter(name, value) }
        val request = Request.Builder().url(url.build())
            .header("Authorization", "Bearer ${token()}")
            .method(method, content ?: body?.toRequestBody("application/json".toMediaType()))
        if (ifMatch != null) request.header("If-Match", "\"$ifMatch\"")
        return withContext(Dispatchers.IO) {
            http.newCall(request.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (response.code >= 500 || response.code == 429) throw IOException("Server returned ${response.code}")
                if (!response.isSuccessful) {
                    val code = runCatching { json.decodeFromString<Problem>(text).code }.getOrDefault("unknown")
                    throw ApiException(response.code, code)
                }
                text
            }
        }
    }
}
