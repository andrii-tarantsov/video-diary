package dev.videodiary.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.videodiary.domain.NoteRepository
import dev.videodiary.domain.VideoNote
import dev.videodiary.sync.SyncController
import dev.videodiary.domain.Tags
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DiaryViewModel(
    private val repository: NoteRepository,
    private val appScope: CoroutineScope,
    private val sync: SyncController?,
) : ViewModel() {

    val notes: StateFlow<List<VideoNote>> = repository.observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Saves a finished recording with the default date tag. */
    fun saveRecording(
        file: File,
        createdAt: Long,
        onSaved: (Long) -> Unit,
        onFailed: () -> Unit,
    ) {
        appScope.launch {
            val id = repository.addRecording(file, createdAt)
            if (id == null) {
                onFailed()
                return@launch
            }
            sync?.syncNow()
            onSaved(id)
        }
    }

    fun updateTags(note: VideoNote, tags: List<String>) {
        appScope.launch {
            repository.updateTags(note.id, tags)
            sync?.syncNow()
        }
    }

    fun updateMood(note: VideoNote, mood: String?) {
        appScope.launch {
            repository.updateMood(note.id, mood)
            sync?.syncNow()
        }
    }

    fun deleteNote(note: VideoNote) {
        appScope.launch {
            repository.delete(note)
            sync?.syncNow()
        }
    }

    class Factory(
        private val repository: NoteRepository,
        private val appScope: CoroutineScope,
        private val sync: SyncController?,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DiaryViewModel(repository, appScope, sync) as T
    }
}
