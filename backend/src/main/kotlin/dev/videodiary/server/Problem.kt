package dev.videodiary.server

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respondText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Error body as described by RFC 9457. */
@Serializable
data class Problem(val title: String, val status: Int, val code: String, val detail: String)

suspend fun ApplicationCall.respondProblem(status: HttpStatusCode, code: String, detail: String) {
    respondText(
        text = Json.encodeToString(Problem(status.description, status.value, code, detail)),
        contentType = ContentType.Application.ProblemJson,
        status = status,
    )
}
