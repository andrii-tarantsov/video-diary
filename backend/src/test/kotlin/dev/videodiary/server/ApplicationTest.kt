package dev.videodiary.server

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class ApplicationTest {
    private val id = "0b9f6c0e-8f5a-4c1e-9a52-6d1f0c5b7a11"
    private val objects = FakeObjectStore()
    private val queue = RecordingQueue()

    @BeforeTest
    fun clean() = TestDatabase.clean()

    private fun body(
        id: String = this.id,
        durationMs: Long = 61_250,
        recordedAt: String = "2026-12-22T08:15:30Z",
        tags: String = "\"work\"",
    ) = """
        {"id":"$id","recorded_at":"$recordedAt","duration_ms":$durationMs,
         "size_bytes":1000,"content_type":"video/mp4","tags":[$tags]}
    """.trimIndent()

    private fun withServer(test: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        val db = TestDatabase.dataSource
        // Test tokens have the form "user-<name>".
        val tokens = TokenVerifier { token ->
            token.takeIf { it.startsWith("user-") }?.let { Identity("test", it, "$it@example.com") }
        }
        application {
            videoDiaryModule(
                Services(
                    AccountRepository(db, "test"), VideoRepository(db), tokens, objects, queue, ProcessingRepository(db),
                    ClientEventRepository(db),
                ),
            )
        }
        test()
    }

    private suspend fun ApplicationTestBuilder.call(
        method: HttpMethod,
        path: String,
        json: String? = null,
        user: String? = "user-a",
        ifMatch: Int? = null,
    ): HttpResponse = client.request(path) {
        this.method = method
        if (user != null) bearerAuth(user)
        if (ifMatch != null) header("If-Match", "\"$ifMatch\"")
        if (json != null) {
            contentType(ContentType.Application.Json)
            setBody(json)
        }
    }

    private suspend fun ApplicationTestBuilder.get(path: String, user: String? = "user-a") =
        call(HttpMethod.Get, path, user = user)

    private suspend fun ApplicationTestBuilder.create(json: String = body(), user: String = "user-a") =
        call(HttpMethod.Post, "/v1/videos", json, user)

    private suspend fun HttpResponse.video(): Video = Json.decodeFromString(bodyAsText())
    private suspend fun HttpResponse.ids(): List<String> =
        Json.decodeFromString<VideoList>(bodyAsText()).items.map { it.id }

    @Test
    fun onlyHealthWorksWithoutAValidToken() = withServer {
        assertEquals(HttpStatusCode.OK, get("/health", user = null).status)
        assertEquals(HttpStatusCode.Unauthorized, get("/v1/videos", user = null).status)
        assertEquals(HttpStatusCode.Unauthorized, get("/v1/videos", user = "wrong").status)
    }

    @Test
    fun aiProcessingIsOffUntilTheUserTurnsItOn() = withServer {
        assertTrue(""""ai_processing_enabled":false""" in get("/v1/me").bodyAsText())
        val changed = call(HttpMethod.Patch, "/v1/me", """{"ai_processing_enabled":true,"language_hint":"uk"}""")
        assertEquals(HttpStatusCode.OK, changed.status)
        val me = get("/v1/me").bodyAsText()
        assertTrue(""""ai_processing_enabled":true""" in me && """"language_hint":"uk"""" in me)
        assertEquals(HttpStatusCode.BadRequest, call(HttpMethod.Patch, "/v1/me", """{"location_precision":"x"}""").status)
    }

    @Test
    fun creationIsIdempotent() = withServer {
        assertEquals(HttpStatusCode.Created, create().status)
        assertEquals(HttpStatusCode.OK, create().status)
        assertEquals(HttpStatusCode.Conflict, create(body(durationMs = 1_000)).status)
    }

    @Test
    fun usersSeeOnlyTheirOwnVideos() = withServer {
        create()
        assertEquals(listOf(id), get("/v1/videos").ids())
        assertEquals(emptyList(), get("/v1/videos", "user-b").ids())
        assertEquals(HttpStatusCode.NotFound, get("/v1/videos/$id", "user-b").status)
        assertEquals(HttpStatusCode.NotFound, call(HttpMethod.Delete, "/v1/videos/$id", user = "user-b").status)
        assertEquals(HttpStatusCode.Conflict, create(user = "user-b").status)
    }

    @Test
    fun invalidRequestsAreRejected() = withServer {
        assertEquals(HttpStatusCode.BadRequest, create(body(durationMs = 0)).status)
        assertEquals(HttpStatusCode.BadRequest, create("{}").status)
        assertEquals(HttpStatusCode.BadRequest, get("/v1/videos?limit=0").status)
        assertEquals(HttpStatusCode.BadRequest, get("/v1/changes?since=x").status)
    }

    @Test
    fun listIsFilteredAndPaged() = withServer {
        val ids = List(3) { UUID.randomUUID().toString() }
        create(body(ids[0], recordedAt = "2026-12-20T10:00:00Z", tags = "\"work\",\"home\""))
        create(body(ids[1], recordedAt = "2026-12-21T10:00:00Z", tags = "\"Work\""))
        create(body(ids[2], recordedAt = "2026-12-22T10:00:00Z", tags = ""))
        assertEquals(ids.reversed(), get("/v1/videos").ids())
        assertEquals(listOf(ids[1], ids[0]), get("/v1/videos?tag=work").ids())
        assertEquals(listOf(ids[0]), get("/v1/videos?tag=work&tag=home").ids())
        assertEquals(listOf(ids[1]), get("/v1/videos?from=2026-12-21T00:00:00Z&to=2026-12-22T00:00:00Z").ids())
        val first = Json.decodeFromString<VideoList>(get("/v1/videos?limit=2").bodyAsText())
        assertEquals(listOf(ids[2], ids[1]), first.items.map { it.id })
        assertEquals(listOf(ids[0]), get("/v1/videos?limit=2&cursor=${first.nextCursor}").ids())
    }

    @Test
    fun updatesNeedTheCurrentVersion() = withServer {
        create()
        val path = "/v1/videos/$id"
        val json = """{"title":"Day","tags":["home","work"]}"""
        assertEquals(HttpStatusCode.PreconditionRequired, call(HttpMethod.Patch, path, json).status)
        val updated = call(HttpMethod.Patch, path, json, ifMatch = 1).video()
        assertEquals(2, updated.version)
        assertEquals("Day", updated.title)
        assertEquals(listOf("home", "work"), updated.tags.map { it.name })
        assertEquals(HttpStatusCode.PreconditionFailed, call(HttpMethod.Patch, path, json, ifMatch = 1).status)
    }

    @Test
    fun deletionAppearsInTheChangesFeed() = withServer {
        create()
        val before = Json.decodeFromString<ChangeList>(get("/v1/changes").bodyAsText())
        assertEquals(listOf(Change("video", id, "upsert", 1)), before.items)
        assertEquals(HttpStatusCode.NoContent, call(HttpMethod.Delete, "/v1/videos/$id").status)
        assertEquals(HttpStatusCode.NotFound, get("/v1/videos/$id").status)
        val after = Json.decodeFromString<ChangeList>(get("/v1/changes?since=${before.nextCursor}").bodyAsText())
        assertEquals(listOf(Change("video", id, "delete", 2)), after.items)
    }

    @Test
    fun uploadIsVerifiedBeforeProcessing() = withServer {
        create()
        val path = "/v1/videos/$id"
        val file = """{"size_bytes":1000,"crc32c":"AAAAAA=="}"""
        assertEquals(HttpStatusCode.Conflict, call(HttpMethod.Post, "$path/complete", file).status)
        assertEquals(HttpStatusCode.Conflict, get("$path/playback").status)

        val session = Json.decodeFromString<UploadSession>(call(HttpMethod.Post, "$path/upload-session").bodyAsText())
        val key = session.uploadUrl.removePrefix("https://upload.test/")
        assertTrue(key.endsWith("/v/$id/original.mp4"))
        assertEquals(HttpStatusCode.Conflict, call(HttpMethod.Post, "$path/complete", file).status)
        objects.objects[key] = StoredObject(1000, "BBBBBB==")
        assertEquals(HttpStatusCode.Conflict, call(HttpMethod.Post, "$path/complete", file).status)
        assertEquals(emptyList(), queue.videos)

        objects.objects[key] = StoredObject(1000, "AAAAAA==")
        val done = call(HttpMethod.Post, "$path/complete", file)
        assertEquals(HttpStatusCode.Accepted, done.status)
        assertEquals("uploaded", done.video().status)
        assertEquals(listOf(UUID.fromString(id)), queue.videos)
        assertEquals(HttpStatusCode.Conflict, call(HttpMethod.Post, "$path/upload-session").status)
        assertTrue("https://signed.test/$key" in get("$path/playback").bodyAsText())
    }

    @Test
    fun searchTakesTheTextInTheBody() = withServer {
        assertEquals(HttpStatusCode.Created, create().status)
        val found = call(HttpMethod.Post, "/v1/search", """{"q":"work"}""")
        assertEquals(HttpStatusCode.OK, found.status)
        assertTrue(id in found.bodyAsText())
        assertEquals(HttpStatusCode.BadRequest, call(HttpMethod.Post, "/v1/search", """{"q":" "}""").status)
    }
}
