package dev.videodiary.data

import dev.videodiary.util.Tags
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A diary note as the UI sees it. */
data class VideoNote(
    val id: Long,
    val filePath: String,
    val createdAt: Long,
    val durationMs: Long,
    val tags: List<String>,
)

/**
 * Contract for note storage.
 *
 * Currently only [LocalNoteRepository] exists (phone, Room + files in internal storage).
 * To add a server, implement e.g. RemoteNoteRepository, which implements
 * the same interface, and wrap the local repository in a sync layer.
 */
interface NoteRepository {
    fun observeNotes(): Flow<List<VideoNote>>
    suspend fun add(filePath: String, createdAt: Long, durationMs: Long, tags: List<String>): Long
    suspend fun updateTags(note: VideoNote, tags: List<String>)
    suspend fun delete(note: VideoNote)
}

class LocalNoteRepository(private val dao: VideoNoteDao) : NoteRepository {

    override fun observeNotes(): Flow<List<VideoNote>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun add(
        filePath: String,
        createdAt: Long,
        durationMs: Long,
        tags: List<String>,
    ): Long = dao.insert(
        VideoNoteEntity(
            filePath = filePath,
            createdAt = createdAt,
            durationMs = durationMs,
            tags = Tags.encode(tags),
        ),
    )

    override suspend fun updateTags(note: VideoNote, tags: List<String>) {
        dao.update(note.toEntity().copy(tags = Tags.encode(tags)))
    }

    override suspend fun delete(note: VideoNote) {
        dao.delete(note.toEntity())
        File(note.filePath).delete()
    }

    private fun VideoNoteEntity.toDomain() = VideoNote(
        id = id,
        filePath = filePath,
        createdAt = createdAt,
        durationMs = durationMs,
        tags = Tags.decode(tags),
    )

    private fun VideoNote.toEntity() = VideoNoteEntity(
        id = id,
        filePath = filePath,
        createdAt = createdAt,
        durationMs = durationMs,
        tags = Tags.encode(tags),
    )
}
