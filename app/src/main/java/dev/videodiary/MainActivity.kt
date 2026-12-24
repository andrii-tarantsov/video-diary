package dev.videodiary

import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.LaunchedEffect
import dev.videodiary.design.Skin
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.videodiary.ui.DiaryApp
import dev.videodiary.ui.ProcessingSettings
import dev.videodiary.domain.ProcessingMode
import dev.videodiary.domain.Recognizer
import dev.videodiary.domain.SearchModel
import dev.videodiary.ui.AccountViewModel
import dev.videodiary.ui.LibraryViewModel
import dev.videodiary.ui.LocationSettings
import dev.videodiary.ui.NoteViewModel
import dev.videodiary.ui.AutoRecordSetting
import dev.videodiary.ui.NoiseSetting
import dev.videodiary.ui.TwoCameraSetting
import dev.videodiary.capture.CameraController
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.createSavedStateHandle
import dev.videodiary.design.Background
import dev.videodiary.design.ColorTheme
import dev.videodiary.design.VideoDiaryTheme

class MainActivity : ComponentActivity() {

    /** Grows with every request of the widget or the shortcut to record. */
    private var recordRequests by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Not again when the system restores the activity or opens it from the list of recent apps.
        if (savedInstanceState == null) readRequest(intent)

        val container = (application as VideoDiaryApp).container

        setContent {
            val themeName by container.settings.theme.collectAsStateWithLifecycle()
            val backgroundName by container.settings.background.collectAsStateWithLifecycle()
            val exactLocation by container.settings.exactLocation.collectAsStateWithLifecycle()
            val twoCameras by container.settings.twoCameras.collectAsStateWithLifecycle()
            val autoRecord by container.settings.autoRecord.collectAsStateWithLifecycle()
            val noiseReduction by container.settings.noiseReduction.collectAsStateWithLifecycle()
            val theme = ColorTheme.of(themeName)
            val processing = container.sync?.let { sync ->
                val mode by container.settings.processingMode.collectAsStateWithLifecycle()
                val recognizer by container.settings.recognizer.collectAsStateWithLifecycle()
                val language by container.settings.speechLanguage.collectAsStateWithLifecycle()
                val searchModel by container.settings.searchModel.collectAsStateWithLifecycle()
                val signedIn by sync.chatGptSignedIn.collectAsStateWithLifecycle()
                val runs by sync.processingRuns.collectAsStateWithLifecycle()
                val developer by container.settings.developerMode.collectAsStateWithLifecycle()
                val now by sync.processingNow.collectAsStateWithLifecycle()
                ProcessingSettings(
                    mode = ProcessingMode.of(mode),
                    onMode = { container.settings.setProcessingMode(it.name) },
                    recognizer = Recognizer.of(recognizer),
                    onRecognizer = { container.settings.setRecognizer(it.name) },
                    language = language,
                    onLanguage = container.settings::setSpeechLanguage,
                    searchModel = SearchModel.of(searchModel),
                    onSearchModel = { container.settings.setSearchModel(it.id) },
                    prepareRecognizer = sync::prepareRecognizer,
                    chatGptSignedIn = signedIn,
                    signInChatGpt = { sync.signInChatGpt(this@MainActivity) },
                    signOutChatGpt = sync::signOutChatGpt,
                    runs = runs,
                    developer = developer,
                    onDeveloper = container.settings::setDeveloperMode,
                    now = now,
                )
            }
            val skinName by container.settings.skin.collectAsStateWithLifecycle()
            val skin = Skin.of(skinName)
            // The cockpit is dark, so its status bar icons are light whatever the mode of the phone.
            LaunchedEffect(skin) {
                if (skin == Skin.Cockpit) {
                    val bars = SystemBarStyle.dark(Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                } else {
                    enableEdgeToEdge()
                }
            }
            val background = Background.of(backgroundName)
            VideoDiaryTheme(theme, background, skin) {
                val library: LibraryViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { LibraryViewModel(container.notes, container.sync, createSavedStateHandle()) }
                    },
                )
                val notes: NoteViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { NoteViewModel(container.notes, container.sync, container.appScope) }
                    },
                )
                val account: AccountViewModel = viewModel(
                    factory = viewModelFactory { initializer { AccountViewModel(container.sync) } },
                )
                DiaryApp(
                    library = library,
                    onEvent = { name, detail -> container.sync?.logEvent(name, detail) },
                    notesModel = notes,
                    account = account,
                    camera = { context ->
                        CameraController(
                            context,
                            container.videosDir,
                            onEvent = { name, detail -> container.sync?.logEvent(name, detail) },
                            reduceNoise = { container.settings.noiseReduction.value },
                        )
                    },
                    twoCameras = TwoCameraSetting(
                        enabled = twoCameras,
                        onChange = container.settings::setTwoCameras,
                        position = { container.settings.windowPosition },
                        onMoved = { container.settings.windowPosition = it },
                    ),
                    autoRecord = AutoRecordSetting(autoRecord, container.settings::setAutoRecord),
                    noise = NoiseSetting(noiseReduction, container.settings::setNoiseReduction),
                    processing = processing,
                    skin = skin,
                    onSkinChange = { container.settings.setSkin(it.name) },
                    theme = theme,
                    onThemeChange = { container.settings.setTheme(it.name) },
                    background = background,
                    onBackgroundChange = { container.settings.setBackground(it.name) },
                    onAddWidget = { RecordWidget.pin(this@MainActivity) },
                    recordRequests = recordRequests,
                    location = LocationSettings(
                        exact = exactLocation,
                        onExactChange = container.settings::setExactLocation,
                        asked = { container.settings.locationAsked },
                        onAsked = { container.settings.locationAsked = true },
                    ),
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readRequest(intent)
    }

    private fun readRequest(intent: Intent) {
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (intent.action == ACTION_RECORD && !fromHistory) recordRequests++
    }

    override fun onStart() {
        super.onStart()
        // Fetches changes from other phones and finished transcripts.
        (application as VideoDiaryApp).container.sync?.request()
    }
}
