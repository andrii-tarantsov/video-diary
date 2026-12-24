package dev.videodiary.capture

import android.media.AudioFormat
import androidx.camera.video.AudioProcessor
import androidx.camera.video.ExperimentalAudioApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The C library RNNoise (src/main/cpp). It works on frames of 480 samples of one channel at 48 kHz. */
internal object RnNoise {
    init {
        System.loadLibrary("denoise")
    }

    external fun create(): Long
    external fun process(state: Long, frame: FloatArray)
    external fun destroy(state: Long)
}

private const val FRAME = 480
const val NOISE_REDUCTION_RATE = 48_000

/** Removes noise from interleaved 16-bit PCM at 48 kHz. Keeps what does not fill a frame for the next call. */
class NoiseReducer(private val channels: Int) {
    private val states = LongArray(channels) { RnNoise.create().also { check(it != 0L) } }
    private val frames = Array(channels) { FloatArray(FRAME) }
    private var filled = 0

    /** Returns the cleaned samples of the frames that [input] completes; consumes all of [input]. */
    fun process(input: ByteBuffer): ByteBuffer {
        val samples = input.order(ByteOrder.nativeOrder()).asShortBuffer()
        input.position(input.limit())
        val whole = (filled + samples.remaining() / channels) / FRAME
        val output = ByteBuffer.allocateDirect(whole * FRAME * channels * 2).order(ByteOrder.nativeOrder())
        while (samples.remaining() >= channels) {
            for (c in 0 until channels) frames[c][filled] = samples.get().toFloat()
            if (++filled < FRAME) continue
            for (c in 0 until channels) RnNoise.process(states[c], frames[c])
            for (i in 0 until FRAME) {
                for (c in 0 until channels) output.putShort(frames[c][i].coerceIn(-32768f, 32767f).toInt().toShort())
            }
            filled = 0
        }
        output.flip()
        return output
    }

    /** The sound is interrupted: what was kept does not belong to what follows. */
    fun flush() {
        filled = 0
    }

    fun release() = states.forEach(RnNoise::destroy)
}

/** The noise reduction as a step of the recorder, before the sound is encoded. */
@androidx.annotation.OptIn(ExperimentalAudioApi::class)
internal class NoiseReductionProcessor(
    private val enabled: () -> Boolean,
    private val onEvent: (String, String) -> Unit,
) : AudioProcessor {
    private var reducer: NoiseReducer? = null
    private var output: ByteBuffer = EMPTY

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        reducer?.release()
        reducer = null
        val suitable = inputAudioFormat.sampleRate == NOISE_REDUCTION_RATE &&
            inputAudioFormat.encoding == AudioFormat.ENCODING_PCM_16BIT
        if (enabled() && suitable) {
            reducer = runCatching { NoiseReducer(inputAudioFormat.channelCount) }
                .onFailure { onEvent("noise", "library failed: ${it.message}") }
                .getOrNull()
        }
        onEvent(
            "noise",
            "wanted=${enabled()} active=${reducer != null} rate=${inputAudioFormat.sampleRate} " +
                "channels=${inputAudioFormat.channelCount} encoding=${inputAudioFormat.encoding}",
        )
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val reducer = reducer
        output = if (reducer != null) {
            reducer.process(inputBuffer)
        } else {
            // Unchanged, but in a buffer of its own: the input must be consumed.
            ByteBuffer.allocateDirect(inputBuffer.remaining()).order(ByteOrder.nativeOrder())
                .put(inputBuffer).also { it.flip() }
        }
    }

    override fun getOutput(): ByteBuffer = output.also { output = EMPTY }

    override fun flush() {
        reducer?.flush()
        output = EMPTY
    }

    override fun reset() {
        reducer?.release()
        reducer = null
        output = EMPTY
    }

    private companion object {
        val EMPTY: ByteBuffer = ByteBuffer.allocateDirect(0)
    }
}
