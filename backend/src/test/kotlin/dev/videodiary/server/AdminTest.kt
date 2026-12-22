package dev.videodiary.server

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.setBody
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.ContentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class AdminTest {

    @BeforeTest
    fun clean() = TestDatabase.clean()

    private fun withServer(enabled: Boolean = true, test: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        val db = TestDatabase.dataSource
        // "unverified-x" is the address of user "x" without proof that it belongs to the caller.
        val tokens = TokenVerifier { token ->
            val name = token.substringAfter('-')
            Identity("test", token, "$name@example.com", emailVerified = token.startsWith("user-"))
        }
        val admin = AdminConfig(setOf("owner@example.com"), AdminRepository(db), AdminWebConfig(projectId = "p"))
        application {
            videoDiaryModule(
                Services(
                    AccountRepository(db, "test"), VideoRepository(db), tokens, FakeObjectStore(), RecordingQueue(),
                    ProcessingRepository(db), ClientEventRepository(db),
                ),
                admin.takeIf { enabled },
            )
        }
        test()
    }

    private suspend fun ApplicationTestBuilder.videos(token: String?) =
        client.get("/admin/api/videos") { if (token != null) bearerAuth(token) }

    @Test
    fun onlyAVerifiedAllowedAddressGetsTheData() = withServer {
        assertEquals(HttpStatusCode.Unauthorized, videos(null).status)
        assertEquals(HttpStatusCode.Unauthorized, videos("user-somebody").status)
        assertEquals(HttpStatusCode.Unauthorized, videos("unverified-owner").status)
        val answer = videos("user-owner")
        assertEquals(HttpStatusCode.OK, answer.status)
        assertEquals(emptyList(), Json.decodeFromString<AdminVideos>(answer.bodyAsText()).items)
    }

    @Test
    fun thePageAndItsSettingsAreServed() = withServer {
        assertTrue("/admin/app.js" in client.get("/admin").bodyAsText())
        assertEquals(HttpStatusCode.OK, client.get("/admin/app.js").status)
        assertTrue("\"projectId\":\"p\"" in client.get("/admin/config").bodyAsText())
    }

    @Test
    fun withoutAllowedAddressesThereIsNoAdminPage() = withServer(enabled = false) {
        assertEquals(HttpStatusCode.NotFound, client.get("/admin").status)
        assertEquals(HttpStatusCode.NotFound, videos("user-owner").status)
    }

    @Test
    fun eventsOfTheAppAreShownToTheirAccount() = withServer {
        val sent = client.post("/v1/client-events") {
            bearerAuth("user-owner")
            contentType(ContentType.Application.Json)
            setBody(
                """{"device":"Phone","app_build":1,"events":[""" +
                    """{"at":"2026-12-22T08:00:00Z","name":"upload_error","detail":"IOException: timeout"}]}""",
            )
        }
        assertEquals(HttpStatusCode.NoContent, sent.status)
        val shown = client.get("/admin/api/events") { bearerAuth("user-owner") }.bodyAsText()
        assertEquals("upload_error", Json.decodeFromString<ClientEvents>(shown).items.single().name)
    }
}
