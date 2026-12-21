package dev.videodiary.server

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApplicationTest {

    private val id = "0b9f6c0e-8f5a-4c1e-9a52-6d1f0c5b7a11"

    private fun body(durationMs: Long = 61_250) = """
        {"id":"$id","recorded_at":"2026-12-22T08:15:30Z","duration_ms":$durationMs,
         "size_bytes":58213004,"content_type":"video/mp4","tags":["work"]}
    """.trimIndent()

    private fun withServer(test: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        // Test tokens have the form "user-<name>".
        application {
            videoDiaryModule(InMemoryVideoRepository()) { token -> token.takeIf { it.startsWith("user-") } }
        }
        test()
    }

    private suspend fun HttpClient.create(token: String, json: String): HttpResponse =
        post("/v1/videos") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(json)
        }

    @Test
    fun healthNeedsNoToken() = withServer {
        assertEquals(HttpStatusCode.OK, client.get("/healthz").status)
    }

    @Test
    fun videosNeedAValidToken() = withServer {
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/videos").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/videos") { bearerAuth("wrong") }.status)
    }

    @Test
    fun creationIsIdempotent() = withServer {
        assertEquals(HttpStatusCode.Created, client.create("user-a", body()).status)
        assertEquals(HttpStatusCode.OK, client.create("user-a", body()).status)
        assertEquals(HttpStatusCode.Conflict, client.create("user-a", body(durationMs = 1_000)).status)
    }

    @Test
    fun usersSeeOnlyTheirOwnVideos() = withServer {
        client.create("user-a", body())
        assertTrue(client.get("/v1/videos") { bearerAuth("user-a") }.bodyAsText().contains(id))
        assertEquals("""{"items":[]}""", client.get("/v1/videos") { bearerAuth("user-b") }.bodyAsText())
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/videos/$id") { bearerAuth("user-b") }.status)
        assertEquals(HttpStatusCode.Conflict, client.create("user-b", body()).status)
    }

    @Test
    fun invalidRequestsAreRejected() = withServer {
        assertEquals(HttpStatusCode.BadRequest, client.create("user-a", body(durationMs = 0)).status)
        assertEquals(HttpStatusCode.BadRequest, client.create("user-a", "{}").status)
    }
}
