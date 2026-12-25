package dev.videodiary.server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val MAX_SIZE_BYTES = 2L * 1024 * 1024 * 1024
private const val MAX_DURATION_MS = 10L * 60 * 1000
private const val MAX_TAGS = 50
private const val MAX_TAG_LENGTH = 100
private const val MAX_TEXT_LENGTH = 10_000
private const val MAX_QUERY_LENGTH = 200
private val PRECISIONS = setOf("coarse", "exact")
private val PLAYBACK_URL_LIFETIME: Duration = Duration.ofMinutes(15)

/** Cloud Storage session URIs expire after one week. */
internal val UPLOAD_SESSION_LIFETIME: Duration = Duration.ofDays(7)

/** Starts the processing of an uploaded video. A repeated call for the same video is harmless. */
fun interface ProcessingQueue {
    fun enqueue(account: UUID, video: UUID)
}

class Services(
    val accounts: AccountRepository,
    val videos: VideoRepository,
    val tokens: TokenVerifier,
    val objects: ObjectStore,
    val queue: ProcessingQueue,
    val processing: ProcessingRepository,
    val clientEvents: ClientEventRepository,
    /** Null while no AI provider is configured. */
    val insights: Insights? = null,
)

/** An error that is reported to the client as application/problem+json. */
class ProblemException(val status: HttpStatusCode, val code: String, detail: String) : Exception(detail)

@Serializable
data class AccountView(
    val id: String,
    val email: String?,
    @SerialName("ai_processing_enabled") val aiProcessingEnabled: Boolean,
    val features: List<String>,
    @SerialName("location_precision") val locationPrecision: String,
    @SerialName("language_hint") val languageHint: String?,
)

@Serializable
data class UploadSession(
    @SerialName("upload_url") val uploadUrl: String,
    val method: String,
    @SerialName("expires_at") val expiresAt: String,
)

@Serializable
data class UploadedFile(@SerialName("size_bytes") val sizeBytes: Long, val crc32c: String)

@Serializable
data class Playback(
    @SerialName("video_url") val videoUrl: String,
    @SerialName("thumbnail_url") val thumbnailUrl: String?,
    @SerialName("expires_at") val expiresAt: String,
)

@Serializable
data class TranscriptView(val status: String, val language: String? = null, val text: String? = null)

@Serializable
private data class SearchRequest(val q: String)

fun Application.videoDiaryModule(services: Services, admin: AdminConfig? = null) {
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        exception<ProblemException> { call, e -> call.respondProblem(e.status, e.code, e.message.orEmpty()) }
        exception<BadRequestException> { call, _ ->
            call.respondProblem(HttpStatusCode.BadRequest, "invalid_body", "The request body is not valid")
        }
        exception<Throwable> { call, e ->
            call.application.environment.log.error("Request failed", e)
            call.respondProblem(HttpStatusCode.InternalServerError, "internal", "Internal error")
        }
    }
    install(Authentication) {
        if (admin != null) adminAuthentication(services, admin)
        bearer {
            authenticate { credential -> io { services.tokens.verify(credential.token)?.let(services.accounts::resolve) } }
        }
    }

    routing {
        get("/health") { call.respondText("ok") }
        if (admin != null) adminRoutes(services, admin)
        authenticate {
            route("/v1/me") { accountRoutes(services) }
            route("/v1/videos") { videoRoutes(services) }
            post("/v1/client-events") {
                val batch = call.receive<ClientEventBatch>()
                validate(batch)
                io { services.clientEvents.add(call.account().id, batch) }
                call.respond(HttpStatusCode.NoContent)
            }
            // The text is in the body, because request logs keep the address of a request.
            post("/v1/search") {
                val text = call.receive<SearchRequest>().q
                if (text.isBlank() || text.length > MAX_QUERY_LENGTH) {
                    invalid("q must have between 1 and $MAX_QUERY_LENGTH characters")
                }
                call.respond(io { services.videos.search(call.account().id, text, call.limit()) })
            }
            insightRoutes(services)
            get("/v1/changes") {
                val since = call.cursor("since")
                call.respond(io { services.videos.changes(call.account().id, since, call.limit()) })
            }
        }
    }
}

private const val MAX_AUDIO_BYTES = 25L * 1024 * 1024
private const val MAX_TRANSCRIPT_LENGTH = 50_000

