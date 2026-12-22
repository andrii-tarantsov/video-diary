package dev.videodiary.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import dev.videodiary.BuildConfig
import java.io.File
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ClientEvent(
    val at: String,
    val name: String,
    @SerialName("video_id") val videoId: String? = null,
    val detail: String = "",
)

@Serializable
data class ClientEventBatch(
    val device: String,
    @SerialName("app_build") val appBuild: Int,
    val events: List<ClientEvent>,
)

/**
 * Technical events of the synchronisation. They are kept in a file until the server has them, so that
 * events without a network are not lost. They never hold diary content.
 */
class Telemetry(private val file: File, private val api: ServerApi) {
    private val sending = Mutex()
    /** A copy that stays on the phone after sending, so that the user can share it. */
    private val history = File(file.path + ".history")

    fun log(name: String, videoId: String? = null, detail: String = "") {
        Log.i(TAG, "$name $detail")
        val event = ClientEvent(Instant.now().toString(), name, videoId, detail.take(MAX_DETAIL))
        val line = Json.encodeToString(ClientEvent.serializer(), event) + "\n"
        synchronized(file) {
            // The oldest events are dropped, also if the server cannot be reached for a long time.
            append(file, line)
            append(history, line)
        }
    }

    /** The latest events kept on this phone, oldest first, one per line. */
    fun history(): String = synchronized(file) { if (history.exists()) history.readText() else "" }

    /** Sends what is stored. A failure leaves the events for the next call. */
    suspend fun flush() = sending.withLock {
        try {
            while (true) {
                val lines = synchronized(file) { if (file.exists()) file.readLines().take(BATCH) else emptyList() }
                if (lines.isEmpty()) return@withLock
                api.sendEvents(
                    ClientEventBatch(
                        device = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
                        appBuild = BuildConfig.VERSION_CODE,
                        events = lines.mapNotNull {
                            runCatching { Json.decodeFromString(ClientEvent.serializer(), it) }.getOrNull()
                        },
                    ),
                )
                synchronized(file) { write(file, file.readLines().drop(lines.size)) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Events were not sent", e)
        }
    }

    private fun append(target: File, line: String) {
        target.appendText(line)
        if (target.length() > MAX_BYTES) write(target, target.readLines().takeLast(KEPT_LINES))
    }

    private fun write(target: File, lines: List<String>) = target.writeText(lines.joinToString("") { "$it\n" })

    companion object {
        private const val TAG = "Telemetry"
        private const val BATCH = 200
        private const val MAX_DETAIL = 500
        private const val MAX_BYTES = 100_000L
        private const val KEPT_LINES = 400

        /** The class and the message of an error. Addresses are removed: an upload address grants access. */
        fun describe(error: Throwable): String =
            "${error.javaClass.simpleName}: ${error.message}".replace(Regex("https?://\\S+"), "<address>")

        fun network(context: Context): String {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            return describe(manager.getNetworkCapabilities(manager.activeNetwork))
        }

        fun describe(capabilities: NetworkCapabilities?): String = when {
            capabilities == null -> "none"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            else -> "other"
        }
    }
}
