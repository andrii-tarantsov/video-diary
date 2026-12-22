package dev.videodiary.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import dev.videodiary.capture.CaptureState
import dev.videodiary.capture.backHeading
import dev.videodiary.capture.batteryPercent
import dev.videodiary.design.CockpitRecorder
import dev.videodiary.design.RecorderReadouts
import dev.videodiary.design.VOICE_BARS
import dev.videodiary.domain.GeoPoint
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.delay

private const val SAMPLE_MS = 70L

/** Collects what the cockpit's recording instrument shows. */
@Composable
internal fun Instruments(
    state: CaptureState,
    place: GeoPoint?,
    logNumber: Int,
    onBack: () -> Unit,
    onRecord: () -> Unit,
    onPause: () -> Unit,
    onSwitch: () -> Unit,
    onSecondCamera: () -> Unit,
) {
    val context = LocalContext.current
    val backDirection by produceState<Int?>(null) { backHeading(context).collect { value = it } }
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(1_000)
            value = LocalDateTime.now()
        }
    }
    val battery = remember(now.minute) { batteryPercent(context) }

    // A history of the voice for the wave.
    val levels = remember { mutableStateListOf<Float>() }
    val current by rememberUpdatedState(state)
    LaunchedEffect(Unit) {
        while (true) {
            delay(SAMPLE_MS)
            if (current.paused) continue
            // The square root makes ordinary speech visible; the amplitude itself is mostly small.
            levels.add(if (current.recording) sqrt(current.amplitude.coerceIn(0f, 1f)) else 0f)
            if (levels.size > VOICE_BARS) levels.removeAt(0)
        }
    }

    CockpitRecorder(
        readouts = RecorderReadouts(
            status = when {
                state.paused -> "PAUSED"
                state.recording -> "REC"
                else -> "STANDBY"
            },
            timer = formatDuration(if (state.recording) state.recordedMs else 0),
            log = "LOG %04d".format(logNumber),
            dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).format(now),
            coordinates = place?.let { coordinates(it) } ?: "NO POSITION",
            place = place?.placeName?.uppercase(Locale.getDefault()) ?: "",
            // The front camera looks the opposite way from the back of the phone.
            heading = backDirection?.let { if (state.frontCamera) (it + 180) % 360 else it },
            battery = battery?.let { "BAT $it%" } ?: "BAT --",
            camera = when {
                state.dual -> if (state.frontCamera) "FRONT + BACK" else "BACK + FRONT"
                state.frontCamera -> "FRONT CAM"
                else -> "BACK CAM"
            },
            secondCamera = when {
                !state.canDual -> "2ND CAM NOT SUPPORTED"
                state.dual -> "- 2ND CAM"
                else -> "+ 2ND CAM"
            },
            levels = levels.toList(),
        ),
        recording = state.recording,
        paused = state.paused,
        ready = state.ready,
        canSwitch = state.canSwitch,
        onBack = onBack,
        onRecord = onRecord,
        onPause = onPause,
        onSwitch = onSwitch,
        onSecondCamera = onSecondCamera.takeIf { state.canDual },
    )
}

private fun coordinates(point: GeoPoint): String {
    // An approximate position is shown with fewer digits.
    val format = if (point.exact) "%.4f %s  %.4f %s" else "%.2f %s  %.2f %s"
    return format.format(
        abs(point.lat), if (point.lat < 0) "S" else "N",
        abs(point.lon), if (point.lon < 0) "W" else "E",
    )
}