/** The ways to get tags without waiting for the video file, and questions about the diary. */
private fun Route.insightRoutes(services: Services) {
    fun RoutingCall.insights(): Insights {
        val account = account()
        account.require(Entitlements.AI_PROCESSING)
        if (!account.aiProcessingEnabled) {
            throw ProblemException(HttpStatusCode.Forbidden, "ai_disabled", "AI processing is turned off")
        }
        return services.insights
            ?: throw ProblemException(HttpStatusCode.ServiceUnavailable, "ai_unavailable", "No AI provider is configured")
    }
    post("/v1/videos/{id}/audio") {
        val insights = call.insights()
        val video = call.video(services)
        if ((call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0) > MAX_AUDIO_BYTES) {
            invalid("The audio is limited to $MAX_AUDIO_BYTES bytes")
        }
        val bytes = call.receive<ByteArray>()
        if (bytes.isEmpty() || bytes.size > MAX_AUDIO_BYTES) invalid("The audio is limited to $MAX_AUDIO_BYTES bytes")
        val times = io { insights.analyseAudio(call.account().id, call.videoId(), video.location?.placeName, bytes) }
        call.respond(AnalysisResult(call.video(services), times.transcriptionMs, times.tagsMs))
    }
    post("/v1/videos/{id}/analysis") {
        val insights = call.insights()
        val request = call.receive<PhoneAnalysis>()
        if (request.transcript.length > MAX_TRANSCRIPT_LENGTH) invalid("transcript is too long")
        request.tags?.let { tags -> validateTags(tags.map { it.name }) }
        if (request.mood != null && request.mood !in MOODS) invalid("mood must be one of $MOODS")
        val video = call.video(services)
        val times = io { insights.analyseText(call.account().id, call.videoId(), video.location?.placeName, request) }
        call.respond(AnalysisResult(call.video(services), times.transcriptionMs, times.tagsMs))
    }
    // What a phone needs to ask the text model itself, so that both ways use the same instructions.
    get("/v1/tagging") { call.respond(io { call.insights().taggingSetup(call.account().id) }) }
    post("/v1/ask") {
        val insights = call.insights()
        val request = call.receive<AskRequest>()
        if (request.q.isBlank() || request.q.length > MAX_QUERY_LENGTH) {
            invalid("q must have between 1 and $MAX_QUERY_LENGTH characters")
        }
        if (request.embeddings !in insights.embeddingProviders) {
            invalid("embeddings must be one of ${insights.embeddingProviders}")
        }
        call.respond(io { insights.ask(call.account().id, request) })
    }
}

private fun validate(batch: ClientEventBatch) {
    if (batch.device.length > 100 || batch.events.size > 200) invalid("The batch is too large")
    batch.events.forEach {
        if (it.name.length > 50 || it.detail.length > 500) invalid("An event is too long")
        if (runCatching { Instant.parse(it.at); it.videoId?.let(UUID::fromString) }.isFailure) {
            invalid("at must be an instant and video_id a UUID")
        }
    }
}

private fun Route.accountRoutes(services: Services) {
    get { call.respond(call.account().toView()) }
    patch {
        val patch = call.receive<AccountPatch>()
        if (patch.locationPrecision != null && patch.locationPrecision !in PRECISIONS) {
            invalid("location_precision must be coarse or exact")
        }
        if (patch.languageHint != null && !patch.languageHint.matches(Regex("([a-z]{2,3})?"))) {
            invalid("language_hint must be an ISO 639 code")
        }
        if (patch.aiProcessingEnabled == true) call.account().require(Entitlements.AI_PROCESSING)
        call.respond(checkNotNull(io { services.accounts.update(call.account().id, patch) }).toView())
    }
    delete {
        io { services.accounts.requestDeletion(call.account().id) }
        call.respond(HttpStatusCode.Accepted)
    }
}

