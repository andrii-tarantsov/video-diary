package dev.videodiary.ui

import dev.videodiary.design.LocalSkin
import dev.videodiary.design.Skin
import dev.videodiary.design.skinShape
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.videodiary.capture.CameraController
import dev.videodiary.domain.GeoPoint
import dev.videodiary.domain.LiveText
import kotlinx.coroutines.flow.Flow
import dev.videodiary.capture.hasPermission
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.io.File
import kotlin.math.roundToInt
import dev.videodiary.capture.WINDOW_SCALE
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.detectTapGestures

private val PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

/** Whether noise is removed from the sound of a recording. */
class NoiseSetting(
    val enabled: Boolean,
    val onChange: (Boolean) -> Unit,
)

/** Whether the record screen starts recording by itself when it is opened from the app. */
class AutoRecordSetting(
    val enabled: Boolean,
    val onChange: (Boolean) -> Unit,
)

/** The remembered choice to record with both cameras, and where the small window was put. */
class TwoCameraSetting(
    val enabled: Boolean,
    val onChange: (Boolean) -> Unit,
    val position: () -> Pair<Float, Float>?,
    val onMoved: (Pair<Float, Float>) -> Unit,
)

@Composable
fun RecordScreen(
    camera: (Context) -> CameraController,
    location: LocationSettings,
    twoCameras: TwoCameraSetting,
    /** Start recording without a tap on the record button. */
    startAtOnce: Boolean,
    /** The number of the video being recorded. */
    logNumber: Int,
    onClose: () -> Unit,
    onRecorded: (File, Long, GeoPoint?, Flow<GeoPoint>, LiveText?) -> Unit,
    startLiveText: () -> LiveText?,
) {
    val context = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.CAMERA))
    }
    var audioGranted by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.RECORD_AUDIO))
    }

    // The recording does not start behind a permission dialog.
    var asking by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        cameraGranted = hasPermission(context, Manifest.permission.CAMERA)
        audioGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO)
        asking = false
    }

    LaunchedEffect(Unit) {
        val askLocation = !locationGranted(context) && !location.asked()
        if (!cameraGranted || !audioGranted || askLocation) {
            if (askLocation) location.onAsked()
            asking = true
            permissionLauncher.launch(
                if (askLocation) PERMISSIONS + locationPermissions(location.exact) else PERMISSIONS,
            )
        }
    }

    // Permissions may have been changed in the system settings.
    LifecycleResumeEffect(Unit) {
        cameraGranted = hasPermission(context, Manifest.permission.CAMERA)
        audioGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO)
        onPauseOrDispose { }
    }

    if (cameraGranted) {
        CameraView(
            camera = camera,
            audioGranted = audioGranted,
            mayStart = !asking,
            exactLocation = location.exact,
            logNumber = logNumber,
            twoCameras = twoCameras,
            startAtOnce = startAtOnce,
            onClose = onClose,
            onRecorded = onRecorded,
            startLiveText = startLiveText,
        )
    } else {
        PermissionRequest(
            onRetry = { permissionLauncher.launch(PERMISSIONS) },
            onOpenSettings = { openAppSettings(context) },
            onClose = onClose,
        )
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ),
    )
}

@Composable
private fun PermissionRequest(
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Camera access is required to record video",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Allow") }
        TextButton(onClick = onOpenSettings) { Text("Open settings") }
        TextButton(onClick = onClose) { Text("Back") }
    }
}

