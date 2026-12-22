package dev.videodiary.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.videodiary.capture.CameraController
import dev.videodiary.capture.LocationReader
import dev.videodiary.domain.GeoPoint
import dev.videodiary.domain.geoPoint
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
import androidx.compose.runtime.mutableLongStateOf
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
import kotlinx.coroutines.delay

private val PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

@Composable
fun RecordScreen(
    camera: (Context) -> CameraController,
    location: LocationSettings,
    onClose: () -> Unit,
    onRecorded: (File, Long, GeoPoint?) -> Unit,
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
            onClose = onClose,
            onRecorded = onRecorded,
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
    onClose: () -> Unit,
    onRecorded: (File, Long, GeoPoint?) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val controller = remember { camera(context) }
    val state by controller.state.collectAsStateWithLifecycle()
    val isRecording = state.recording
    var elapsedMs by remember { mutableLongStateOf(0L) }

    ImmersiveMode()

    // Read while the user is recording, so that stopping does not wait for it.
    var place by remember { mutableStateOf<GeoPoint?>(null) }
    LaunchedEffect(mayStart) {
        if (mayStart) {
            LocationReader(context.applicationContext).read()
                .collect { place = geoPoint(it.lat, it.lon, exactLocation, it.placeName) }
        }
    }

    LaunchedEffect(Unit) { controller.open(lifecycleOwner, previewView.surfaceProvider) }

    // The screen must not turn off while the user is talking to the camera.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Leaving the screen: stop recording and release the camera.
    DisposableEffect(Unit) {
        onDispose { controller.close() }
    }

    // Recording timer.
    LaunchedEffect(isRecording) {
        if (isRecording) {
            val start = SystemClock.elapsedRealtime()
            while (true) {
                elapsedMs = SystemClock.elapsedRealtime() - start
                delay(250)
            }
        }
    }

    fun startRecording() {
        controller.start(previewView.display?.rotation ?: android.view.Surface.ROTATION_0) { finished ->
            if (finished.storageFull) {
                Toast.makeText(context, "Not enough storage", Toast.LENGTH_LONG).show()
            }
            onRecorded(finished.file, finished.createdAt, place)
        }
    }

    fun stopRecording() = controller.stop()

    // One tap: the recording starts as soon as the camera is ready.
    LaunchedEffect(state.ready, mayStart) {
        if (state.ready && mayStart && !isRecording) startRecording()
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

        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            // Top bar: back, camera switch and timer.
            Row(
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
                if (isRecording) {
                    Surface(
                        shape = RoundedCornerShape(50),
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
                            Box(Modifier.size(12.dp).alpha(blink).background(Color.Red, CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "REC",
                                color = Color.Red,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = formatDuration(elapsedMs),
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
                        .padding(start = 16.dp, end = 16.dp, bottom = 152.dp),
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

            // Record button: a ring with a red square/circle inside.
            Box(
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