private fun Route.videoRoutes(services: Services) {
    val videos = services.videos
    post {
        call.account().require(Entitlements.CLOUD_SYNC)
        val request = call.receive<NewVideo>()
        validate(request)
        when (val result = io { videos.create(call.account().id, request) }) {
            is CreateResult.Created -> call.respondVideo(HttpStatusCode.Created, result.video)
            is CreateResult.Existing -> call.respondVideo(HttpStatusCode.OK, result.video)
            CreateResult.Conflict -> throw ProblemException(HttpStatusCode.Conflict, "id_taken", "This id is already used")
        }
    }
    get {
        val filter = VideoFilter(
            tags = call.request.queryParameters.getAll("tag").orEmpty(),
            from = call.instant("from"),
            to = call.instant("to"),
            limit = call.limit(),
            after = call.cursor("cursor"),
        )
        call.respond(io { videos.list(call.account().id, filter) })
    }
    route("/{id}") {
        get { call.respondVideo(HttpStatusCode.OK, call.video(services)) }
        patch {
            val version = call.ifMatch()
                ?: throw ProblemException(HttpStatusCode.PreconditionRequired, "if_match_required", "If-Match is required")
            val patch = call.receive<VideoPatch>()
            validate(patch)
            val video = io { videos.update(call.account().id, call.videoId(), version, patch) }.orThrow(version)
            call.respondVideo(HttpStatusCode.OK, video)
        }
        delete {
            val version = call.ifMatch()
            io { videos.delete(call.account().id, call.videoId(), version) }.orThrow(version)
            call.respond(HttpStatusCode.NoContent)
        }
        post("/upload-session") {
            call.account().require(Entitlements.CLOUD_SYNC)
            val account = call.account().id
            val video = call.video(services)
            if (video.status !in setOf("created", "uploading", "upload_expired")) alreadyUploaded()
            val url = io {
                services.objects.startUpload(
                    ObjectKeys.original(account, call.videoId()), video.contentType, video.sizeBytes,
                )
            }
            io { videos.markUploading(account, call.videoId()) } ?: alreadyUploaded()
            call.respond(UploadSession(url, "PUT", Instant.now().plus(UPLOAD_SESSION_LIFETIME).toString()))
        }
        post("/complete") { call.completeUpload(services) }
        get("/transcript") {
            val video = call.video(services)
            val transcript = io { services.processing.transcript(call.account().id, call.videoId()) }
            call.respond(TranscriptView(video.transcript.status, transcript?.language, transcript?.text))
        }
        // Used after AI processing was turned on, and to repeat failed steps. Finished steps are not repeated.
        post("/reprocess") {
            val video = call.video(services)
            if (video.status !in setOf("uploaded", "processing", "ready", "failed")) {
                throw ProblemException(HttpStatusCode.Conflict, "not_uploaded", "The file has not been uploaded")
            }
            io { services.queue.enqueue(call.account().id, call.videoId()) }
            call.respondVideo(HttpStatusCode.Accepted, video)
        }
        get("/playback") {
            val account = call.account().id
            val video = call.video(services)
            if (video.status in setOf("created", "uploading", "upload_expired")) {
                throw ProblemException(HttpStatusCode.Conflict, "not_uploaded", "The file has not been uploaded")
            }
            val playback = io {
                val thumbnail = ObjectKeys.thumbnail(account, call.videoId())
                Playback(
                    videoUrl = services.objects.signedUrl(
                        ObjectKeys.original(account, call.videoId()), PLAYBACK_URL_LIFETIME,
                    ),
                    thumbnailUrl = services.objects.stat(thumbnail)
                        ?.let { services.objects.signedUrl(thumbnail, PLAYBACK_URL_LIFETIME) },
                    expiresAt = Instant.now().plus(PLAYBACK_URL_LIFETIME).toString(),
                )
            }
            call.respond(playback)
        }
    }
}

private suspend fun RoutingCall.completeUpload(services: Services) {
    val account = account().id
    val id = videoId()
    val file = receive<UploadedFile>()
    val video = video(services)
    val result = when (video.status) {
        "uploading" -> {
            val stored = io { services.objects.stat(ObjectKeys.original(account, id)) }
                ?: throw ProblemException(HttpStatusCode.Conflict, "object_missing", "The uploaded file was not found")
            if (stored.sizeBytes != file.sizeBytes || stored.sizeBytes != video.sizeBytes || stored.crc32c != file.crc32c) {
                throw ProblemException(
                    HttpStatusCode.Conflict, "file_mismatch", "The stored file differs in size or checksum",
                )
            }
            io { services.videos.markUploaded(account, id, stored.crc32c) } ?: video(services)
        }
        "created", "upload_expired" ->
            throw ProblemException(HttpStatusCode.Conflict, "no_upload_session", "No upload session was started")
        // A repeated call: the answer is the current state.
        else -> video
    }
    // Also repeated after an earlier call that stored the state but failed to enqueue.
    if (result.status == "uploaded") io { services.queue.enqueue(account, id) }
    respondVideo(HttpStatusCode.Accepted, result)
}

private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

private fun invalid(detail: String): Nothing =
    throw ProblemException(HttpStatusCode.BadRequest, "validation", detail)

private fun alreadyUploaded(): Nothing =
    throw ProblemException(HttpStatusCode.Conflict, "already_uploaded", "The file has already been uploaded")

