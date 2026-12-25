package dev.videodiary.data

import android.media.MediaMetadataRetriever
import java.io.File

internal data class VideoInfo(val durationMs: Long, val width: Int, val height: Int)

/** Returns null if the file is not a playable video. Blocking; call it off the main thread. */
internal fun readVideoInfo(file: File): VideoInfo? {
    if (!file.exists() || file.length() == 0L) return null
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        fun read(key: Int) = retriever.extractMetadata(key)?.toLongOrNull() ?: 0L

        val duration = read(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val width = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
        val height = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
        val rotation = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).toInt()
        val sideways = rotation == 90 || rotation == 270

        if (duration <= 0L) {
            null
        } else {
            VideoInfo(duration, if (sideways) height else width, if (sideways) width else height)
        }
    } catch (e: RuntimeException) {
        null
    } finally {
        retriever.release()
    }
}
