package dev.videodiary.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import androidx.camera.video.AudioProcessor
import androidx.camera.video.ExperimentalAudioApi
import androidx.camera.video.PassthroughAudioProcessor
import java.nio.ByteBuffer
import androidx.camera.core.CameraSelector
import androidx.camera.core.CompositionSettings
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.ConcurrentCamera.SingleCameraConfig
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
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
import java.util.Locale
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
    /** The phone can run its front and back cameras at the same time. */
    val dualSupported: Boolean = false,
    /** The back camera fills the picture and the front one is in a small window inside it. */
    val dual: Boolean = false,
    /** With both cameras shown: the front one fills the picture and the back one is in the small window. */
    val swapped: Boolean = false,
    /** Both cameras were asked for and could not be opened together; only one is in use. */
    val dualFailed: Boolean = false,
    /** Current loudness of the microphone while recording, from 0 to 1. */
    val amplitude: Float = 0f,
)

data class FinishedRecording(val file: File, val createdAt: Long, val storageFull: Boolean)

fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** The size of the small window with the front camera, as a part of the picture in each direction. */
const val WINDOW_SCALE = 0.3f

/** Records video notes with the camera. The screen only shows the preview and the state. */
class CameraController(
    private val context: Context,
    private val folder: File,
    /** Technical events (name, detail) for the developer. */
    private val onEvent: (String, String) -> Unit = { _, _ -> },
    /** Remove noise from the sound of a recording. */
    private val reduceNoise: () -> Boolean = { false },
) {
    private val mutableState = MutableStateFlow(CaptureState())
    val state: StateFlow<CaptureState> = mutableState

    /** Receives the sound of a recording: 16-bit PCM, rate, channels. Called on the audio thread; must not block. */
    @Volatile
    var onAudio: ((ByteBuffer, Int, Int) -> Unit)? = null

    private var provider: ProcessCameraProvider? = null
    private var capture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var preview: Preview? = null
    private var selector = CameraSelector.DEFAULT_FRONT_CAMERA
    /** Set while both cameras are bound; what is seen of each is decided by the composition settings. */
    private var concurrent: ConcurrentCamera? = null
    /** Centre of the small window, from -1 to 1, y upwards. */
    private var windowX = 0.6f
    private var windowY = -0.4f

    /**
     * Opens the camera and shows its picture on [surface]. On a phone that can run the front and the back camera
     * together, both are opened at once, so that the second one can be shown and hidden during a recording.
     * With [dual] it is shown from the start.
     */
    suspend fun open(owner: LifecycleOwner, surface: Preview.SurfaceProvider, dual: Boolean = false) {
        mutableState.update { it.copy(ready = false, failed = false, dualFailed = false) }
        try {
            val provider = awaitCameraProvider()
            val pair = concurrentPair(provider)
            onEvent("camera_open", "dual_supported=${pair != null} dual_wanted=$dual")
            provider.unbindAll()
            concurrent = null
            if (pair != null) {
                try {
                    bindBoth(provider, owner, surface, pair)
                } catch (e: Exception) {
                    onEvent("dual_camera_failed", "${e.javaClass.simpleName}: ${e.message}")
                    provider.unbindAll()
                }
            }
            if (concurrent == null) bindOne(provider, owner, surface)
            this.provider = provider
            val both = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) &&
                provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            val shown = dual && concurrent != null
            mutableState.update {
                it.copy(
                    ready = true,
                    canSwitch = both && !shown,
                    frontCamera = !shown && selector == CameraSelector.DEFAULT_FRONT_CAMERA,
                    dualSupported = pair != null,
                    dual = shown,
                    swapped = false,
                    dualFailed = pair != null && concurrent == null,
                )
            }
            compose()
        } catch (e: Exception) {
            mutableState.update { it.copy(failed = true) }
        }
    }

    /** Shows or hides the second camera, also while recording. */
    fun setDual(dual: Boolean) {
        if (concurrent == null) return
        onEvent("camera", "dual=$dual recording=${recording != null}")
        mutableState.update {
            it.copy(dual = dual, canSwitch = !dual, frontCamera = !dual && selector == CameraSelector.DEFAULT_FRONT_CAMERA)
        }
        compose()
    }

    /** Changes which camera fills the picture and which one is in the small window, also while recording. */
    fun swapPictures() {
        if (concurrent == null || !mutableState.value.dual) return
        mutableState.update { it.copy(swapped = !it.swapped) }
        onEvent("camera", "swap swapped=${mutableState.value.swapped} recording=${recording != null}")
        compose()
    }

    /** Moves the small window: the position of its centre from -1 to 1, y upwards. */
    fun moveWindow(x: Float, y: Float) {
        windowX = x.coerceIn(-1f, 1f)
        windowY = y.coerceIn(-1f, 1f)
        if (mutableState.value.dual) compose()
    }

    /** What is seen of the two bound cameras, in the order front, back. */
    private fun compose() {
        val cameras = concurrent ?: return
        val front = selector == CameraSelector.DEFAULT_FRONT_CAMERA
        cameras.setCompositionSettings(
            when {
                mutableState.value.dual && mutableState.value.swapped ->
                    listOf(full(visible = true, zOrder = 0), smallWindow())
                mutableState.value.dual -> listOf(smallWindow(), full(visible = true, zOrder = 0))
                else -> listOf(full(front, if (front) 1 else 0), full(!front, if (front) 0 else 1))
            },
        )
    }

    private fun full(visible: Boolean, zOrder: Int) =
        CompositionSettings.Builder().setAlpha(if (visible) 1f else 0f).setZOrder(zOrder).build()

    private fun smallWindow() = CompositionSettings.Builder()
        .setOffset(windowX, windowY)
        .setScale(WINDOW_SCALE, WINDOW_SCALE)
        .setZOrder(1)
        .build()

    /** Gives the sound to [onAudio] and leaves the recorded track unchanged. */
    @androidx.annotation.OptIn(ExperimentalAudioApi::class)
    private inner class AudioTap : PassthroughAudioProcessor() {
        private var rate = 0
        private var channels = 0
        private var pcm16 = false

        override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat) {
            rate = inputAudioFormat.sampleRate
            channels = inputAudioFormat.channelCount
            pcm16 = inputAudioFormat.encoding == AudioFormat.ENCODING_PCM_16BIT
        }

        override fun onAudioBuffer(audioBuffer: ByteBuffer) {
            if (pcm16) onAudio?.invoke(audioBuffer, rate, channels)
        }
    }

    @androidx.annotation.OptIn(ExperimentalAudioApi::class)
    private fun recorder() = VideoCapture.withOutput(
        Recorder.Builder()
            // The recognizer gets the sound as it is recorded, so the tap comes after the noise reduction.
            .setAudioProcessors(listOf(NoiseReductionProcessor(reduceNoise, onEvent), AudioTap()))
            .setTargetAudioSampleRate(NOISE_REDUCTION_RATE)
            .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)))
            .build(),
    )

    private fun bindOne(provider: ProcessCameraProvider, owner: LifecycleOwner, surface: Preview.SurfaceProvider) {
        // A diary is recorded while looking at the screen.
        val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        val preview = preview16x9(surface)
        val videoCapture = recorder()
        provider.bindToLifecycle(owner, selector, preview, videoCapture)
        this.preview = preview
        this.selector = selector
        capture = videoCapture
    }

    /** The preview has the proportions of the video, so that it shows what is recorded. */
    private fun preview16x9(surface: Preview.SurfaceProvider) = Preview.Builder()
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .build(),
        )
        .build()
        .also { it.surfaceProvider = surface }

    /** A front and a back camera that the phone can run at the same time, or null. */
    private fun concurrentPair(provider: ProcessCameraProvider): Pair<CameraSelector, CameraSelector>? =
        provider.availableConcurrentCameraInfos.firstNotNullOfOrNull { cameras ->
            val front = cameras.firstOrNull { it.lensFacing == CameraSelector.LENS_FACING_FRONT }
            val back = cameras.firstOrNull { it.lensFacing == CameraSelector.LENS_FACING_BACK }
            if (front != null && back != null) front.cameraSelector to back.cameraSelector else null
        }

    /**
     * Composition mode of concurrent cameras, as in the reference of CompositionSettings: both cameras share the
     * use cases, and CameraX puts their pictures into one stream.
     */
    private fun bindBoth(
        provider: ProcessCameraProvider,
        owner: LifecycleOwner,
        surface: Preview.SurfaceProvider,
        cameras: Pair<CameraSelector, CameraSelector>,
    ) {
        val preview = preview16x9(surface)
        val videoCapture = recorder()
        val useCases = UseCaseGroup.Builder().addUseCase(preview).addUseCase(videoCapture).build()
        fun config(camera: CameraSelector, settings: CompositionSettings) =
            SingleCameraConfig(camera, useCases, settings, owner)
        concurrent = provider.bindToLifecycle(
            listOf(
                config(cameras.first, full(visible = true, zOrder = 1)),
                config(cameras.second, full(visible = false, zOrder = 0)),
            ),
        )
        this.preview = preview
        selector = CameraSelector.DEFAULT_FRONT_CAMERA
        capture = videoCapture
    }

    /** Changes between the front and the back camera. A running recording goes on into the same file. */
    fun switchCamera(owner: LifecycleOwner) {
        onEvent("camera", "switch recording=${recording != null} concurrent=${concurrent != null}")
        // With both cameras bound only the picture changes.
        if (concurrent != null) {
            if (mutableState.value.dual) return
            selector = if (selector == CameraSelector.DEFAULT_FRONT_CAMERA) {
                CameraSelector.DEFAULT_BACK_CAMERA
            } else {
                CameraSelector.DEFAULT_FRONT_CAMERA
            }
            mutableState.update { it.copy(frontCamera = selector == CameraSelector.DEFAULT_FRONT_CAMERA) }
            compose()
            return
        }
        val provider = provider ?: return
        val preview = preview ?: return
        val capture = capture ?: return
        val other = if (selector == CameraSelector.DEFAULT_FRONT_CAMERA) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }
        provider.unbindAll()
        try {
            provider.bindToLifecycle(owner, other, preview, capture)
            selector = other
            mutableState.update { it.copy(frontCamera = other == CameraSelector.DEFAULT_FRONT_CAMERA) }
        } catch (e: Exception) {
            // The other camera cannot do this combination; the one in use stays.
            provider.bindToLifecycle(owner, selector, preview, capture)
        }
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

        var pending = capture.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
        // Persistent, so that switching the camera does not end it. It also no longer ends by itself when the
        // app is left: the screen has to call stop then. With both cameras bound, nothing is bound anew.
        if (concurrent == null) pending = pending.asPersistentRecording()
        if (hasPermission(context, Manifest.permission.RECORD_AUDIO)) pending = pending.withAudioEnabled()

        recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            val recordedMs = event.recordingStats.recordedDurationNanos / 1_000_000
            val amplitude = event.recordingStats.audioStats.audioAmplitude.toFloat()
            mutableState.update { it.copy(recordedMs = recordedMs, amplitude = amplitude) }
            if (event is VideoRecordEvent.Pause) mutableState.update { it.copy(paused = true) }
            if (event is VideoRecordEvent.Resume) mutableState.update { it.copy(paused = false) }
            if (event is VideoRecordEvent.Finalize) {
                onEvent(
                    "record",
                    "finalized error=${event.error} audio=${event.recordingStats.audioStats.audioState} " +
                        "ms=$recordedMs bytes=${file.length()} " +
                        "window=${"%.2f".format(Locale.US, windowX)},${"%.2f".format(Locale.US, windowY)}",
                )
                recording = null
                mutableState.update { it.copy(recording = false, paused = false, amplitude = 0f) }
                // A call, the Home button or full storage end the recording with an error,
                // but the file is usually playable. It is checked before being saved.
                val full = event.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE
                onFinished(FinishedRecording(file, createdAt, full))
            }
        }
        mutableState.update { it.copy(recording = true, paused = false, recordedMs = 0) }
        onEvent(
            "record",
            "start rotation=$rotation dual=${mutableState.value.dual} front=${mutableState.value.frontCamera} " +
                "audio=${hasPermission(context, Manifest.permission.RECORD_AUDIO)}",
        )
    }

    fun pause() {
        if (recording != null) onEvent("record", "pause")
        recording?.pause()
    }

    fun resume() {
        if (recording != null) onEvent("record", "resume")
        recording?.resume()
    }

    fun stop() {
        if (recording != null) onEvent("record", "stop")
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
