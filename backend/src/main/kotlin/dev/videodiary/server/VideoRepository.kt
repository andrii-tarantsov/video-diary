package dev.videodiary.server

import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

sealed interface CreateResult {
    data class Created(val video: Video) : CreateResult
    data class Existing(val video: Video) : CreateResult

    /** The id is taken by a different payload or by another user. */
    data object Conflict : CreateResult
}

/** Storage of video records. Every operation is limited to the records of one user. */
interface VideoRepository {
    fun create(userId: String, video: NewVideo): CreateResult
    fun find(userId: String, id: String): Video?
    fun list(userId: String): List<Video>
}

/** Keeps records in memory. They are lost on restart; PostgreSQL storage replaces it. */
class InMemoryVideoRepository : VideoRepository {
    private data class Row(val userId: String, val request: NewVideo, val video: Video)

    private val rows = ConcurrentHashMap<String, Row>()

    override fun create(userId: String, video: NewVideo): CreateResult {
        val record = Video(
            id = video.id,
            status = "created",
            version = 1,
            recordedAt = video.recordedAt,
            durationMs = video.durationMs,
            sizeBytes = video.sizeBytes,
            contentType = video.contentType,
            tags = video.tags,
        )
        val previous = rows.putIfAbsent(video.id, Row(userId, video, record))
        return when {
            previous == null -> CreateResult.Created(record)
            previous.userId == userId && previous.request == video -> CreateResult.Existing(previous.video)
            else -> CreateResult.Conflict
        }
    }

    override fun find(userId: String, id: String): Video? =
        rows[id]?.takeIf { it.userId == userId }?.video

    override fun list(userId: String): List<Video> =
        rows.values
            .filter { it.userId == userId }
            .map { it.video }
            .sortedByDescending { Instant.parse(it.recordedAt) }
}
