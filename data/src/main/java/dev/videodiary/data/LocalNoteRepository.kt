package dev.videodiary.data

import dev.videodiary.domain.GeoPoint
import dev.videodiary.domain.NoteRepository
import dev.videodiary.domain.Tags
import dev.videodiary.domain.VideoNote
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The notes are kept on the phone (Room and files in internal storage). The sync package copies them to the server. */
class LocalNoteRepository(private val dao: VideoNoteDao) : NoteRepository {

    override fun observeNotes(): Flow<List<VideoNote>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun addRecording(file: File, createdAt: Long, location: GeoPoint?): Long? {
        val info = withContext(Dispatchers.IO) { readVideoInfo(file) }
        if (info == null) {
            file.delete()
            return null
        }
        return dao.insert(
            VideoNoteEntity(
                filePath = file.absolutePath,
                createdAt = createdAt,
                durationMs = info.durationMs,
                tags = Tags.encode(listOfNotNull(Tags.defaultTag(createdAt), Tags.placeTag(location?.placeName))),
                uuid = UUID.randomUUID().toString(),
                updatedAt = System.currentTimeMillis(),
                width = info.width,
                height = info.height,
                lat = location?.lat,
                lon = location?.lon,
                locationExact = location?.exact ?: false,
                placeName = location?.placeName,
            ),
        )
    }

    override suspend fun setLocation(id: Long, location: GeoPoint) {
        // The name of the place may be found after the note was saved. Its tag is added only then, once, so that
        // a tag that the user removed does not come back.
        val note = dao.note(id)
        val tag = Tags.placeTag(location.placeName)
        if (note != null && note.placeName == null && tag != null) {
            dao.updateTags(id, Tags.encode(Tags.decode(note.tags) + tag), System.currentTimeMillis())
        }
        dao.setLocation(id, location.lat, location.lon, location.exact, location.placeName, System.currentTimeMillis())
    }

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
        moodReason = moodReason,
        location = if (lat != null && lon != null) GeoPoint(lat, lon, locationExact, placeName) else null,
    )
}
