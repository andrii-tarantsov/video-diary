package dev.videodiary.server

import java.util.UUID
import javax.sql.DataSource

data class ProcessingInput(val durationMs: Long, val placeName: String?, val aiEnabled: Boolean, val done: Set<String>)

/** State of the processing steps and their results. */
class ProcessingRepository(private val db: DataSource) {

    /** Marks the video as being processed. Returns null if it is deleted, or its file is not uploaded. */
    fun begin(account: UUID, video: UUID): ProcessingInput? = db.transaction { c ->
        val input = c.prepareStatement(
            """
            SELECT v.duration_ms, v.place_name,
                a.ai_processing_enabled AND ${Entitlements.condition("a.id", "'${Entitlements.AI_PROCESSING}'")}
            FROM videos v JOIN accounts a ON a.id = v.account_id
            WHERE v.account_id = ? AND v.id = ? AND v.deleted_at IS NULL AND a.status = 'active'
                AND v.status IN ('uploaded', 'processing', 'ready', 'failed') FOR UPDATE OF v
            """,
        ).use {
            it.bind(account, video)
            it.executeQuery().use { rs ->
                if (!rs.next()) return@transaction null
                ProcessingInput(rs.getLong(1), rs.getString(2), rs.getBoolean(3), emptySet())
            }
        }
        c.prepareStatement(
            """
            UPDATE videos SET status = 'processing', updated_at = now(), version = version + 1
            WHERE id = ? AND status IN ('uploaded', 'failed')
            """,
        ).use { it.bind(video); it.executeUpdate() }
        val done = c.prepareStatement("SELECT step FROM processing_jobs WHERE video_id = ? AND status = 'done'").use {
            it.bind(video)
            it.executeQuery().use { rs -> buildSet { while (rs.next()) add(rs.getString(1)) } }
        }
        input.copy(done = done)
    }

    fun setStep(video: UUID, step: String, status: String, error: String? = null) = db.transaction { c ->
        c.prepareStatement(
            """
            INSERT INTO processing_jobs AS j (video_id, step, status, attempts, error)
            VALUES (?, ?, ?, CASE WHEN ? = 'running' THEN 1 ELSE 0 END, ?)
            ON CONFLICT (video_id, step) DO UPDATE SET status = excluded.status, error = excluded.error,
                attempts = j.attempts + excluded.attempts, updated_at = now()
            """,
        ).use {
            it.setObject(1, video)
            it.setString(2, step)
            it.setString(3, status)
            it.setString(4, status)
            it.setString(5, error)
            it.executeUpdate()
        }
        Unit
    }

    /** Ends the processing. The version increases, so that phones fetch the transcript state and the tags. */
    fun finish(video: UUID, status: String) = db.transaction { c ->
        c.prepareStatement("UPDATE videos SET status = ?, updated_at = now(), version = version + 1 WHERE id = ?")
            .use { it.bind(status, video); it.executeUpdate() }
        Unit
    }

    fun saveTranscript(video: UUID, transcript: TranscriptText) = db.transaction { c ->
        c.prepareStatement(
            """
            INSERT INTO transcripts (video_id, language, text, provider, model) VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (video_id) DO UPDATE SET language = excluded.language, text = excluded.text,
                provider = excluded.provider, model = excluded.model, created_at = now()
            """,
        ).use {
            it.setObject(1, video)
            it.setString(2, transcript.language)
            it.setString(3, transcript.text)
            it.setString(4, transcript.provider)
            it.setString(5, transcript.model)
            it.executeUpdate()
        }
        Unit
    }

    fun transcript(account: UUID, video: UUID): TranscriptText? = db.transaction { c ->
        c.prepareStatement(
            """
            SELECT t.* FROM transcripts t JOIN videos v ON v.id = t.video_id
            WHERE v.account_id = ? AND v.id = ? AND v.deleted_at IS NULL
            """,
        ).use {
            it.bind(account, video)
            it.executeQuery().use { rs ->
                if (!rs.next()) return@transaction null
                TranscriptText(
                    rs.getString("text"), rs.getString("language"), rs.getString("provider"), rs.getString("model"),
                )
            }
        }
    }

    /** Keeps what a step received and returned, to judge its quality. It is deleted together with the video. */
    fun log(video: UUID, entry: LogEntry) = db.transaction { c ->
        c.prepareStatement(
            "INSERT INTO processing_log (video_id, step, model, duration_ms, input, output, error) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
        ).use {
            it.bind(video, entry.step, entry.model, entry.durationMs, entry.input, entry.output, entry.error)
            it.executeUpdate()
        }
        Unit
    }

    /** The most used tags of the account. Date tags of the app ("20.12.2026 14:30") are left out. */
    fun frequentTags(account: UUID, limit: Int = 100): List<String> = db.transaction { c ->
        c.prepareStatement(
            """
            SELECT t.name FROM tags t JOIN video_tags vt ON vt.tag_id = t.id
            WHERE t.account_id = ? AND t.name !~ '^\d{2}\.\d{2}\.\d{4} \d{2}:\d{2}$'
            GROUP BY t.id ORDER BY count(*) DESC, t.name LIMIT ?
            """,
        ).use {
            it.bind(account, limit)
            it.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }
    }

    /** The mood found by the model. The user's own choice is stored separately and is not touched. */
    fun saveMood(video: UUID, mood: String?, reason: String?) = db.transaction { c ->
        c.prepareStatement("UPDATE videos SET mood_model = ?, mood_reason = ? WHERE id = ?")
            .use { it.bind(mood, reason, video); it.executeUpdate() }
        Unit
    }

    /** Makes phones fetch a record again after results were stored outside the processing of the file. */
    fun touch(video: UUID) = db.transaction { c ->
        c.prepareStatement("UPDATE videos SET updated_at = now(), version = version + 1 WHERE id = ?")
            .use { it.bind(video); it.executeUpdate() }
        Unit
    }

    /** Replaces the automatic tags. A tag that the user has set stays a user tag. */
    fun saveAutoTags(account: UUID, video: UUID, tags: List<SuggestedTag>) = db.transaction { c ->
        c.prepareStatement("DELETE FROM video_tags WHERE video_id = ? AND source = 'auto'")
            .use { it.bind(video); it.executeUpdate() }
        tags.forEachIndexed { position, tag ->
            c.prepareStatement(
                """
                WITH tag AS (
                    INSERT INTO tags (account_id, name) VALUES (?, ?)
                    ON CONFLICT (account_id, lower(name)) DO UPDATE SET name = tags.name RETURNING id
                )
                INSERT INTO video_tags (video_id, tag_id, source, confidence, position)
                SELECT ?, id, 'auto', ?, ? FROM tag ON CONFLICT (video_id, tag_id) DO NOTHING
                """,
            ).use { it.bind(account, tag.name, video, tag.confidence, position); it.executeUpdate() }
        }
    }
}
