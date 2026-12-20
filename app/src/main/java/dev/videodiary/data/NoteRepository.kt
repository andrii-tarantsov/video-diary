package dev.videodiary.data

import dev.videodiary.util.Tags
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Запись дневника в том виде, в котором её видит UI. */
data class VideoNote(
    val id: Long,
    val filePath: String,
    val createdAt: Long,
    val durationMs: Long,
    val tags: List<String>,
)

/**
 * Контракт хранилища записей.
 *
 * Сейчас есть только [LocalNoteRepository] (телефон, Room + файлы в internal storage).
 * Для сервера достаточно добавить, например, RemoteNoteRepository, который реализует
 * этот же интерфейс, и обернуть локальный репозиторий в синхронизацию.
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
