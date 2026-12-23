package dev.videodiary

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import dev.videodiary.data.DataLayer
import dev.videodiary.domain.NoteRepository
import dev.videodiary.domain.SettingsRepository
import dev.videodiary.sync.SyncController
import dev.videodiary.sync.SyncHost
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class VideoDiaryApp : Application(), ImageLoaderFactory, SyncHost {

    override val syncController: SyncController? get() = container.sync

    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // A crash is written to the file of technical events and sent at the next start.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val sync = container.sync
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { sync?.logEvent("crash", "${thread.name}: ${error.stackTraceToString()}") }
            previous?.uncaughtException(thread, error)
        }
    }

    // Coil can extract a frame from a video file, which is how list previews are shown.
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}

/** Simple manual DI. */
class AppContainer(context: Context) {
    private val data = DataLayer(context)

    /** Folder with video files (app-internal storage, not visible in the gallery). */
    val videosDir: File = File(context.filesDir, "videos").apply { mkdirs() }

    val notes: NoteRepository = data.notes
    val settings: SettingsRepository = data.settings
    val sync: SyncController? = data.sync

    /** Outlives any screen, so a finished recording is saved even if the activity is closing. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}
