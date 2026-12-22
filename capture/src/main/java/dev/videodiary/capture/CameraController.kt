package dev.videodiary.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.CompositionSettings
import androidx.camera.core.ConcurrentCamera.SingleCameraConfig
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.Preview
import androidx.camera.video.ExperimentalPersistentRecording
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class CaptureState(
    /** The camera is open and a recording can be started. */
    val ready: Boolean = false,
    val recording: Boolean = false,
    /** There is no usable camera, or it could not be opened. */
    val failed: Boolean = false,
    val paused: Boolean = false,
    /** Length of the running recording without the pauses. */
    val recordedMs: Long = 0,
    /** The phone has both a front and a back camera. */
    val canSwitch: Boolean = false,
    val frontCamera: Boolean = true,
    /** The phone can run the front and the back camera at the same time. */
    val canDual: Boolean = false,
    /** Both cameras are on: the other one is in a small window, also in the video. */
    val dual: Boolean = false,
    /** Current loudness of the microphone while recording, from 0 to 1. */
    val amplitude: Float = 0f,
)

data class FinishedRecording(val file: File, val createdAt: Long, val storageFull: Boolean)

fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/**
 * The window of the second camera in normalized device coordinates (the whole picture is from -1 to 1, y upwards):
 * 30% of the width and height, right of and below the middle, clear of the panels of the recording screen.
 */
private val SMALL_WINDOW = CompositionSettings.Builder()
    .setScale(0.3f, 0.3f)
    .setOffset(0.45f, -0.2f)
    .build()

private const val TAG = "CameraController"

/** Records video notes with the camera. The screen only shows the preview and the state. */
class CameraController(private val context: Context, private val folder: File) {
    private val mutableState = MutableStateFlow(CaptureState())
    val state: StateFlow<CaptureState> = mutableState

    private var provider: ProcessCameraProvider? = null
    private var capture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var preview: Preview? = null
    private var selector = CameraSelector.DEFAULT_FRONT_CAMERA

