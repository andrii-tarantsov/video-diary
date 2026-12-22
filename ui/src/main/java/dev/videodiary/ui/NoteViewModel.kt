package dev.videodiary.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.videodiary.domain.NoteRepository
import dev.videodiary.domain.SyncService
import dev.videodiary.domain.VideoNote
import dev.videodiary.domain.GeoPoint
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The notes and what can be done with one of them. */
class NoteViewModel(
    private val repository: NoteRepository,
    private val sync: SyncService?,
    /** Outlives any screen, so that a change is stored even if the activity is closing. */
    private val appScope: CoroutineScope,
) : ViewModel() {

    val notes: StateFlow<List<VideoNote>> = repository.observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveRecording(file: File, createdAt: Long, location: GeoPoint?, onSaved: (Long) -> Unit, onFailed: () -> Unit) {
        appScope.launch {
            val id = repository.addRecording(file, createdAt, location)
            if (id == null) {
                onFailed()
                return@launch
            }
            sync?.syncNow()
            onSaved(id)
        }
    }

    fun updateTags(note: VideoNote, tags: List<String>) = change { repository.updateTags(note.id, tags) }

    fun updateMood(note: VideoNote, mood: String?) = change { repository.updateMood(note.id, mood) }

    fun deleteNote(note: VideoNote) = change { repository.delete(note) }

    private fun change(block: suspend () -> Unit) {
        appScope.launch {
            block()
            sync?.syncNow()
        }
    }

    /** A note from another phone is played from the server; its address is valid for a few minutes. */
    suspend fun videoUri(note: VideoNote): Uri? =
        if (note.hasLocalFile) Uri.fromFile(File(note.filePath)) else sync?.videoUrl(note.uuid)?.let(Uri::parse)

    suspend fun transcript(note: VideoNote): String? = sync?.transcript(note.uuid)
}
