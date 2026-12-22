package dev.videodiary.domain

import java.io.File
import kotlinx.coroutines.flow.Flow

/** Contract for note storage. */
interface NoteRepository {
    fun observeNotes(): Flow<List<VideoNote>>

    /** Stores a finished recording with the default date tag. Null if the file is not a video; it is then deleted. */
    suspend fun addRecording(file: File, createdAt: Long, location: GeoPoint?): Long?

    /** For a position that became known after the note was stored. */
    suspend fun setLocation(id: Long, location: GeoPoint)

    suspend fun updateTags(id: Long, tags: List<String>)

    /** Null returns to the automatic mood. */
    suspend fun updateMood(id: Long, mood: String?)

    suspend fun delete(note: VideoNote)
}
