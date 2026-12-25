package dev.videodiary.domain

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
    /** Why the model suggested [moodModel]; shown in the developer mode. */
    val moodReason: String? = null,
    val moodUser: String?,
    /** Null if the place was not known when the note was recorded. */
    val location: GeoPoint? = null,
)
