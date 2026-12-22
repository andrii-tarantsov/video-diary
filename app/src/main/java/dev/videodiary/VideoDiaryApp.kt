package dev.videodiary

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import dev.videodiary.data.AppDatabase
import dev.videodiary.data.LocalNoteRepository
import dev.videodiary.data.NoteRepository
import dev.videodiary.data.SettingsStore
import dev.videodiary.sync.SyncController
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class VideoDiaryApp : Application(), ImageLoaderFactory {

    val container: AppContainer by lazy { AppContainer(this) }

    // Coil can extract a frame from a video file, which is how list previews are shown.
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}

/** Simple manual DI. */
class AppContainer(context: Context) {
    private val database = AppDatabase.create(context)

    /** Folder with video files (app-internal storage, not visible in the gallery). */
    val videosDir: File = File(context.filesDir, "videos").apply { mkdirs() }

    val notes: NoteRepository = LocalNoteRepository(database.videoNoteDao())

    val settings = SettingsStore(context)

    /** Null if this build has no server address. */
    val sync: SyncController? = SyncController.create(context, database.syncDao(), settings)

    /** Outlives any screen, so a finished recording is saved even if the activity is closing. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}
