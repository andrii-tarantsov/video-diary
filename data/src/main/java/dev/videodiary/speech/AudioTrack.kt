package dev.videodiary.speech

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The sound of a recording. */
internal object AudioTrack {

    private fun open(video: File): Pair<MediaExtractor, MediaFormat> {
        val extractor = MediaExtractor()
        extractor.setDataSource(video.absolutePath)
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                extractor.selectTrack(i)
                return extractor to format
            }
        }
        extractor.release()
        error("The recording has no sound")
    }

    /** Copies the sound into an M4A file without encoding it again. */
    fun copy(video: File, target: File) {
        val (extractor, format) = open(video)
        val muxer = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val track = muxer.addTrack(format)
            muxer.start()
            val buffer = ByteBuffer.allocate(1 shl 20)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                // The flags of the extractor for an audio sample mean: this is a key frame.
                info.set(0, size, extractor.sampleTime, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                muxer.writeSampleData(track, buffer, info)
                extractor.advance()
            }
            muxer.stop()
        } finally {
            muxer.release()
            extractor.release()
        }
    }

    /** Decodes the sound into the raw form that the system recognizer reads: 16-bit PCM, 16 kHz, mono. */
    fun decode(video: File, target: File) {
        val (extractor, format) = open(video)
        val codec = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            var converter = PcmConverter(
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE), format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
            )
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            target.outputStream().buffered().use { out ->
                while (true) {
                    if (!inputDone) {
                        val index = codec.dequeueInputBuffer(10_000)
                        if (index >= 0) {
                            val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(index)), 0)
                            if (size < 0) {
                                codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val index = codec.dequeueOutputBuffer(info, 10_000)
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val actual = codec.outputFormat
                        converter = PcmConverter(
                            actual.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                            actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
                        )
                    } else if (index >= 0) {
                        val output = checkNotNull(codec.getOutputBuffer(index))
                        output.position(info.offset)
                        output.limit(info.offset + info.size)
                        out.write(converter.convert(output))
                        codec.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
        } finally {
            codec.release()
            extractor.release()
        }
    }
}

/** 16-bit PCM of any rate and channel count to 16 kHz mono: channels are averaged, samples interpolated. */
internal class PcmConverter(private val rate: Int, private val channels: Int) {
    /** Position of the next output sample, in input samples from the start of the next block. */
    private var position = 0.0
    private var previous = 0

    fun convert(input: ByteBuffer): ByteArray {
        val samples = input.order(ByteOrder.nativeOrder()).asShortBuffer()
        val frames = samples.remaining() / channels
        if (frames == 0) return ByteArray(0)
        val mono = IntArray(frames) { frame ->
            var sum = 0
            for (c in 0 until channels) sum += samples.get(frame * channels + c)
            sum / channels
        }
        val step = rate / 16_000.0
        val out = ByteBuffer.allocate(((frames / step).toInt() + 2) * 2).order(ByteOrder.LITTLE_ENDIAN)
        // Index -1 is the last sample of the block before.
        while (position <= frames - 1) {
            val index = kotlin.math.floor(position).toInt()
            val fraction = position - index
            val left = if (index < 0) previous else mono[index]
            val right = mono[minOf(index + 1, frames - 1)]
            out.putShort((left + (right - left) * fraction).toInt().toShort())
            position += step
        }
        position -= frames
        previous = mono[frames - 1]
        return out.array().copyOf(out.position())
    }
}
