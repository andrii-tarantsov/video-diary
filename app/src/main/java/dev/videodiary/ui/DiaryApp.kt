package dev.videodiary.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.videodiary.util.Tags
import java.io.File

/** App screens. Navigation is simple: one current screen held in state. */
sealed interface Screen {
    data object Library : Screen
    data object Record : Screen
    data object Help : Screen
    data class Note(val noteId: Long, val justRecorded: Boolean) : Screen
}

@Composable
fun DiaryApp(viewModel: DiaryViewModel, videosDir: File) {
    val context = LocalContext.current
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.Library) }

    // Held here so that the filter and scroll position survive opening a note.
    var filterTag by rememberSaveable { mutableStateOf<String?>(null) }
    val gridState = rememberLazyStaggeredGridState()

    // System Back returns to the list. Screens that need their own logic intercept it themselves.
    BackHandler(enabled = screen != Screen.Library) {
        screen = Screen.Library
    }

    when (val current = screen) {
        Screen.Library -> LibraryScreen(
            notes = notes,
            filterTag = filterTag?.takeIf { tag -> notes.any { tag in it.tags } },
            onFilterChange = { filterTag = it },
            gridState = gridState,
            onRecord = { screen = Screen.Record },
            onHelp = { screen = Screen.Help },
            onOpen = { note -> screen = Screen.Note(note.id, justRecorded = false) },
        )

        Screen.Help -> HelpScreen(onBack = { screen = Screen.Library })

        Screen.Record -> RecordScreen(
            videosDir = videosDir,
            onClose = { screen = Screen.Library },
            onRecorded = { file, createdAt ->
                viewModel.saveRecording(
                    file = file,
                    createdAt = createdAt,
                    onSaved = { id -> screen = Screen.Note(id, justRecorded = true) },
                    onFailed = {
                        Toast.makeText(context, "Could not save the video", Toast.LENGTH_LONG).show()
                        screen = Screen.Library
                    },
                )
            },
        )

        is Screen.Note -> {
            val note = notes.firstOrNull { it.id == current.noteId }
            if (note == null) {
                // A just saved note appears in the list a moment later.
                Box(Modifier.fillMaxSize().background(Color.Black))
            } else {
                NoteScreen(
                    note = note,
                    justRecorded = current.justRecorded,
                    suggestions = notes.flatMap { it.tags }
                        .distinct()
                        .filter { !Tags.isDefaultTag(it) && it !in note.tags },
                    onBack = { screen = Screen.Library },
                    onTagsChange = { tags -> viewModel.updateTags(note, tags) },
                    onDelete = {
                        screen = Screen.Library
                        viewModel.deleteNote(note)
                    },
                )
            }
        }
    }
}
