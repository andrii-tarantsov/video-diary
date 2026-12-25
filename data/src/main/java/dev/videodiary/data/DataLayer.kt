package dev.videodiary.data

import android.content.Context
import dev.videodiary.domain.NoteRepository
import dev.videodiary.sync.SyncController

/** Everything the app needs from the data module; the database and the server client stay hidden behind it. */
class DataLayer(context: Context) {
    private val database = AppDatabase.create(context)

    val notes: NoteRepository = LocalNoteRepository(database.videoNoteDao())

    val settings = SettingsStore(context)

    /** Null if this build has no server address. */
    val sync: SyncController? = SyncController.create(context, database.syncDao(), settings)
}
