package dev.videodiary.server

import java.security.MessageDigest
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import javax.sql.DataSource
import kotlinx.serialization.json.Json

sealed interface CreateResult {
    data class Created(val video: Video) : CreateResult
    data class Existing(val video: Video) : CreateResult

    /** The id is taken by a different payload, by a deleted video or by another account. */
    data object Conflict : CreateResult
}

sealed interface ChangeResult {
    data class Done(val video: Video) : ChangeResult
    data class VersionMismatch(val current: Int) : ChangeResult
    data object NotFound : ChangeResult
}

/** Position in a list ordered by a timestamp and an id. */
data class Cursor(val at: Instant, val id: UUID) {
    override fun toString() = "$at,$id"

    companion object {
        fun parse(value: String): Cursor? = runCatching {
            val (at, id) = value.split(",", limit = 2)
            Cursor(Instant.parse(at), UUID.fromString(id))
        }.getOrNull()
    }
}

data class VideoFilter(
    /** A video must have all of these tags. */
    val tags: List<String> = emptyList(),
    val from: Instant? = null,
    val to: Instant? = null,
    val limit: Int = 50,
    val after: Cursor? = null,
)

/** Video records in PostgreSQL. Every operation is limited to the records of one account. */
class VideoRepository(private val db: DataSource) {

    fun create(account: UUID, video: NewVideo): CreateResult = db.transaction { c ->
        val id = UUID.fromString(video.id)
        val hash = sha256(Json.encodeToString(video))
        val inserted = c.prepareStatement(
            """
            INSERT INTO videos (id, account_id, recorded_at, duration_ms, size_bytes, content_type, request_hash,
                                lat, lon, location_precision, place_name)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING
            """,
        ).use {
            it.bind(
                id, account, Instant.parse(video.recordedAt), video.durationMs, video.sizeBytes, video.contentType, hash,
            )
            it.setObject(8, video.location?.lat, java.sql.Types.DOUBLE)
            it.setObject(9, video.location?.lon, java.sql.Types.DOUBLE)
            it.setString(10, video.location?.precision)
            it.setString(11, video.location?.placeName)
            it.executeUpdate() == 1
        }
        if (inserted) {
            setUserTags(c, account, id, video.tags)
            return@transaction CreateResult.Created(checkNotNull(find(c, account, id)))
        }
        val sameRequest = c.prepareStatement(
            "SELECT 1 FROM videos WHERE id = ? AND account_id = ? AND request_hash = ? AND deleted_at IS NULL",
        ).use { it.bind(id, account, hash); it.executeQuery().use(ResultSet::next) }
        if (sameRequest) CreateResult.Existing(checkNotNull(find(c, account, id))) else CreateResult.Conflict
    }

    fun find(account: UUID, id: UUID): Video? = db.transaction { c -> find(c, account, id) }

    /** Newest recordings first. */
    fun list(account: UUID, filter: VideoFilter = VideoFilter()): VideoList = db.transaction { c ->
        val names = filter.tags.map { it.lowercase() }.distinct()
        val sql = buildString {
            append("$SELECT WHERE v.account_id = ? AND v.deleted_at IS NULL")
            if (filter.from != null) append(" AND v.recorded_at >= ?")
            if (filter.to != null) append(" AND v.recorded_at <= ?")
            if (filter.after != null) append(" AND (v.recorded_at, v.id) < (?, ?)")
            names.forEach { _ ->
                append(
                    " AND EXISTS (SELECT 1 FROM video_tags vt JOIN tags t ON t.id = vt.tag_id" +
                        " WHERE vt.video_id = v.id AND lower(t.name) = lower(?))",
                )
            }
            append(" ORDER BY v.recorded_at DESC, v.id DESC LIMIT ?")
        }
        val args = listOfNotNull<Any>(account, filter.from, filter.to, filter.after?.at, filter.after?.id) +
            names + (filter.limit + 1)
        val rows = c.prepareStatement(sql).use {
            it.bind(*args.toTypedArray())
            it.executeQuery().use { rs -> generateSequence { if (rs.next()) rs.toVideo() else null }.toList() }
        }
        val page = rows.take(filter.limit)
        val next = page.lastOrNull()?.takeIf { rows.size > filter.limit }
            ?.let { Cursor(Instant.parse(it.recordedAt), UUID.fromString(it.id)).toString() }
        VideoList(withTags(c, page), next)
    }

