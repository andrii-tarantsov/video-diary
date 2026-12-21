package dev.videodiary.server

import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.UUID

private const val MAX_SIZE_BYTES = 2L * 1024 * 1024 * 1024
private const val MAX_DURATION_MS = 10L * 60 * 1000

fun Application.videoDiaryModule(repository: VideoRepository, tokens: TokenVerifier) {
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        exception<BadRequestException> { call, _ ->
            call.respondProblem(HttpStatusCode.BadRequest, "invalid_body", "The request body is not valid")
        }
    }
    install(Authentication) {
        bearer {
            authenticate { credential -> tokens.verify(credential.token)?.let(::UserIdPrincipal) }
        }
    }

    routing {
        get("/healthz") { call.respondText("ok") }

        authenticate {
            route("/v1/videos") {
                post {
                    val request = call.receive<NewVideo>()
                    val error = validate(request)
                    if (error != null) {
                        call.respondProblem(HttpStatusCode.BadRequest, "validation", error)
                        return@post
                    }
                    when (val result = repository.create(call.userId(), request)) {
                        is CreateResult.Created -> call.respond(HttpStatusCode.Created, result.video)
                        is CreateResult.Existing -> call.respond(HttpStatusCode.OK, result.video)
                        CreateResult.Conflict ->
                            call.respondProblem(HttpStatusCode.Conflict, "id_taken", "This id is already used")
                    }
                }
                get { call.respond(VideoList(repository.list(call.userId()))) }
                get("/{id}") {
                    val video = repository.find(call.userId(), call.parameters["id"].orEmpty())
                    if (video == null) {
                        call.respondProblem(HttpStatusCode.NotFound, "not_found", "No such video")
                    } else {
                        call.respond(video)
                    }
                }
            }
        }
    }
}

private fun RoutingCall.userId(): String = checkNotNull(principal<UserIdPrincipal>()).name

/** Returns a description of the first problem, or null if the request is acceptable. */
private fun validate(video: NewVideo): String? = when {
    !isUuid(video.id) -> "id must be a UUID"
    !isInstant(video.recordedAt) -> "recorded_at must be an RFC 3339 timestamp"
    video.durationMs !in 1..MAX_DURATION_MS -> "duration_ms must be between 1 and $MAX_DURATION_MS"
    video.sizeBytes !in 1..MAX_SIZE_BYTES -> "size_bytes must be between 1 and $MAX_SIZE_BYTES"
    video.contentType != "video/mp4" -> "content_type must be video/mp4"
    else -> null
}

private fun isUuid(value: String): Boolean =
    value.length == 36 && runCatching { UUID.fromString(value) }.isSuccess

private fun isInstant(value: String): Boolean =
    try {
        Instant.parse(value)
        true
    } catch (e: DateTimeParseException) {
        false
    }
