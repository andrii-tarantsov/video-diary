package dev.videodiary

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.videodiary.capture.NoiseReducer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NoiseReductionTest {
    private fun rms(buffer: ByteBuffer): Double {
        val samples = buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
        var sum = 0.0
        val count = samples.remaining()
        while (samples.hasRemaining()) samples.get().toDouble().let { sum += it * it }
        return sqrt(sum / count)
    }

    /** Two seconds of steady noise become much quieter, and no whole frame is lost or added. */
    @Test
    fun steadyNoiseIsReduced() {
        val random = Random(1)
        val reducer = NoiseReducer(1)
        var last = 0.0
        var input = 0.0
        var frames = 0
        repeat(200) {
            // Chunks that do not match the frames of the library.
            val chunk = ByteBuffer.allocateDirect(1000 * 2).order(ByteOrder.nativeOrder())
            repeat(1000) { chunk.putShort(random.nextInt(-3000, 3000).toShort()) }
            chunk.flip()
            input = rms(chunk)
            val output = reducer.process(chunk)
            frames += output.remaining() / 2
            if (output.hasRemaining()) last = rms(output)
        }
        reducer.release()
        assertEquals(200 * 1000 / 480 * 480, frames)
        assertTrue("noise $input became $last", last < input / 4)
    }
}
