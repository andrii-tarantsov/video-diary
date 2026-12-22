package dev.videodiary.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Screens that currently ask for hidden bars; only touched on the main thread. */
private var immersiveScreens = 0

/** Hides the system bars while the calling screen is shown. A swipe brings them back briefly. */
@Composable
fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        immersiveScreens++
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            if (--immersiveScreens == 0) controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
