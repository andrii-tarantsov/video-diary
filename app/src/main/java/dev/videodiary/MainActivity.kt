package dev.videodiary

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
import dev.videodiary.ui.DiaryViewModel
import dev.videodiary.ui.theme.VideoDiaryTheme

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
            val theme by container.settings.theme.collectAsStateWithLifecycle()
            val background by container.settings.background.collectAsStateWithLifecycle()
            VideoDiaryTheme(theme, background) {
                val viewModel: DiaryViewModel = viewModel(
                    factory = DiaryViewModel.Factory(container.notes, container.appScope, container.sync),
                )
                DiaryApp(
                    viewModel = viewModel,
                    videosDir = container.videosDir,
                    theme = theme,
                    onThemeChange = container.settings::setTheme,
                    background = background,
                    onBackgroundChange = container.settings::setBackground,
                    sync = container.sync,
                    recordRequests = recordRequests,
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
