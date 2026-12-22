package dev.videodiary.data

import dev.videodiary.util.Tags
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A diary note as the UI sees it. */
data class VideoNote(
    val id: Long,
    val filePath: String,
    val createdAt: Long,
    val durationMs: Long,
    val tags: List<String>,
    val width: Int,
    val height: Int,
    val uuid: String,
    /** None for a note that was recorded on another phone; the video is then played from the server. */
    val hasLocalFile: Boolean,
    /** Status of the transcript on the server, null if the note is not synchronised. */
    val transcriptStatus: String?,
    /** True when the server has the video file. */
    val uploaded: Boolean,
    /** Why the server did not accept the note; null if there was no error. */
    val syncError: String?,
    val moodModel: String?,
    val moodUser: String?,
)

/** A recording that has not been stored yet. */
data class NewVideoNote(
    val filePath: String,
    val createdAt: Long,
    val durationMs: Long,
    val tags: List<String>,
    val width: Int,
    val height: Int,
)

/**
 * Contract for note storage.
 *
 * The notes are kept on the phone (Room and files in internal storage). The sync package copies them to the server.
 */
interface NoteRepository {
    fun observeNotes(): Flow<List<VideoNote>>
    suspend fun add(note: NewVideoNote): Long
    suspend fun updateTags(id: Long, tags: List<String>)
    /** Null returns to the automatic mood. */
    suspend fun updateMood(id: Long, mood: String?)
    suspend fun delete(note: VideoNote)
}

class LocalNoteRepository(private val dao: VideoNoteDao) : NoteRepository {

    override fun observeNotes(): Flow<List<VideoNote>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun add(note: NewVideoNote): Long = dao.insert(
        VideoNoteEntity(
            filePath = note.filePath,
            createdAt = note.createdAt,
            durationMs = note.durationMs,
            tags = Tags.encode(note.tags),
            uuid = UUID.randomUUID().toString(),
            updatedAt = System.currentTimeMillis(),
            width = note.width,
            height = note.height,
        ),
    )

    override suspend fun updateTags(id: Long, tags: List<String>) {
        dao.updateTags(id, Tags.encode(tags), System.currentTimeMillis())
    }

    override suspend fun updateMood(id: Long, mood: String?) {
        dao.updateMood(id, mood, System.currentTimeMillis())
    }

    override suspend fun delete(note: VideoNote) {
        // The row stays as a deletion marker; the video file is removed.
        dao.markDeleted(note.id, System.currentTimeMillis())
        if (note.hasLocalFile) File(note.filePath).delete()
    }

    private fun VideoNoteEntity.toDomain() = VideoNote(
        id = id,
        filePath = filePath,
        createdAt = createdAt,
        durationMs = durationMs,
        tags = Tags.decode(tags),
        width = width,
        height = height,
        uuid = uuid,
        hasLocalFile = filePath.isNotEmpty(),
        transcriptStatus = transcriptStatus,
        uploaded = uploaded,
        syncError = syncError,
        moodModel = moodModel,
        moodUser = moodUser,
    )
}
