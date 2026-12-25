package dev.videodiary.speech

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import dev.videodiary.domain.LiveText
import dev.videodiary.domain.Recognizer
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Speech to text on the phone, from a finished recording. */
class PhoneSpeech(private val context: Context) {

    suspend fun transcribe(video: File, recognizer: Recognizer, language: String): String {
        val temporary = File.createTempFile("speech", if (recognizer == Recognizer.System) ".pcm" else ".m4a", context.cacheDir)
        try {
            return withTimeout(TIMEOUT) {
                if (recognizer == Recognizer.System) {
                    withContext(Dispatchers.Default) { AudioTrack.decode(video, temporary) }
                    ParcelFileDescriptor.open(temporary, ParcelFileDescriptor.MODE_READ_ONLY).use { system(it, language) }
                } else {
                    withContext(Dispatchers.IO) { AudioTrack.copy(video, temporary) }
                    mlKit(recognizer, language) { AudioSource.fromFile(temporary) }
                }
            }
        } finally {
            temporary.delete()
        }
    }

    /** Recognition of sound that is written while the recording runs. */
    fun live(recognizer: Recognizer, language: String): LiveText {
        val (read, write) = ParcelFileDescriptor.createPipe()
        val result = CoroutineScope(Dispatchers.Default).async {
            read.use {
                if (recognizer == Recognizer.System) {
                    system(read, language)
                } else {
                    mlKit(recognizer, language) { AudioSource.fromPfd(read, AudioSource.Mode.STREAMING) }
                }
            }
        }
        return object : LiveText {
            private val output = ParcelFileDescriptor.AutoCloseOutputStream(write)
            private val writer = Executors.newSingleThreadExecutor()
            private var converter: PcmConverter? = null

            override fun feed(pcm: ByteBuffer, sampleRate: Int, channels: Int) {
                // The buffer is reused by the camera after this call.
                val copy = ByteBuffer.allocateDirect(pcm.remaining()).order(pcm.order()).put(pcm.duplicate())
                copy.flip()
                if (writer.isShutdown) return
                writer.execute {
                    val convert = converter ?: PcmConverter(sampleRate, channels).also { converter = it }
                    // A recognizer that stopped reading breaks the pipe; its error is reported by finish.
                    runCatching { output.write(convert.convert(copy)) }
                }
            }

            override suspend fun finish(): String {
                close()
                return withTimeout(TIMEOUT) { result.await() }
            }

            override fun cancel() {
                result.cancel()
                close()
            }

            private fun close() {
                if (writer.isShutdown) return
                writer.execute { runCatching { output.close() } }
                writer.shutdown()
            }
        }
    }

    private fun client(recognizer: Recognizer, language: String) = SpeechRecognition.getClient(
        speechRecognizerOptions {
            locale = Locale.forLanguageTag(language)
            preferredMode = if (recognizer == Recognizer.MlKitAdvanced) {
                SpeechRecognizerOptions.Mode.MODE_ADVANCED
            } else {
                SpeechRecognizerOptions.Mode.MODE_BASIC
            }
        },
    )

    /** Text of [source] by ML Kit; also used while a recording runs. */
    suspend fun mlKit(recognizer: Recognizer, language: String, source: () -> AudioSource): String {
        val client = client(recognizer, language)
        val audio = source()
        try {
            // The documented statuses; recognition is tried whatever the status, to see the real error.
            val segments = mutableListOf<String>()
            var partial = ""
            client.startRecognition(speechRecognizerRequest { audioSource = audio }).collect { response ->
                when (response) {
                    is SpeechRecognizerResponse.PartialTextResponse -> partial = response.text
                    is SpeechRecognizerResponse.FinalTextResponse -> {
                        segments += response.text
                        partial = ""
                    }
                    is SpeechRecognizerResponse.ErrorResponse -> throw response.e
                    else -> Unit
                }
            }
            return (segments + partial).joinToString(" ").trim()
        } finally {
            audio.close()
            client.close()
        }
    }

    /** Downloads what the chosen recognizer needs and says whether it is ready. */
    suspend fun prepare(recognizer: Recognizer, language: String): String {
        if (recognizer == Recognizer.System) {
            return if (Build.VERSION.SDK_INT < 33) {
                "Needs Android 13 or later"
            } else if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                withContext(Dispatchers.Main) {
                    val system = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    system.triggerModelDownload(intent(language))
                    system.destroy()
                }
                "On-device recognition is available; a model download was requested"
            } else {
                "No on-device recognition on this phone"
            }
        }
        val client = client(recognizer, language)
        return try {
            when (client.checkStatus()) {
                FeatureStatus.AVAILABLE -> "Ready"
                FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> {
                    var result = "Downloaded"
                    client.download().collect { if (it is DownloadStatus.DownloadFailed) result = "Download failed: ${describe(it.e)}" }
                    result
                }
                else -> "Not available for this language or phone"
            }
        } catch (e: GenAiException) {
            "Error: ${describe(e)}"
        } finally {
            client.close()
        }
    }

    private fun intent(language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)

    /** [audio] is 16-bit PCM, 16 kHz, mono; a file or the reading end of a pipe. */
    private suspend fun system(audio: ParcelFileDescriptor, language: String): String {
        check(Build.VERSION.SDK_INT >= 33) { "The system recognizer reads files from Android 13 on" }
        return withContext(Dispatchers.Main) {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            try {
                suspendCancellableCoroutine { continuation ->
                    val segments = mutableListOf<String>()
                    fun text(results: Bundle) =
                        results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    recognizer.setRecognitionListener(object : RecognitionListener {
                        override fun onSegmentResults(results: Bundle) {
                            segments += text(results)
                        }

                        override fun onEndOfSegmentedSession() {
                            if (continuation.isActive) continuation.resume(segments.joinToString(" ").trim())
                        }

                        override fun onResults(results: Bundle) {
                            if (continuation.isActive) continuation.resume((segments + text(results)).joinToString(" ").trim())
                        }

                        override fun onError(error: Int) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(IllegalStateException("System recognizer error $error"))
                            }
                        }

                        override fun onReadyForSpeech(params: Bundle?) = Unit
                        override fun onBeginningOfSpeech() = Unit
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() = Unit
                        override fun onPartialResults(partialResults: Bundle?) = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                    recognizer.startListening(
                        intent(language)
                            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, audio)
                            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16_000)
                            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                            .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE),
                    )
                }
            } finally {
                recognizer.destroy()
            }
        }
    }

    private fun describe(e: GenAiException) = "code ${e.errorCode} ${e.message.orEmpty().take(120)}"

    private companion object {
        const val TIMEOUT = 5 * 60_000L
    }
}