@Composable
private fun CameraView(
    camera: (Context) -> CameraController,
    audioGranted: Boolean,
    mayStart: Boolean,
    exactLocation: Boolean,
    logNumber: Int,
    twoCameras: TwoCameraSetting,
    startAtOnce: Boolean,
    onClose: () -> Unit,
    onRecorded: (File, Long, GeoPoint?, Flow<GeoPoint>, LiveText?) -> Unit,
    startLiveText: () -> LiveText?,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // The whole recorded frame is shown, with black bars where the screen has other proportions (D-060).
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
    }
    val controller = remember { camera(context) }
    val state by controller.state.collectAsStateWithLifecycle()
    val isRecording = state.recording

    ImmersiveMode()

    // Read while the user is recording, so that stopping does not wait for it.
    var place by remember { mutableStateOf<GeoPoint?>(null) }
    LaunchedEffect(mayStart) {
        if (mayStart) locationPoints(context, exactLocation).collect { place = it }
    }

    LaunchedEffect(Unit) { controller.open(lifecycleOwner, previewView.surfaceProvider, twoCameras.enabled) }
    LaunchedEffect(state.dualFailed) {
        if (state.dualFailed) Toast.makeText(context, "Could not open both cameras", Toast.LENGTH_LONG).show()
    }

    // The screen must not turn off while the user is talking to the camera.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Leaving the screen: stop recording and release the camera.
    DisposableEffect(Unit) {
        onDispose { controller.close() }
    }

    // Leaving the app ends the recording; the file is saved.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { controller.stop() }

    fun startRecording() {
        val live = startLiveText()
        controller.onAudio = live?.let { it::feed }
        controller.start(previewView.display?.rotation ?: android.view.Surface.ROTATION_0) { finished ->
            controller.onAudio = null
            if (finished.storageFull) {
                Toast.makeText(context, "Not enough storage", Toast.LENGTH_LONG).show()
            }
            onRecorded(finished.file, finished.createdAt, place, locationPoints(context, exactLocation), live)
        }
    }

    fun stopRecording() = controller.stop()

    fun toggleTwoCameras() {
        if (!state.dualSupported) {
            Toast.makeText(context, "This phone cannot record with two cameras at once", Toast.LENGTH_LONG).show()
            return
        }
        val enabled = !state.dual
        twoCameras.onChange(enabled)
        controller.setDual(enabled)
    }

    // One tap: the recording starts as soon as the camera is ready. Without it the picture is shown and waits,
    // so that the cameras and the small window can be set up first.
    LaunchedEffect(state.ready, mayStart, startAtOnce) {
        if (startAtOnce && state.ready && mayStart && !isRecording) startRecording()
    }

    // System Back: while recording, stop the recording first.
    BackHandler {
        if (isRecording) stopRecording() else onClose()
    }

    val innerSize by animateDpAsState(
        targetValue = if (isRecording) 36.dp else 68.dp,
        label = "recordButtonSize",
    )
    val innerRadius by animateDpAsState(
        targetValue = if (isRecording) 10.dp else 34.dp,
        label = "recordButtonRadius",
    )

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        // Under the buttons, so that they stay usable where the window covers them.
        if (state.dual) SmallWindowHandle(twoCameras, controller::moveWindow, controller::swapPictures)
        val cockpit = LocalSkin.current == Skin.Cockpit
        if (cockpit) {
            Instruments(
                state = state,
                place = place,
                logNumber = logNumber,
                onBack = { if (isRecording) stopRecording() else onClose() },
                onRecord = { if (isRecording) stopRecording() else startRecording() },
                onPause = { if (state.paused) controller.resume() else controller.pause() },
                onSwitch = { controller.switchCamera(lifecycleOwner) },
                twoCameras = state.dual,
                onTwoCameras = { toggleTwoCameras() },
            )
        }

        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            // The top bar and the buttons of the Classic skin; the cockpit draws its own.
            if (!cockpit) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { if (isRecording) stopRecording() else onClose() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                    )
                }
                Spacer(Modifier.weight(1f))
                TwoCameraButton(state.dual, state.dualSupported) { toggleTwoCameras() }
                Spacer(Modifier.width(8.dp))
                if (isRecording) {
                    Surface(
                        shape = skinShape(RoundedCornerShape(50)),
                        color = Color.Black.copy(alpha = 0.5f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val blink by rememberInfiniteTransition(label = "rec").animateFloat(
                                initialValue = 1f,
                                targetValue = 0.15f,
                                animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
                                label = "recBlink",
                            )
                            Box(Modifier.size(12.dp).alpha(if (state.paused) 1f else blink).background(Color.Red, CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.paused) "PAUSED" else "REC",
                                color = Color.Red,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = formatDuration(state.recordedMs),
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            if (state.failed) {
                Text(
                    text = "The camera could not be opened",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }

            if (!audioGranted) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = if (cockpit) 210.dp else 152.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.7f),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Microphone is off. Video will have no sound.",
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        TextButton(onClick = { openAppSettings(context) }) {
                            Text("Open settings")
                        }
                    }
                }
            }

            if (isRecording && !cockpit) {
                RoundControl(
                    icon = if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    description = if (state.paused) "Resume recording" else "Pause recording",
                    onClick = { if (state.paused) controller.resume() else controller.pause() },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp, end = 208.dp),
                )
            }
            if (state.canSwitch && !cockpit) {
                RoundControl(
                    icon = Icons.Filled.Cameraswitch,
                    description = "Switch camera",
                    onClick = { controller.switchCamera(lifecycleOwner) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp, start = 208.dp),
                )
            }

            // Record button: a ring with a red square/circle inside.
            if (!cockpit) Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp)
                    .size(88.dp)
                    .border(4.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(innerSize)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(if (state.ready) Color.Red else Color.Gray)
                        .semantics {
                            contentDescription =
                                if (isRecording) "Stop recording" else "Start recording"
                        }
                        .clickable(enabled = state.ready) {
                            if (isRecording) stopRecording() else startRecording()
                        },
                )
            }
        }
    }
}

