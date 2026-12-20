package dev.videodiary.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.videodiary.data.NoteRepository
import dev.videodiary.data.VideoNote
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DiaryViewModel(private val repository: NoteRepository) : ViewModel() {

    val notes: StateFlow<List<VideoNote>> = repository.observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveNote(filePath: String, createdAt: Long, durationMs: Long, tags: List<String>) {
        viewModelScope.launch {
            repository.add(filePath, createdAt, durationMs, tags)
        }
    }

    fun updateTags(note: VideoNote, tags: List<String>) {
        viewModelScope.launch { repository.updateTags(note, tags) }
    }

    fun deleteNote(note: VideoNote) {
        viewModelScope.launch { repository.delete(note) }
    }

    class Factory(private val repository: NoteRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DiaryViewModel(repository) as T
    }
}