    fun update(account: UUID, id: UUID, expectedVersion: Int, patch: VideoPatch): ChangeResult =
        change(account, id, expectedVersion) { c ->
            patch.location?.let { location ->
                c.prepareStatement(
                    "UPDATE videos SET lat = ?, lon = ?, location_precision = ?, place_name = ? WHERE id = ?",
                ).use {
                    it.setDouble(1, location.lat)
                    it.setDouble(2, location.lon)
                    it.setString(3, location.precision)
                    it.setString(4, location.placeName)
                    it.setObject(5, id)
                    it.executeUpdate()
                }
            }
            c.prepareStatement(
                """
                UPDATE videos SET version = version + 1, updated_at = now(),
                    title = CASE WHEN ?::text IS NULL THEN title ELSE nullif(?, '') END,
                    note = CASE WHEN ?::text IS NULL THEN note ELSE nullif(?, '') END
                WHERE id = ?
                """,
            ).use {
                it.setString(1, patch.title)
                it.setString(2, patch.title)
                it.setString(3, patch.note)
                it.setString(4, patch.note)
                it.setObject(5, id)
                it.executeUpdate()
            }
            if (patch.tags != null) replaceTags(c, account, id, patch.tags)
            if (patch.mood != null) setMood(c, id, patch.mood)
        }

    private fun setMood(c: Connection, video: UUID, mood: String) {
        val changed = c.prepareStatement(
            "UPDATE videos SET mood_user = nullif(?, '') WHERE id = ? AND mood_user IS DISTINCT FROM nullif(?, '')",
        ).use { it.bind(mood, video, mood); it.executeUpdate() > 0 }
        if (changed) {
            c.prepareStatement("INSERT INTO mood_edits (video_id, mood) VALUES (?, nullif(?, ''))")
                .use { it.bind(video, mood); it.executeUpdate() }
        }
    }

    /** Records that an upload session was opened. Allowed until the file has been accepted. */
    fun markUploading(account: UUID, id: UUID): Video? = db.transaction { c ->
        c.prepareStatement(
            """
            UPDATE videos SET status = 'uploading', upload_started_at = now(), updated_at = now(), version = version + 1
            WHERE account_id = ? AND id = ? AND deleted_at IS NULL
                AND status IN ('created', 'uploading', 'upload_expired')
            """,
        ).use { it.bind(account, id); if (it.executeUpdate() == 0) return@transaction null }
        find(c, account, id)
    }

    /** Records that the uploaded file was verified. Returns null if the video is not waiting for a file. */
    fun markUploaded(account: UUID, id: UUID, crc32c: String): Video? = db.transaction { c ->
        c.prepareStatement(
            """
            UPDATE videos SET status = 'uploaded', crc32c = ?, updated_at = now(), version = version + 1
            WHERE account_id = ? AND id = ? AND deleted_at IS NULL AND status = 'uploading'
            """,
        ).use { it.bind(crc32c, account, id); if (it.executeUpdate() == 0) return@transaction null }
        find(c, account, id)
    }

    /** Marks the video as deleted. The row stays as a tombstone for the changes feed. */
    fun delete(account: UUID, id: UUID, expectedVersion: Int?): ChangeResult = db.transaction { c ->
        val video = lock(c, account, id) ?: return@transaction ChangeResult.NotFound
        if (expectedVersion != null && video.version != expectedVersion) {
            return@transaction ChangeResult.VersionMismatch(video.version)
        }
        c.prepareStatement(
            "UPDATE videos SET deleted_at = now(), updated_at = now(), version = version + 1 WHERE id = ?",
        ).use { it.bind(id); it.executeUpdate() }
        c.prepareStatement("DELETE FROM transcript_chunks WHERE video_id = ?").use { it.bind(id); it.executeUpdate() }
        ChangeResult.Done(video.copy(version = video.version + 1))
    }

