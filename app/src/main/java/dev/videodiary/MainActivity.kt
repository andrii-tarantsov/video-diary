package dev.videodiary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.videodiary.ui.DiaryApp
import dev.videodiary.ui.DiaryViewModel
import dev.videodiary.ui.theme.VideoDiaryTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as VideoDiaryApp).container

        setContent {
            val theme by container.settings.theme.collectAsStateWithLifecycle()
            VideoDiaryTheme(theme) {
                val viewModel: DiaryViewModel = viewModel(
                    factory = DiaryViewModel.Factory(container.notes, container.appScope),
                )
                DiaryApp(
                    viewModel = viewModel,
                    videosDir = container.videosDir,
                    theme = theme,
                    onThemeChange = container.settings::setTheme,
                )
            }
        }
    }
}
