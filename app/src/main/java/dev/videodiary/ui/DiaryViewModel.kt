package dev.videodiary.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.videodiary.data.NewVideoNote
import dev.videodiary.data.NoteRepository
import dev.videodiary.data.VideoNote
import dev.videodiary.sync.SyncController
import dev.videodiary.util.Tags
import dev.videodiary.util.readVideoInfo
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
            val info = withContext(Dispatchers.IO) { readVideoInfo(file) }
            if (info == null) {
                file.delete()
                onFailed()
                return@launch
            }
            val id = repository.add(
                NewVideoNote(
                    filePath = file.absolutePath,
                    createdAt = createdAt,
                    durationMs = info.durationMs,
                    tags = listOf(Tags.defaultTag(createdAt)),
                    width = info.width,
                    height = info.height,
                ),
            )
            sync?.request()
            onSaved(id)
        }
    }

    fun updateTags(note: VideoNote, tags: List<String>) {
        appScope.launch {
            repository.updateTags(note.id, tags)
            sync?.request()
        }
    }

    fun updateMood(note: VideoNote, mood: String?) {
        appScope.launch {
            repository.updateMood(note.id, mood)
            sync?.request()
        }
    }

    fun deleteNote(note: VideoNote) {
        appScope.launch {
            repository.delete(note)
            sync?.request()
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