    /** Changes after [since], oldest first, including deletions. */
    fun changes(account: UUID, since: Cursor?, limit: Int): ChangeList = db.transaction { c ->
        val condition = if (since == null) "" else "AND (updated_at, id) > (?, ?)"
        val args = listOfNotNull<Any>(account, since?.at, since?.id, limit)
        c.prepareStatement(
            """
            SELECT id, version, updated_at, deleted_at IS NOT NULL AS deleted FROM videos
            WHERE account_id = ? $condition ORDER BY updated_at, id LIMIT ?
            """,
        ).use {
            it.bind(*args.toTypedArray())
            it.executeQuery().use { rs ->
                var last = since
                val items = buildList {
                    while (rs.next()) {
                        val id = rs.getObject("id", UUID::class.java)
                        last = Cursor(rs.instant("updated_at"), id)
                        val op = if (rs.getBoolean("deleted")) "delete" else "upsert"
                        add(Change("video", id.toString(), op, rs.getInt("version")))
                    }
                }
                ChangeList(items, last?.toString())
            }
        }
    }

    /** Full-text search in transcripts, titles, notes and tags. Best matches first. Matched words are in <b></b>. */
    fun search(account: UUID, text: String, limit: Int): SearchResult = db.transaction { c ->
        c.prepareStatement(
            """
            WITH query AS (SELECT websearch_to_tsquery('simple', ?) AS q),
            docs AS (
                SELECT v.id, v.recorded_at, t.text, coalesce(t.tsv, ''::tsvector) AS spoken,
                    to_tsvector('simple', concat_ws(' ', v.title, v.note,
                        (SELECT string_agg(g.name, ' ') FROM video_tags vt JOIN tags g ON g.id = vt.tag_id
                         WHERE vt.video_id = v.id))) AS written
                FROM videos v LEFT JOIN transcripts t ON t.video_id = v.id
                WHERE v.account_id = ? AND v.deleted_at IS NULL
            )
            SELECT id, ts_rank(setweight(written, 'A') || spoken, q) AS score,
                CASE WHEN spoken @@ q THEN ts_headline('simple', text, q) END AS snippet
            FROM docs, query WHERE (written || spoken) @@ q ORDER BY score DESC, recorded_at DESC LIMIT ?
            """,
        ).use {
            it.bind(text, account, limit)
            it.executeQuery().use { rs ->
                SearchResult(
                    buildList { while (rs.next()) add(SearchHit(rs.getString(1), rs.getFloat(2), rs.getString(3))) },
                )
            }
        }
    }

    private fun change(account: UUID, id: UUID, expectedVersion: Int, block: (Connection) -> Unit): ChangeResult =
        db.transaction { c ->
            val video = lock(c, account, id) ?: return@transaction ChangeResult.NotFound
            if (video.version != expectedVersion) return@transaction ChangeResult.VersionMismatch(video.version)
            block(c)
            ChangeResult.Done(checkNotNull(find(c, account, id)))
        }

    private fun lock(c: Connection, account: UUID, id: UUID): Video? = find(c, account, id, "FOR UPDATE OF v")

    private fun find(c: Connection, account: UUID, id: UUID, suffix: String = ""): Video? {
        val video = c.prepareStatement(
            "$SELECT WHERE v.account_id = ? AND v.id = ? AND v.deleted_at IS NULL $suffix",
        ).use {
            it.bind(account, id)
            it.executeQuery().use { rs -> if (rs.next()) rs.toVideo() else null }
        }
        return video?.let { withTags(c, listOf(it)).single() }
    }

