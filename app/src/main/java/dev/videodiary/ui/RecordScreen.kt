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
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.videodiary.util.formatDuration
import dev.videodiary.util.hasPermission
import java.io.File
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.delay

/** Recording state shared with CameraX callbacks and onDispose. */
private class RecordingSession {
    var recording: Recording? = null
}

private val PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

@Composable
fun RecordScreen(
    videosDir: File,
    onClose: () -> Unit,
    onRecorded: (File, Long) -> Unit,
) {
    val context = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.CAMERA))
    }
    var audioGranted by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.RECORD_AUDIO))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        cameraGranted = hasPermission(context, Manifest.permission.CAMERA)
        audioGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(Unit) {
        if (!cameraGranted || !audioGranted) permissionLauncher.launch(PERMISSIONS)
    }

    // Permissions may have been changed in the system settings.
    LifecycleResumeEffect(Unit) {
        cameraGranted = hasPermission(context, Manifest.permission.CAMERA)
        audioGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO)
        onPauseOrDispose { }
    }

    if (cameraGranted) {
        CameraRecorder(
            videosDir = videosDir,
            audioGranted = audioGranted,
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
private fun CameraRecorder(
    videosDir: File,
    audioGranted: Boolean,
    onClose: () -> Unit,
    onRecorded: (File, Long) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val session = remember { RecordingSession() }

    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var cameraError by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    ImmersiveMode()

    // Bind the camera: preview + video recording.
    LaunchedEffect(Unit) {
        cameraError = false
        try {
            val provider = context.awaitCameraProvider()
            val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            // Front camera (a diary is recorded while looking at the screen); back if there is none.
            val selector = if (hasFront) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(
                        Quality.HD,
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.HD),
                    ),
                )
                .build()
            val capture = VideoCapture.withOutput(recorder)

            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
            cameraProvider = provider
            videoCapture = capture
        } catch (e: Exception) {
            // No usable camera, or it could not be opened.
            cameraError = true
        }
    }

    // The screen must not turn off while the user is talking to the camera.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Leaving the screen: stop recording and release the camera.
    DisposableEffect(Unit) {
        onDispose {
            session.recording?.stop()
            cameraProvider?.unbindAll()
        }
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
        val capture = videoCapture ?: return
        if (session.recording != null) return

        videosDir.mkdirs()
        val createdAt = System.currentTimeMillis()
        val file = File(videosDir, "note_$createdAt.mp4")
        val options = FileOutputOptions.Builder(file).build()

        // The video is oriented the way the phone is held when recording starts.
        capture.targetRotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0

        var pending = capture.output.prepareRecording(context, options)
        if (hasPermission(context, Manifest.permission.RECORD_AUDIO)) {
            pending = pending.withAudioEnabled()
        }

        session.recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                session.recording = null
                isRecording = false
                // A call, the Home button or full storage end the recording with an error,
                // but the file is usually playable. It is checked before being saved.
                if (event.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE) {
                    Toast.makeText(context, "Not enough storage", Toast.LENGTH_LONG).show()
                }
                onRecorded(file, createdAt)
            }
        }
        isRecording = true
    }

    fun stopRecording() {
        session.recording?.stop()
    }

    // One tap: the recording starts as soon as the camera is ready.
    LaunchedEffect(videoCapture) {
        if (videoCapture != null && !isRecording) startRecording()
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

            if (cameraError) {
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
                        .background(if (videoCapture != null) Color.Red else Color.Gray)
                        .semantics {
                            contentDescription =
                                if (isRecording) "Stop recording" else "Start recording"
                        }
                        .clickable(enabled = videoCapture != null) {
                            if (isRecording) stopRecording() else startRecording()
                        },
                )
            }
        }
    }
}

private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider =
    suspendCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            { continuation.resumeWith(runCatching { future.get() }) },
            ContextCompat.getMainExecutor(this),
        )
    }
