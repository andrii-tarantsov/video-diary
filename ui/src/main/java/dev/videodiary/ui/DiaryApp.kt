package dev.videodiary.ui

import dev.videodiary.design.Skin
import dev.videodiary.design.Scene
import dev.videodiary.design.SkinScreen
import dev.videodiary.design.Background
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedContent
import android.content.Context
import android.widget.Toast
import dev.videodiary.capture.CameraController
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.videodiary.design.ColorTheme
import dev.videodiary.domain.Tags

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
    library: LibraryViewModel,
    notesModel: NoteViewModel,
    account: AccountViewModel,
    camera: (Context) -> CameraController,
    skin: Skin,
    onSkinChange: (Skin) -> Unit,
    theme: ColorTheme,
    onThemeChange: (ColorTheme) -> Unit,
    background: Background,
    onBackgroundChange: (Background) -> Unit,
    onAddWidget: () -> Boolean,
    recordRequests: Int,
    location: LocationSettings,
    twoCameras: TwoCameraSetting,
    autoRecord: AutoRecordSetting,
    noise: NoiseSetting,
    processing: ProcessingSettings?,
    /** A technical event of the screens, without diary content. */
    onEvent: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val notes by notesModel.notes.collectAsStateWithLifecycle()
    val libraryState by library.state.collectAsStateWithLifecycle()
    val accountState by account.state.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.Library) }
    // The record screen was opened by the widget or the shortcut, which always record at once.
    var quickRecord by remember { mutableStateOf(false) }

    // The widget or the shortcut was tapped. On the record screen nothing changes.
    LaunchedEffect(recordRequests) {
        if (recordRequests > 0) {
            quickRecord = true
            screen = Screen.Record
        }
    }
    LaunchedEffect(screen) {
        // The kind of the screen only: no id of a note and no text.
        onEvent("screen", screen.javaClass.simpleName)
    }
    LaunchedEffect(account) {
        account.failures.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    var view by rememberSaveable { mutableStateOf(LibraryView.TAGS) }
    LaunchedEffect(view) { onEvent("library_view", view.name) }
    var showCalendar by remember { mutableStateOf(false) }
    // The scroll position survives opening a note.
    val calendarState = rememberLazyGridState()
    val byTagState = rememberLazyGridState()

    // System Back returns to the list. Screens that need their own logic intercept it themselves.
    BackHandler(enabled = screen != Screen.Library) {
        screen = Screen.Library
    }
    // From the other views it returns to the first one.
    BackHandler(enabled = screen == Screen.Library && view != LibraryView.TAGS) {
        view = LibraryView.TAGS
    }

    val developer = processing?.takeIf { it.developer }
    Column(Modifier.fillMaxSize()) {
    // The strip of the developer mode takes its own place below the screen, so that it covers nothing.
    Box(
        Modifier
            .weight(1f)
            .then(if (developer != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
    ) {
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
                state = libraryState,
                query = library.query,
                onQueryChange = library::onQueryChange,
                hasServer = accountState != null,
                asked = library.asked,
                onAsk = library::ask,
                notesById = notes.associateBy { it.uuid },
                thumbnail = library::thumbnail,
                onToggleTag = library::toggleTag,
                view = view,
                onViewChange = { view = it },
                onClearTags = library::clearTags,
                onOpenCalendar = { showCalendar = true },
                onClearDates = { library.setDays(null, null) },
                calendarState = calendarState,
                byTagState = byTagState,
                onTagOrder = library::setTagOrder,
                onToggleFolder = library::toggleFolder,
                onToggleMonth = library::toggleMonth,
                onAllMonths = library::setAllMonthsOpen,
                onRecord = {
                    quickRecord = false
                    screen = Screen.Record
                },
                onHelp = { screen = Screen.Help },
                onSettings = { screen = Screen.Settings },
                onOpen = { note -> screen = Screen.Note(note.id, justRecorded = false) },
            )
            if (showCalendar) {
                DateRangeDialog(
                    startDay = libraryState.dayRange?.first,
                    endDay = libraryState.dayRange?.second,
                    onApply = { start, end ->
                        library.setDays(start, end)
                        showCalendar = false
                    },
                    onDismiss = { showCalendar = false },
                )
            }
        }

        Screen.Settings -> SkinScreen(Scene.Hyperspace, shade = 0.65f) {
            SettingsScreen(
            selectedSkin = skin,
            onSelectSkin = onSkinChange,
            selectedTheme = theme,
            onSelectTheme = onThemeChange,
            selectedBackground = background,
            onSelectBackground = onBackgroundChange,
            account = accountState,
            actions = account,
            onAddWidget = onAddWidget,
            location = location,
            autoRecord = autoRecord,
            noise = noise,
            processing = processing,
            onBack = { screen = Screen.Library },
        )
        }

        Screen.Help -> SkinScreen(Scene.Planet, shade = 0.65f) { HelpScreen(onBack = { screen = Screen.Library }) }

        Screen.Record -> RecordScreen(
            camera = camera,
            location = location,
            twoCameras = twoCameras,
            startAtOnce = quickRecord || autoRecord.enabled,
            logNumber = notes.size + 1,
            onClose = { screen = Screen.Library },
            startLiveText = notesModel::startLiveText,
            onRecorded = { file, createdAt, place, later, live ->
                notesModel.saveRecording(
                    live = live,
                    file = file,
                    createdAt = createdAt,
                    location = place,
                    better = later,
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
                    account = accountState,
                    actions = account,
                    videoUri = notesModel::videoUri,
                    transcript = notesModel::transcript,
                    justRecorded = current.justRecorded,
                    suggestions = notes.flatMap { it.tags }
                        .distinct()
                        .filter { !Tags.isDefaultTag(it) && it !in note.tags },
                    onBack = { screen = Screen.Library },
                    onTagsChange = { tags -> notesModel.updateTags(note, tags) },
                    onMoodChange = { mood -> notesModel.updateMood(note, mood) },
                    onDelete = {
                        screen = Screen.Library
                        notesModel.deleteNote(note)
                    },
                )
            }
        }
    }
    }
    }
    if (developer != null) DeveloperStrip(developer)
    }
}
