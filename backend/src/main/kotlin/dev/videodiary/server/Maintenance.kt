package dev.videodiary.server

import java.sql.Connection
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource
import org.slf4j.LoggerFactory

/** Daily clean-up. Every part can be repeated: objects are deleted first, the row that points to them last. */
class Maintenance(private val db: DataSource, private val objects: ObjectStore) {
    private val log = LoggerFactory.getLogger(Maintenance::class.java)

    fun run(now: Instant = Instant.now()) {
        val accounts = ids("SELECT id FROM accounts WHERE status = 'deletion_pending'")
        accounts.forEach { account ->
            objects.deletePrefix(ObjectKeys.accountPrefix(account))
            // Identities, videos, tags and transcripts follow by ON DELETE CASCADE.
            update("DELETE FROM accounts WHERE id = ?", account)
        }

        val videos = db.transaction { c ->
            c.query("SELECT account_id, id FROM videos WHERE deleted_at < ?", now.minus(RETENTION))
        }
        videos.forEach { (account, video) ->
            objects.deletePrefix(ObjectKeys.videoPrefix(account, video))
            update("DELETE FROM videos WHERE id = ?", video)
        }

        val expired = update(
            """
            UPDATE videos SET status = 'upload_expired', updated_at = now(), version = version + 1
            WHERE status = 'uploading' AND deleted_at IS NULL AND upload_started_at < ?
            """,
            now.minus(UPLOAD_SESSION_LIFETIME),
        )
        update("DELETE FROM client_events WHERE received_at < ?", now.minus(RETENTION))
        update("DELETE FROM tags t WHERE NOT EXISTS (SELECT 1 FROM video_tags vt WHERE vt.tag_id = t.id)")
        log.info("Maintenance: {} accounts and {} videos purged, {} uploads expired", accounts.size, videos.size, expired)
    }

    private fun ids(sql: String): List<UUID> = db.transaction { c ->
        c.createStatement().use { s ->
            s.executeQuery(sql).use { rs -> buildList { while (rs.next()) add(rs.getObject(1, UUID::class.java)) } }
        }
    }

    private fun Connection.query(sql: String, vararg values: Any): List<Pair<UUID, UUID>> =
        prepareStatement(sql).use {
            it.bind(*values)
            it.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.getObject(1, UUID::class.java) to rs.getObject(2, UUID::class.java))
                }
            }
        }

    private fun update(sql: String, vararg values: Any): Int =
        db.transaction { c -> c.prepareStatement(sql).use { it.bind(*values); it.executeUpdate() } }

    private companion object {
        /** A deleted video is kept for this time (proposed in the design document). */
        val RETENTION: Duration = Duration.ofDays(30)
    }
}
