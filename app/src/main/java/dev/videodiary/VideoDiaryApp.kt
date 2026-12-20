package dev.videodiary

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import dev.videodiary.data.AppDatabase
import dev.videodiary.data.LocalNoteRepository
import dev.videodiary.data.NoteRepository
import java.io.File

class VideoDiaryApp : Application(), ImageLoaderFactory {

    val container: AppContainer by lazy { AppContainer(this) }

    // Coil умеет брать кадр из видеофайла — так в списке показываются превью.
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}

/**
 * Простой ручной DI. Когда появится сервер, сюда добавится второй репозиторий
 * (или синхронизатор), а UI менять не придётся.
 */
class AppContainer(context: Context) {
    private val database = AppDatabase.create(context)

    /** Папка, где лежат видеофайлы (внутреннее хранилище приложения, не видно в галерее). */
    val videosDir: File = File(context.filesDir, "videos").apply { mkdirs() }

    val notes: NoteRepository = LocalNoteRepository(database.videoNoteDao())
}
