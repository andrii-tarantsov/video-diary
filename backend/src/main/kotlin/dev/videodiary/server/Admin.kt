package dev.videodiary.server

import io.ktor.http.ContentType
import io.ktor.server.auth.AuthenticationConfig
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import java.util.UUID
import javax.sql.DataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The admin page shows processing results in a browser. Access needs a verified address from [emails];
 * the page shows the recordings of the signed-in account only.
 */
class AdminConfig(val emails: Set<String>, val repository: AdminRepository, val web: AdminWebConfig)

/** What the page needs to sign in. These are identifiers, not secrets. */
@Serializable
data class AdminWebConfig(
    val apiKey: String? = null,
    val authDomain: String? = null,
    val projectId: String? = null,
    /** Local development: the page asks for a "user-<name>" token. */
    val devLogin: Boolean = false,
)

@Serializable
data class AdminTag(val name: String, val source: String, val confidence: Float?)

@Serializable
data class AdminMoodEdit(val mood: String?, @SerialName("created_at") val createdAt: String)

@Serializable
data class AdminStep(val step: String, val status: String, val attempts: Int, val error: String?)

@Serializable
data class LogEntry(
    val step: String,
    val model: String?,
    @SerialName("duration_ms") val durationMs: Long,
    val input: String?,
    val output: String?,
    val error: String?,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class AdminVideo(
    val id: String,
    @SerialName("recorded_at") val recordedAt: String,
    @SerialName("duration_ms") val durationMs: Long,
    val status: String,
    val location: Location?,
    val language: String?,
    val mood: Mood,
    @SerialName("mood_edits") val moodEdits: List<AdminMoodEdit>,
    val transcript: String?,
    val tags: List<AdminTag>,
    val steps: List<AdminStep>,
    val log: List<LogEntry>,
)

@Serializable
data class AdminVideos(val items: List<AdminVideo>)

class AdminRepository(private val db: DataSource) {

    /** Uploaded recordings, newest first. */
    fun videos(account: UUID, limit: Int = 100): List<AdminVideo> = db.transaction { c ->
        fun <T> rows(sql: String, id: UUID, read: (java.sql.ResultSet) -> T): List<T> = c.prepareStatement(sql).use {
            it.bind(id)
            it.executeQuery().use { rs -> buildList { while (rs.next()) add(read(rs)) } }
        }
        c.prepareStatement(
            """
            SELECT v.id, v.recorded_at, v.duration_ms, v.status, t.language, t.text, v.mood_model, v.mood_user,
                   v.lat, v.lon, v.location_precision, v.place_name
            FROM videos v LEFT JOIN transcripts t ON t.video_id = v.id
            WHERE v.account_id = ? AND v.deleted_at IS NULL AND v.status NOT IN ('created', 'uploading', 'upload_expired')
            ORDER BY v.recorded_at DESC LIMIT ?
            """,
        ).use { statement ->
            statement.bind(account, limit)
            statement.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        val id = rs.getObject("id", UUID::class.java)
                        add(
                            AdminVideo(
                                id = id.toString(),
                                recordedAt = rs.getTimestamp("recorded_at").toInstant().toString(),
                                durationMs = rs.getLong("duration_ms"),
                                status = rs.getString("status"),
                                location = (rs.getObject("lat") as Double?)?.let {
                                    Location(
                                        it, rs.getDouble("lon"), rs.getString("location_precision"),
                                        rs.getString("place_name"),
                                    )
                                },
                                language = rs.getString("language"),
                                transcript = rs.getString("text"),
                                mood = Mood(rs.getString("mood_model"), rs.getString("mood_user")),
                                moodEdits = rows(
                                    "SELECT mood, created_at FROM mood_edits WHERE video_id = ? ORDER BY id",
                                    id,
                                ) { AdminMoodEdit(it.getString(1), it.getTimestamp(2).toInstant().toString()) },
                                tags = rows(
                                    "SELECT t.name, vt.source, vt.confidence FROM video_tags vt " +
                                        "JOIN tags t ON t.id = vt.tag_id WHERE vt.video_id = ? ORDER BY vt.position, t.name",
                                    id,
                                ) {
                                    val confidence = it.getFloat(3).takeUnless { _ -> it.wasNull() }
                                    AdminTag(it.getString(1), it.getString(2), confidence)
                                },
                                steps = rows(
                                    "SELECT step, status, attempts, error FROM processing_jobs WHERE video_id = ? " +
                                        "ORDER BY updated_at",
                                    id,
                                ) { AdminStep(it.getString(1), it.getString(2), it.getInt(3), it.getString(4)) },
                                log = rows(
                                    "SELECT * FROM processing_log WHERE video_id = ? ORDER BY id",
                                    id,
                                ) {
                                    LogEntry(
                                        it.getString("step"), it.getString("model"), it.getLong("duration_ms"),
                                        it.getString("input"), it.getString("output"), it.getString("error"),
                                        it.getTimestamp("created_at").toInstant().toString(),
                                    )
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

internal fun AuthenticationConfig.adminAuthentication(services: Services, admin: AdminConfig) {
    bearer("admin") {
        authenticate { credential ->
            withContext(Dispatchers.IO) {
                services.tokens.verify(credential.token)
                    ?.takeIf { it.emailVerified && it.email?.lowercase() in admin.emails }
                    ?.let(services.accounts::resolve)
            }
        }
    }
}

internal fun Route.adminRoutes(services: Services, admin: AdminConfig) {
    fun page(path: String, resource: String, type: ContentType) = get(path) {
        val text = checkNotNull(javaClass.getResource("/admin/$resource")).readText()
        call.response.header("Cache-Control", "no-store")
        call.response.header("X-Frame-Options", "DENY")
        call.respondText(text, type)
    }
    page("/admin", "index.html", ContentType.Text.Html)
    page("/admin/app.js", "app.js", ContentType.Text.JavaScript)
    get("/admin/config") { call.respond(admin.web) }
    authenticate("admin") {
        get("/admin/api/events") {
            val account = checkNotNull(call.principal<Account>())
            call.response.header("Cache-Control", "no-store")
            call.respond(ClientEvents(withContext(Dispatchers.IO) { services.clientEvents.list(account.id) }))
        }
        get("/admin/api/videos") {
            val account = checkNotNull(call.principal<Account>())
            call.response.header("Cache-Control", "no-store")
            call.respond(AdminVideos(withContext(Dispatchers.IO) { admin.repository.videos(account.id) }))
        }
    }
}