    /** Opens the front camera (the back one if there is none) and shows its picture on [surface]. */
    suspend fun open(owner: LifecycleOwner, surface: Preview.SurfaceProvider) {
        mutableState.update { it.copy(failed = false) }
        try {
            val provider = awaitCameraProvider()
            // A diary is recorded while looking at the screen.
            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            val preview = Preview.Builder().build().also { it.surfaceProvider = surface }
            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)),
                )
                .build()
            val videoCapture = VideoCapture.withOutput(recorder)

            provider.unbindAll()
            provider.bindToLifecycle(owner, selector, preview, videoCapture)
            this.provider = provider
            this.preview = preview
            this.selector = selector
            capture = videoCapture
            val both = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) &&
                provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            mutableState.update {
                it.copy(
                    ready = true,
                    canSwitch = both,
                    frontCamera = selector == CameraSelector.DEFAULT_FRONT_CAMERA,
                    canDual = concurrentPair(provider) != null,
                    dual = false,
                )
            }
        } catch (e: Exception) {
            mutableState.update { it.copy(failed = true) }
        }
    }

    /** Changes between the front and the back camera. A running recording goes on into the same file. */
    fun switchCamera(owner: LifecycleOwner) {
        val other = if (selector == CameraSelector.DEFAULT_FRONT_CAMERA) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }
        show(owner, other, mutableState.value.dual)
    }

    /** Adds the other camera in a small window, or removes it. */
    fun toggleSecondCamera(owner: LifecycleOwner) {
        show(owner, selector, !mutableState.value.dual)
    }

    /** Binds the cameras anew; a persistent recording goes on. What was shown stays if the phone refuses. */
    private fun show(owner: LifecycleOwner, main: CameraSelector, dual: Boolean) {
        val before = selector to mutableState.value.dual
        val applied = if (bind(owner, main, dual)) {
            main to dual
        } else {
            before.also { bind(owner, it.first, it.second) }
        }
        selector = applied.first
        mutableState.update {
            it.copy(frontCamera = applied.first == CameraSelector.DEFAULT_FRONT_CAMERA, dual = applied.second)
        }
    }

    private fun bind(owner: LifecycleOwner, main: CameraSelector, dual: Boolean): Boolean {
        val provider = provider ?: return false
        val preview = preview ?: return false
        val capture = capture ?: return false
        return try {
            provider.unbindAll()
            if (dual) {
                val pair = concurrentPair(provider) ?: return false
                val front = main == CameraSelector.DEFAULT_FRONT_CAMERA
                val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(capture).build()
                // The same use cases for both cameras make CameraX draw both into one picture; the first is below.
                provider.bindToLifecycle(
                    listOf(
                        SingleCameraConfig(if (front) pair.first else pair.second, group, CompositionSettings.DEFAULT, owner),
                        SingleCameraConfig(if (front) pair.second else pair.first, group, SMALL_WINDOW, owner),
                    ),
                )
            } else {
                provider.bindToLifecycle(owner, main, preview, capture)
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Cameras could not be bound, second camera: $dual", e)
            false
        }
    }

    /** The selectors of a front and a back camera that the phone can run at once. */
    private fun concurrentPair(provider: ProcessCameraProvider): Pair<CameraSelector, CameraSelector>? =
        provider.availableConcurrentCameraInfos.firstNotNullOfOrNull { infos ->
            val front = infos.firstOrNull { it.lensFacing == CameraSelector.LENS_FACING_FRONT }
            val back = infos.firstOrNull { it.lensFacing == CameraSelector.LENS_FACING_BACK }
            if (front != null && back != null) front.cameraSelector to back.cameraSelector else null
        }

    /**
     * [rotation] is the Surface rotation of the display; the video is oriented the way the phone is held when
     * the recording starts. [onFinished] is called once, also after an error that leaves a playable file.
     */
    @androidx.annotation.OptIn(ExperimentalPersistentRecording::class)
    fun start(rotation: Int, onFinished: (FinishedRecording) -> Unit) {
        val capture = capture ?: return
        if (recording != null) return

        folder.mkdirs()
        val createdAt = System.currentTimeMillis()
        val file = File(folder, "note_$createdAt.mp4")
        capture.targetRotation = rotation

        // Persistent, so that switching the camera does not end it. It also no longer ends by itself when the
        // app is left: the screen has to call stop then.
        var pending = capture.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
            .asPersistentRecording()
        if (hasPermission(context, Manifest.permission.RECORD_AUDIO)) pending = pending.withAudioEnabled()

        recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            val recordedMs = event.recordingStats.recordedDurationNanos / 1_000_000
            val amplitude = event.recordingStats.audioStats.audioAmplitude.toFloat()
            mutableState.update { it.copy(recordedMs = recordedMs, amplitude = amplitude) }
            if (event is VideoRecordEvent.Pause) mutableState.update { it.copy(paused = true) }
            if (event is VideoRecordEvent.Resume) mutableState.update { it.copy(paused = false) }
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                mutableState.update { it.copy(recording = false, paused = false, amplitude = 0f) }
                // A call, the Home button or full storage end the recording with an error,
                // but the file is usually playable. It is checked before being saved.
                val full = event.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE
                onFinished(FinishedRecording(file, createdAt, full))
            }
        }
        mutableState.update { it.copy(recording = true, paused = false, recordedMs = 0) }
    }

    fun pause() {
        recording?.pause()
    }

    fun resume() {
        recording?.resume()
    }

    fun stop() {
        recording?.stop()
    }

    /** Stops a running recording and releases the camera. */
    fun close() {
        recording?.stop()
        provider?.unbindAll()
    }

    private suspend fun awaitCameraProvider(): ProcessCameraProvider = suspendCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            { continuation.resumeWith(runCatching { future.get() }) },
            ContextCompat.getMainExecutor(context),
        )
    }
}
