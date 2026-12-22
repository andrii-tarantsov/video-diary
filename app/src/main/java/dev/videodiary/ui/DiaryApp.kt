package dev.videodiary.ui

import dev.videodiary.design.Background
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedContent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.videodiary.design.ColorTheme
import dev.videodiary.sync.SyncController
import dev.videodiary.domain.Tags
import dev.videodiary.domain.filterNotes
import dev.videodiary.domain.tagCounts
import java.io.File
import kotlinx.coroutines.delay

/** Result of a search on the server. [ids] is null if the server did not answer. */
data class SearchMatches(val ids: Set<String>?)

/** App screens. Navigation is simple: one current screen held in state. */
sealed interface Screen {
    data object Library : Screen
    data object Record : Screen
    data object Help : Screen
    data object Settings : Screen
    data class Note(val noteId: Long, val justRecorded: Boolean) : Screen
}

@Composable
fun DiaryApp(
    viewModel: DiaryViewModel,
    videosDir: File,
    theme: ColorTheme,
    onThemeChange: (ColorTheme) -> Unit,
    background: Background,
    onBackgroundChange: (Background) -> Unit,
    sync: SyncController?,
    recordRequests: Int,
) {
    val context = LocalContext.current
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.Library) }

    // The widget or the shortcut was tapped. On the record screen nothing changes.
    LaunchedEffect(recordRequests) {
        if (recordRequests > 0) screen = Screen.Record
    }

    // Filters are held here so that they and the scroll position survive opening a note.
    var selectedTags by rememberSaveable(
        stateSaver = listSaver<List<String>, String>(save = { it }, restore = { it }),
    ) { mutableStateOf(emptyList()) }
    var startDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var endDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAllTags by remember { mutableStateOf(false) }
    var showCalendar by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()

    val counts = remember(notes) { tagCounts(notes) }
    // A tag that no note has any more (after a deletion) is dropped from the selection.
    val activeTags = remember(selectedTags, counts) {
        selectedTags.filter { tag -> counts.any { it.tag == tag } }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val matches by produceState<SearchMatches?>(null, query, sync) {
        value = null
        if (sync != null && query.isNotBlank()) {
            // Waits for a pause in typing.
            delay(400)
            value = SearchMatches(sync.search(query.trim()))
        }
    }
    val visible = remember(notes, activeTags, startDay, endDay, matches) {
        val ids = matches?.ids
        filterNotes(notes, activeTags, startDay, endDay).filter { ids == null || it.uuid in ids }
    }
    fun toggleTag(tag: String) {
        selectedTags = if (tag in activeTags) activeTags - tag else activeTags + tag
    }

    // System Back returns to the list. Screens that need their own logic intercept it themselves.
    BackHandler(enabled = screen != Screen.Library) {
        screen = Screen.Library
    }

    // Every screen grows into place while the previous one fades away.
    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            (fadeIn(tween(220)) + scaleIn(spring(Spring.DampingRatioLowBouncy), initialScale = 0.9f)) togetherWith
                fadeOut(tween(150))
        },
        // A saved recording and the same note opened later are one screen.
        contentKey = { if (it is Screen.Note) "note ${it.noteId}" else it.toString() },
        label = "screen",
    ) { current ->
    when (current) {
        Screen.Library -> {
            LibraryScreen(
                visible = visible,
                sync = sync,
                query = query,
                onQueryChange = { query = it },
                searchFailed = matches?.let { it.ids == null } ?: false,
                hasNotes = notes.isNotEmpty(),
                tagCounts = counts,
                selectedTags = activeTags,
                onToggleTag = ::toggleTag,
                onShowAllTags = { showAllTags = !showAllTags },
                showCloud = showAllTags,
                onClearTags = { selectedTags = emptyList() },
                onCloseCloud = { showAllTags = false },
                dayRange = startDay?.let { it to (endDay ?: it) },
                onOpenCalendar = { showCalendar = true },
                onClearDates = {
                    startDay = null
                    endDay = null
                },
                gridState = gridState,
                onRecord = { screen = Screen.Record },
                onHelp = { screen = Screen.Help },
                onSettings = { screen = Screen.Settings },
                onOpen = { note -> screen = Screen.Note(note.id, justRecorded = false) },
            )
            if (showCalendar) {
                DateRangeDialog(
                    startDay = startDay,
                    endDay = endDay,
                    onApply = { start, end ->
                        startDay = start
                        endDay = end
                        showCalendar = false
                    },
                    onDismiss = { showCalendar = false },
                )
            }
        }

        Screen.Settings -> SettingsScreen(
            selectedTheme = theme,
            onSelectTheme = onThemeChange,
            selectedBackground = background,
            onSelectBackground = onBackgroundChange,
            sync = sync,
            onBack = { screen = Screen.Library },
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
                    sync = sync,
                    justRecorded = current.justRecorded,
                    suggestions = notes.flatMap { it.tags }
                        .distinct()
                        .filter { !Tags.isDefaultTag(it) && it !in note.tags },
                    onBack = { screen = Screen.Library },
                    onTagsChange = { tags -> viewModel.updateTags(note, tags) },
                    onMoodChange = { mood -> viewModel.updateMood(note, mood) },
                    onDelete = {
                        screen = Screen.Library
                        viewModel.deleteNote(note)
                    },
                )
            }
        }
    }
    }
}
