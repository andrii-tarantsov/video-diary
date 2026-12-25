package dev.videodiary.server

import org.slf4j.LoggerFactory
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A technical event of the app. [detail] is short text and never holds diary content. */
@Serializable
data class ClientEvent(
    val at: String,
    val name: String,
    @SerialName("video_id") val videoId: String? = null,
    val detail: String = "",
    @SerialName("received_at") val receivedAt: String? = null,
    val device: String? = null,
    @SerialName("app_build") val appBuild: Int? = null,
)

@Serializable
data class ClientEventBatch(
    val device: String,
    @SerialName("app_build") val appBuild: Int,
    val events: List<ClientEvent>,
)

@Serializable
data class ClientEvents(val items: List<ClientEvent>)

class ClientEventRepository(private val db: DataSource) {

    private val log = LoggerFactory.getLogger(ClientEventRepository::class.java)

    fun add(account: UUID, batch: ClientEventBatch) = db.transaction { c ->
        // Also written to the server log, where the developer reads them without database access. These events
        // hold times, settings, actions and errors, never diary content.
        batch.events.forEach {
            log.info(
                "Client event: build={} device={} at={} name={} video={} detail={}",
                batch.appBuild, batch.device, it.at, it.name, it.videoId, it.detail.replace('\n', ' '),
            )
        }
        c.prepareStatement(
            "INSERT INTO client_events (account_id, device, app_build, at, name, video_id, detail) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
        ).use { statement ->
            batch.events.forEach {
                statement.setObject(1, account)
                statement.setString(2, batch.device)
                statement.setInt(3, batch.appBuild)
                statement.setTimestamp(4, Timestamp.from(Instant.parse(it.at)))
                statement.setString(5, it.name)
                statement.setObject(6, it.videoId?.let(UUID::fromString))
                statement.setString(7, it.detail)
                statement.addBatch()
            }
            statement.executeBatch()
        }
        Unit
    }

    /** The newest events first. */
    fun list(account: UUID, limit: Int = 1000): List<ClientEvent> = db.transaction { c ->
        c.prepareStatement("SELECT * FROM client_events WHERE account_id = ? ORDER BY at DESC, id DESC LIMIT ?").use {
            it.bind(account, limit)
            it.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            ClientEvent(
                                at = rs.getTimestamp("at").toInstant().toString(),
                                name = rs.getString("name"),
                                videoId = rs.getString("video_id"),
                                detail = rs.getString("detail"),
                                receivedAt = rs.getTimestamp("received_at").toInstant().toString(),
                                device = rs.getString("device"),
                                appBuild = rs.getInt("app_build"),
                            ),
                        )
                    }
                }
            }
        }
    }
}
