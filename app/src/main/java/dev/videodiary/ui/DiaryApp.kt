package dev.videodiary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.videodiary.util.Tags
import java.io.File

/** App screens. Navigation is simple: one current screen held in state. */
sealed interface Screen {
    data object Library : Screen
    data object Record : Screen
    data class Review(val filePath: String, val durationMs: Long, val createdAt: Long) : Screen
    data class Detail(val noteId: Long) : Screen
}

@Composable
fun DiaryApp(viewModel: DiaryViewModel, videosDir: File) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.Library) }

    // System Back returns to the list. Screens that need their own logic intercept it themselves.
    BackHandler(enabled = screen != Screen.Library) {
        screen = Screen.Library
    }

    when (val current = screen) {
        Screen.Library -> LibraryScreen(
            notes = notes,
            onRecord = { screen = Screen.Record },
            onOpen = { note -> screen = Screen.Detail(note.id) },
        )

        Screen.Record -> RecordScreen(
            videosDir = videosDir,
            onClose = { screen = Screen.Library },
            onRecorded = { file, durationMs ->
                screen = Screen.Review(
                    filePath = file.absolutePath,
                    durationMs = durationMs,
                    createdAt = System.currentTimeMillis(),
                )
            },
        )

        is Screen.Review -> ReviewScreen(
            filePath = current.filePath,
            durationMs = current.durationMs,
            defaultTag = Tags.defaultTag(current.createdAt),
            onSave = { tags ->
                viewModel.saveNote(current.filePath, current.createdAt, current.durationMs, tags)
                screen = Screen.Library
            },
            onDiscard = {
                File(current.filePath).delete()
                screen = Screen.Library
            },
        )

        is Screen.Detail -> {
            val note = notes.firstOrNull { it.id == current.noteId }
            if (note == null) {
                // The note was deleted, so return to the list.
                LaunchedEffect(current.noteId) { screen = Screen.Library }
            } else {
                NoteDetailScreen(
                    note = note,
                    onBack = { screen = Screen.Library },
                    onTagsChange = { tags -> viewModel.updateTags(note, tags) },
                    onDelete = {
                        viewModel.deleteNote(note)
                        screen = Screen.Library
                    },
                )
            }
        }
    }
}