    private fun withTags(c: Connection, videos: List<Video>): List<Video> {
        if (videos.isEmpty()) return videos
        val ids = c.createArrayOf("uuid", videos.map { UUID.fromString(it.id) }.toTypedArray())
        val tags = c.prepareStatement(
            """
            SELECT vt.video_id, t.name, vt.source, vt.confidence FROM video_tags vt JOIN tags t ON t.id = vt.tag_id
            WHERE vt.video_id = ANY (?) ORDER BY vt.source DESC, vt.position, t.name
            """,
        ).use {
            it.setArray(1, ids)
            it.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        val confidence = rs.getFloat("confidence").takeUnless { rs.wasNull() }
                        add(rs.getString("video_id") to VideoTag(rs.getString("name"), rs.getString("source"), confidence))
                    }
                }
            }
        }.groupBy({ it.first }, { it.second })
        return videos.map { it.copy(tags = tags[it.id].orEmpty()) }
    }

    /** Keeps the automatic tags that are still in [names] and makes every other name a user tag. */
    private fun replaceTags(c: Connection, account: UUID, video: UUID, names: List<String>) {
        val keep = c.createArrayOf("text", names.map { it.trim() }.toTypedArray())
        c.prepareStatement(
            """
            DELETE FROM video_tags vt USING tags t WHERE t.id = vt.tag_id AND vt.video_id = ?
                AND (vt.source = 'user' OR lower(t.name) NOT IN (SELECT lower(n) FROM unnest(?::text[]) AS n))
            """,
        ).use {
            it.setObject(1, video)
            it.setArray(2, keep)
            it.executeUpdate()
        }
        setUserTags(c, account, video, names)
    }

    private fun setUserTags(c: Connection, account: UUID, video: UUID, names: List<String>) {
        names.map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { position, name ->
            c.prepareStatement(
                """
                WITH tag AS (
                    INSERT INTO tags (account_id, name) VALUES (?, ?)
                    ON CONFLICT (account_id, lower(name)) DO UPDATE SET name = tags.name RETURNING id
                )
                INSERT INTO video_tags (video_id, tag_id, source, position) SELECT ?, id, 'user', ? FROM tag
                ON CONFLICT (video_id, tag_id) DO NOTHING
                """,
            ).use { it.bind(account, name, video, position); it.executeUpdate() }
        }
    }

    private fun ResultSet.toVideo(): Video {
        val lat = getDouble("lat").takeUnless { wasNull() }
        return Video(
            id = getString("id"),
            status = getString("status"),
            version = getInt("version"),
            recordedAt = instant("recorded_at").toString(),
            durationMs = getLong("duration_ms"),
            sizeBytes = getLong("size_bytes"),
            contentType = getString("content_type"),
            title = getString("title"),
            note = getString("note"),
            location = lat?.let {
                Location(it, getDouble("lon"), getString("location_precision"), getString("place_name"))
            },
            transcript = TranscriptState(getString("transcript_status"), getString("transcript_language")),
            mood = Mood(getString("mood_model"), getString("mood_user"), getString("mood_reason")),
            createdAt = instant("created_at").toString(),
            updatedAt = instant("updated_at").toString(),
        )
    }

    private companion object {
        const val SELECT = """
            SELECT v.*, tr.language AS transcript_language,
                CASE WHEN tr.video_id IS NOT NULL THEN 'ready'
                     WHEN j.status IN ('pending', 'running') THEN 'pending'
                     WHEN j.status = 'failed' THEN 'failed'
                     WHEN j.status = 'skipped' THEN 'disabled'
                     ELSE 'none' END AS transcript_status
            FROM videos v
            LEFT JOIN transcripts tr ON tr.video_id = v.id
            LEFT JOIN processing_jobs j ON j.video_id = v.id AND j.step = 'stt'"""
    }
}

/** Binds non-null values in order. Instants are passed as timestamptz. */
internal fun PreparedStatement.bind(vararg values: Any?) = values.forEachIndexed { i, value ->
    setObject(i + 1, if (value is Instant) value.atOffset(ZoneOffset.UTC) else value)
}

internal fun ResultSet.instant(column: String): Instant = getObject(column, OffsetDateTime::class.java).toInstant()

private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
