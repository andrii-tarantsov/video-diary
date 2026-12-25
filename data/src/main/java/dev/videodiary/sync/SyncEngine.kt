package dev.videodiary.sync

import android.util.Log
import dev.videodiary.data.SyncDao
import dev.videodiary.data.VideoNoteEntity
import dev.videodiary.domain.Tags
import kotlin.coroutines.cancellation.CancellationException
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** What the engine remembers between runs. */
interface SyncMemory {
    /** Server account whose notes are on this phone. */
    var accountId: String?
    var cursor: String?
}

/** The notes on the phone belong to another account than the one that is signed in. */
class OtherAccountException : Exception("This diary was synchronised with another account")

data class SyncResult(
    /** Videos wait for an unmetered network. */
    val uploadsWaiting: Boolean,
    /** The server is still working on videos that this phone knows. */
    val processing: Boolean,
)

/**
 * Combines tags changed on both sides. [base] is the last state known to both: what was added on either side stays,
 * what was removed on either side goes.
 */
fun mergeTags(base: List<String>, local: List<String>, remote: List<String>): List<String> =
    remote.filter { it in local || it !in base } + local.filter { it !in base && it !in remote }

class SyncEngine(
    private val dao: SyncDao,
    private val api: ServerApi,
    private val uploader: ResumableUploader,
    private val memory: SyncMemory,
    /** Called with the id of the video and the percentage of its file that is sent. */
    private val onUploadProgress: (String, Int) -> Unit = { _, _ -> },
    /** Technical event: name, id of the video, short detail without diary content. */
    private val onEvent: (String, String?, String) -> Unit = { _, _, _ -> },
) {
    /** Sends local changes, then fetches changes made elsewhere. Throws IOException if a retry makes sense. */
    suspend fun sync(uploadsAllowed: Boolean): SyncResult {
        val remote = api.account()
        val account = remote.id
        if (memory.accountId != null && memory.accountId != account) throw OtherAccountException()
        memory.accountId = account

        for (note in dao.deleted()) {
            try {
                api.delete(note.uuid)
            } catch (e: ApiException) {
                // 404: the server never had the note, or it is already deleted there.
                if (e.status != 404) throw e
            }
            dao.remove(note.id)
        }

        var waiting = false
        // Without the feature the notes stay on the phone; they are sent once the plan includes it.
        val toSend = if (remote.has("cloud_sync")) dao.unsynced() else emptyList()
        for (note in toSend) {
            try {
                if (!push(note, uploadsAllowed)) waiting = true
            } catch (e: ApiException) {
                if (e.status == 401) throw e
                // One refused note does not stop the others.
                Log.w(TAG, "Note ${note.uuid} was refused", e)
                dao.setError(note.id, e.code)
            }
        }
        return SyncResult(uploadsWaiting = waiting, processing = pull())
    }

    /** Makes the server record of a note without waiting for its file. Returns null if the note is gone. */
    suspend fun register(id: Long): VideoNoteEntity? {
        val note = dao.byId(id) ?: return null
        if (note.remoteId == null) adopt(note, create(note, File(note.filePath)), base = Tags.decode(note.tags))
        return dao.find(note.uuid)
    }

    /** Takes over results that the server returned outside a synchronisation. */
    suspend fun take(uuid: String, video: RemoteVideo) {
        val note = dao.find(uuid) ?: return
        adopt(note, video, base = Tags.decode(note.syncedTags))
    }

    /** Returns false if the video file still has to be uploaded. */
    private suspend fun push(note: VideoNoteEntity, uploadsAllowed: Boolean): Boolean {
        val file = File(note.filePath)
        if (note.remoteId == null) {
            adopt(note, create(note, file), base = Tags.decode(note.tags))
        }
        var uploaded = note.uploaded
        if (!uploaded && uploadsAllowed) {
            try {
                upload(note, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onEvent("upload_error", note.uuid, Telemetry.describe(e))
                throw e
            }
            uploaded = true
        }
        pushTags(note.uuid)
        pushMood(note.uuid)
        pushLocation(note.uuid)
        return uploaded
    }

    private suspend fun create(note: VideoNoteEntity, file: File): RemoteVideo = try {
        api.create(
            RemoteNewVideo(
                id = note.uuid,
                recordedAt = Instant.ofEpochMilli(note.createdAt).toString(),
                durationMs = note.durationMs,
                sizeBytes = file.length(),
                contentType = "video/mp4",
                tags = Tags.decode(note.tags),
                location = note.location(),
            ),
        )
    } catch (e: ApiException) {
        // An earlier request was stored, but its answer was lost and the tags have changed since.
        if (e.code != "id_taken") throw e
        api.video(note.uuid)
    }

    private suspend fun upload(note: VideoNoteEntity, file: File) {
        val size = file.length().coerceAtLeast(1)
        val progress = { sent: Long -> onUploadProgress(note.uuid, (sent * 100 / size).toInt()) }
        val started = System.currentTimeMillis()
        onEvent("upload_start", note.uuid, "bytes=$size session=${if (note.uploadUrl == null) "new" else "saved"}")
        try {
            val saved = note.uploadUrl
            if (saved == null || !uploader.upload(file, saved, progress)) {
                val url = api.startUpload(note.uuid)
                dao.setUploadUrl(note.id, url)
                if (!uploader.upload(file, url, progress)) throw IOException("The new upload session is gone")
            }
            api.completeUpload(note.uuid, file.length(), Crc32c.ofFile(file))
        } catch (e: ApiException) {
            // The session is of no use after a refusal; the next run starts a new one.
            dao.setUploadUrl(note.id, null)
            if (e.code != "already_uploaded") throw e
        }
        dao.setUploaded(note.id)
        onEvent("upload_done", note.uuid, "seconds=${(System.currentTimeMillis() - started) / 1000}")
    }

    private suspend fun pushTags(uuid: String) {
        repeat(MAX_CONFLICTS) {
            val note = dao.find(uuid) ?: return
            if (note.deletedAt != null || note.tags == note.syncedTags) return
            try {
                val sent = Tags.decode(note.tags)
                adopt(note, api.setTags(uuid, note.remoteVersion, sent), base = sent)
            } catch (e: ApiException) {
                if (e.status != 412) throw e
                adopt(note, api.video(uuid), base = Tags.decode(note.syncedTags))
            }
        }
    }

    private suspend fun pushMood(uuid: String) {
        repeat(MAX_CONFLICTS) {
            val note = dao.find(uuid) ?: return
            if (note.deletedAt != null || note.moodUser == note.syncedMoodUser) return
            try {
                val video = api.setMood(uuid, note.remoteVersion, note.moodUser.orEmpty())
                adopt(note, video, base = Tags.decode(note.syncedTags))
            } catch (e: ApiException) {
                if (e.status != 412) throw e
                adopt(note, api.video(uuid), base = Tags.decode(note.syncedTags))
            }
        }
    }

    private fun VideoNoteEntity.location(): RemoteLocation? =
        if (lat != null && lon != null) {
            RemoteLocation(lat, lon, if (locationExact) "exact" else "coarse", placeName)
        } else {
            null
        }

    private suspend fun pushLocation(uuid: String) {
        repeat(MAX_CONFLICTS) {
            val note = dao.find(uuid) ?: return
            val location = note.location() ?: return
            if (note.deletedAt != null || note.locationSent) return
            try {
                adopt(note, api.setLocation(uuid, note.remoteVersion, location), base = Tags.decode(note.syncedTags))
                dao.setLocationSent(note.id, location.lat, location.lon, location.placeName)
            } catch (e: ApiException) {
                if (e.status != 412) throw e
                adopt(note, api.video(uuid), base = Tags.decode(note.syncedTags))
            }
        }
    }

    /** Returns true if the server is still processing one of the changed videos. */
    private suspend fun pull(): Boolean {
        // Rows can become visible slightly out of order, so the last minutes are read again.
        var cursor = memory.cursor?.let {
            val at = Instant.parse(it.substringBefore(',')).minus(OVERLAP)
            "$at,${UUID(0, 0)}"
        }
        var processing = false
        while (true) {
            val page = api.changes(cursor)
            page.items.forEach { if (applyChange(it)) processing = true }
            val next = page.nextCursor
            if (next == null || page.items.isEmpty()) break
            cursor = next
            memory.cursor = next
        }
        return processing
    }

    private suspend fun applyChange(change: RemoteChange): Boolean {
        val note = dao.find(change.id)
        if (change.op == "delete") {
            if (note != null) {
                dao.remove(note.id)
                if (note.filePath.isNotEmpty()) File(note.filePath).delete()
            }
            return false
        }
        if (note?.deletedAt != null) return false
        if (note != null && note.remoteVersion >= change.version) return note.remoteStatus in PROCESSING
        val video = try {
            api.video(change.id)
        } catch (e: ApiException) {
            // Deleted since the page was read; the deletion follows in the feed.
            if (e.status == 404) return false
            throw e
        }
        if (note != null) {
            adopt(note, video, base = Tags.decode(note.syncedTags))
            video.location?.let {
                dao.adoptLocation(note.id, it.lat, it.lon, it.precision == "exact", it.placeName)
            }
        } else if (video.status !in WITHOUT_FILE) {
            val tags = Tags.encode(video.tags.map { it.name })
            dao.insert(
                VideoNoteEntity(
                    filePath = "",
                    createdAt = Instant.parse(video.recordedAt).toEpochMilli(),
                    durationMs = video.durationMs,
                    tags = tags,
                    remoteId = video.id,
                    uuid = video.id,
                    updatedAt = System.currentTimeMillis(),
                    remoteVersion = video.version,
                    syncedTags = tags,
                    uploaded = true,
                    remoteStatus = video.status,
                    transcriptStatus = video.transcript.status,
                    moodModel = video.mood.detected,
                    moodUser = video.mood.user,
                    moodReason = video.mood.reason,
                    syncedMoodUser = video.mood.user,
                    lat = video.location?.lat,
                    lon = video.location?.lon,
                    locationExact = video.location?.precision == "exact",
                    placeName = video.location?.placeName,
                    locationSent = true,
                ),
            )
        }
        return video.status in PROCESSING
    }

    /** Takes over the server record. If the user changes the tags at this moment, the next run repeats it. */
    private suspend fun adopt(note: VideoNoteEntity, video: RemoteVideo, base: List<String>) {
        val remote = video.tags.map { it.name }
        dao.applyRemote(
            id = note.id,
            version = video.version,
            status = video.status,
            transcriptStatus = video.transcript.status,
            tags = Tags.encode(mergeTags(base, Tags.decode(note.tags), remote)),
            syncedTags = Tags.encode(remote),
            expectedTags = note.tags,
            moodModel = video.mood.detected,
            remoteMoodUser = video.mood.user,
            moodReason = video.mood.reason,
        )
    }

    private companion object {
        const val TAG = "SyncEngine"
        const val MAX_CONFLICTS = 3
        val OVERLAP: Duration = Duration.ofMinutes(5)
        val PROCESSING = setOf("uploaded", "processing")
        val WITHOUT_FILE = setOf("created", "uploading", "upload_expired")
    }
}