private fun notFound(): Nothing = throw ProblemException(HttpStatusCode.NotFound, "not_found", "No such video")

private fun RoutingCall.account(): Account {
    val account = checkNotNull(principal<Account>())
    if (account.status != "active") {
        throw ProblemException(HttpStatusCode.Forbidden, "account_inactive", "This account is not active")
    }
    return account
}

private fun RoutingCall.videoId(): UUID = parameters["id"]?.let(::parseUuid) ?: notFound()

private suspend fun RoutingCall.video(services: Services): Video {
    val account = account().id
    val id = videoId()
    return io { services.videos.find(account, id) } ?: notFound()
}

private suspend fun RoutingCall.respondVideo(status: HttpStatusCode, video: Video) {
    response.header(HttpHeaders.ETag, "\"${video.version}\"")
    respond(status, video)
}

private fun RoutingCall.ifMatch(): Int? = request.headers[HttpHeaders.IfMatch]?.let {
    it.trim('"').toIntOrNull() ?: invalid("If-Match must contain a version")
}

private fun RoutingCall.limit(): Int = request.queryParameters["limit"]?.let {
    it.toIntOrNull()?.takeIf { value -> value in 1..200 } ?: invalid("limit must be between 1 and 200")
} ?: 50

private fun RoutingCall.cursor(name: String): Cursor? = request.queryParameters[name]?.let {
    Cursor.parse(it) ?: invalid("$name is not a valid cursor")
}

private fun RoutingCall.instant(name: String): Instant? = request.queryParameters[name]?.let {
    parseInstant(it) ?: invalid("$name must be an RFC 3339 timestamp")
}

private fun ChangeResult.orThrow(requested: Int?): Video = when (this) {
    is ChangeResult.Done -> video
    ChangeResult.NotFound -> notFound()
    is ChangeResult.VersionMismatch -> throw ProblemException(
        HttpStatusCode.PreconditionFailed, "version_mismatch", "Current version is $current, request had $requested",
    )
}

private fun Account.require(feature: String) {
    if (feature !in features) {
        throw ProblemException(HttpStatusCode.Forbidden, "feature_not_in_plan", "The plan does not include $feature")
    }
}

private fun Account.toView() =
    AccountView(id.toString(), email, aiProcessingEnabled, features, locationPrecision, languageHint)

private fun validate(video: NewVideo) {
    if (parseUuid(video.id) == null) invalid("id must be a UUID")
    if (parseInstant(video.recordedAt) == null) invalid("recorded_at must be an RFC 3339 timestamp")
    if (video.durationMs !in 1..MAX_DURATION_MS) invalid("duration_ms must be between 1 and $MAX_DURATION_MS")
    if (video.sizeBytes !in 1..MAX_SIZE_BYTES) invalid("size_bytes must be between 1 and $MAX_SIZE_BYTES")
    if (video.contentType != "video/mp4") invalid("content_type must be video/mp4")
    video.location?.let(::validateLocation)
    validateTags(video.tags)
}

private fun validateLocation(location: Location) {
    location.let {
        if (it.lat !in -90.0..90.0 || it.lon !in -180.0..180.0) invalid("location is out of range")
        if (it.precision !in PRECISIONS) invalid("location.precision must be coarse or exact")
        if ((it.placeName?.length ?: 0) > MAX_TAG_LENGTH * 4) invalid("location.place_name is too long")
    }
}

private fun validate(patch: VideoPatch) {
    if ((patch.title?.length ?: 0) > MAX_TEXT_LENGTH || (patch.note?.length ?: 0) > MAX_TEXT_LENGTH) {
        invalid("title and note are limited to $MAX_TEXT_LENGTH characters")
    }
    patch.tags?.let(::validateTags)
    patch.location?.let(::validateLocation)
    if (!patch.mood.isNullOrEmpty() && patch.mood !in USER_MOODS) invalid("mood must be one of $USER_MOODS or empty")
}

private fun validateTags(tags: List<String>) {
    if (tags.size > MAX_TAGS) invalid("a video can have at most $MAX_TAGS tags")
    if (tags.any { it.isBlank() || it.length > MAX_TAG_LENGTH }) {
        invalid("a tag must have between 1 and $MAX_TAG_LENGTH characters")
    }
}

private fun parseUuid(value: String): UUID? =
    value.takeIf { it.length == 36 }?.let { runCatching { UUID.fromString(it) }.getOrNull() }

private fun parseInstant(value: String): Instant? = runCatching { Instant.parse(value) }.getOrNull()
