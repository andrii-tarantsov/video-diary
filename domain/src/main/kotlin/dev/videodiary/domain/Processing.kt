package dev.videodiary.domain

/** Where the text, the tags and the mood of a recording are made. */
enum class ProcessingMode(val label: String, val description: String) {
    Server("A. Server (as before)", "The whole video is uploaded, then the server does everything."),
    AudioFirst("B. Audio first", "Only the sound is sent at once; tags come back in the same answer."),
    PhoneAfter("C. Phone, after Stop", "Speech to text on the phone after the recording; only text is sent."),
    PhoneLive("D. Phone, while recording", "Speech to text runs during the recording. Experimental."),
    PhoneChatGpt("E. Phone and ChatGPT", "Speech to text on the phone; the phone asks OpenAI for tags with your ChatGPT plan.");

    val onPhone: Boolean get() = this == PhoneAfter || this == PhoneLive || this == PhoneChatGpt

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: Server

    }
}

/** Speech recognizers of the phone. */
enum class Recognizer(val label: String) {
    MlKitBasic("ML Kit, basic"),
    MlKitAdvanced("ML Kit, advanced"),
    System("Android system recognizer");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: MlKitBasic
    }
}

/** Languages offered for the recognizer on the phone, as BCP 47 tags. */
val SPEECH_LANGUAGES = listOf("ru-RU", "uk-UA", "en-US", "tr-TR")

/** Embedding models of the server that search can use. */
enum class SearchModel(val id: String, val label: String) {
    OpenAi("openai", "OpenAI"),
    Google("google", "Google");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: OpenAi
    }
}

/** An answer to a question about the diary. */
data class DiaryAnswer(
    val text: String,
    /** Ids of the notes on which the answer rests. */
    val sources: List<String>,
)

/** Speech recognition that runs while a recording is made. */
interface LiveText {
    /** 16-bit PCM of the recording. Called on the audio thread; returns without waiting. */
    fun feed(pcm: java.nio.ByteBuffer, sampleRate: Int, channels: Int)

    /** The end of the sound; returns the text. */
    suspend fun finish(): String

    /** The recording is not kept. */
    fun cancel()
}