/**
 * Lets the finger move the small window, and swap the two pictures with a double tap. The window itself is part of the camera picture, which is shown whole in
 * the middle of the screen; this is an invisible area exactly over it.
 */
@Composable
private fun SmallWindowHandle(setting: TwoCameraSetting, onMove: (Float, Float) -> Unit, onTap: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        // The camera picture is 16:9, upright when the phone is upright.
        val aspect = if (height >= width) 9f / 16f else 16f / 9f
        val frameWidth = minOf(width, height * aspect)
        val frameHeight = frameWidth / aspect
        val frameLeft = (width - frameWidth) / 2
        val frameTop = (height - frameHeight) / 2
        val window = Size(frameWidth * WINDOW_SCALE, frameHeight * WINDOW_SCALE)
        // The same distance from the edges of the picture, and the steps in which the window moves between them.
        val margin = frameWidth * WINDOW_MARGIN
        val step = frameWidth * WINDOW_STEP

        fun snap(value: Float, from: Float, to: Float): Float {
            val steps = ((to - from) / step).roundToInt().coerceAtLeast(1)
            val size = (to - from) / steps
            return from + ((value.coerceIn(from, to) - from) / size).roundToInt() * size
        }

        /** The place of the grid nearest to [centre]. */
        fun onGrid(centre: Offset) = Offset(
            snap(centre.x, frameLeft + margin + window.width / 2, frameLeft + frameWidth - margin - window.width / 2),
            snap(centre.y, frameTop + margin + window.height / 2, frameTop + frameHeight - margin - window.height / 2),
        )

        var centre by remember(width, height) {
            val saved = setting.position()
            mutableStateOf(
                onGrid(
                    if (saved != null) {
                        Offset(saved.first * width, saved.second * height)
                    } else {
                        // The lower right corner.
                        Offset(frameLeft + frameWidth, frameTop + frameHeight)
                    },
                ),
            )
        }
        LaunchedEffect(centre) {
            onMove(
                (centre.x - frameLeft) / frameWidth * 2 - 1,
                1 - (centre.y - frameTop) / frameHeight * 2,
            )
        }
        val swap by rememberUpdatedState(onTap)
        val (windowWidth, windowHeight) = with(LocalDensity.current) { window.width.toDp() to window.height.toDp() }
        Box(
            Modifier
                .offset { IntOffset((centre.x - window.width / 2).roundToInt(), (centre.y - window.height / 2).roundToInt()) }
                .size(windowWidth, windowHeight)
                .semantics { contentDescription = "Small picture" }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { swap() }) }
                .pointerInput(width, height) {
                    // Where the finger has brought the window, before it is put on the grid.
                    var finger = centre
                    detectDragGestures(
                        onDragStart = { finger = centre },
                        onDragEnd = { setting.onMoved(centre.x / width to centre.y / height) },
                    ) { change, drag ->
                        change.consume()
                        finger += drag
                        centre = onGrid(finger)
                    }
                },
        )
    }
}

private const val WINDOW_MARGIN = 0.04f
private const val WINDOW_STEP = 0.1f

/** The switch of the two-camera mode in the upper bar. */
@Composable
private fun TwoCameraButton(enabled: Boolean, supported: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .alpha(if (supported) 1f else 0.4f)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Two cameras" },
        shape = RoundedCornerShape(50),
        color = if (enabled && supported) Color.White else Color.Black.copy(alpha = 0.5f),
    ) {
        Text(
            text = if (enabled && supported) "2 CAM ON" else "2 CAM OFF",
            color = if (enabled && supported) Color.Black else Color.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/** A button of the recording screen, beside the record button. */
@Composable
private fun RoundControl(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(56.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape),
    ) {
        Icon(icon, contentDescription = description, tint = Color.White)
    }
}
