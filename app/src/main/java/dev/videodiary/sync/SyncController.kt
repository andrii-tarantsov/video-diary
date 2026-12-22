package dev.videodiary.sync

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.videodiary.BuildConfig
import dev.videodiary.VideoDiaryApp
import dev.videodiary.data.SettingsStore
import dev.videodiary.data.SyncDao
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class SyncStatus(
    val running: Boolean = false,
    val lastSuccess: Long? = null,
    /** Text for the user, null if the last run succeeded. */
    val error: String? = null,
    val uploadsWaiting: Boolean = false,
    /** Id and percentage of the video that is being uploaded. */
    val upload: Pair<String, Int>? = null,
    /** Null until the server has answered. */
    val aiProcessing: Boolean? = null,
)

/** Entry point of the synchronisation for the UI and for background work. */
class SyncController private constructor(
    private val context: Context,
    private val dao: SyncDao,
    private val settings: SettingsStore,
    private val auth: Auth,
) {
    private val state = MutableStateFlow(SyncStatus())
    private val api = ServerApi(BuildConfig.SERVER_URL, auth::token)
    private val engine = SyncEngine(dao, api, ResumableUploader(), settings) { uuid, percent ->
        if (state.value.upload != uuid to percent) state.value = state.value.copy(upload = uuid to percent)
    }
    private val http = OkHttpClient()
    private val mutex = Mutex()

    val status: StateFlow<SyncStatus> = state
    val user: StateFlow<String?> = auth.user
    val wifiOnly: StateFlow<Boolean> = settings.wifiOnly

    suspend fun signIn(activity: Activity) {
        auth.signIn(activity)
        request()
    }

    /** The notes stay on the phone. */
    suspend fun signOut() {
        auth.signOut()
        state.value = SyncStatus()
    }

    /** Deletes the account with everything on the server. Recordings made on this phone stay here. */
    suspend fun deleteAccount() = mutex.withLock {
        api.deleteAccount()
        dao.removeWithoutFile()
        dao.resetAll()
        settings.accountId = null
        settings.cursor = null
        signOut()
    }

    fun setWifiOnly(value: Boolean) {
        settings.setWifiOnly(value)
        request()
    }

    suspend fun setAiProcessing(enabled: Boolean) {
        val account = api.setAiProcessing(enabled)
        state.value = state.value.copy(aiProcessing = account.aiProcessingEnabled)
    }

    suspend fun videoUrl(uuid: String): String? = orNull { api.playback(uuid).videoUrl }

    suspend fun transcript(uuid: String): String? = orNull { api.transcript(uuid).text }

    /** Ids of the notes in which the words are said or written, null if the server did not answer. */
    suspend fun search(text: String): Set<String>? = orNull { api.search(text).items.map { it.videoId }.toSet() }

    /** Asks the server to repeat the steps that are not done, for example after AI processing was turned on. */
    suspend fun reprocess(uuid: String) {
        orNull { api.reprocess(uuid) }
        request(attempt = 1)
    }

    /** Preview image of a note that was recorded on another phone. It is downloaded once. */
    suspend fun thumbnail(uuid: String): File? {
        val file = File(context.cacheDir, "thumbnails/$uuid.jpg")
        if (file.exists()) return file
        return orNull {
            val url = api.playback(uuid).thumbnailUrl ?: return@orNull null
            withContext(Dispatchers.IO) {
                http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Thumbnail returned ${response.code}")
                    file.parentFile?.mkdirs()
                    val part = File.createTempFile("thumb", null, file.parentFile)
                    part.outputStream().use { checkNotNull(response.body).byteStream().copyTo(it) }
                    part.renameTo(file)
                }
                file
            }
        }
    }

    /** Runs the synchronisation as soon as there is a network. [attempt] counts checks for a finished processing. */
    fun request(attempt: Int = 0) {
        if (user.value == null) return
        if (attempt == 0) {
            enqueue("sync", ExistingWorkPolicy.APPEND_OR_REPLACE, NetworkType.CONNECTED, 0, 0)
        } else {
            enqueue("sync-follow-up", ExistingWorkPolicy.REPLACE, NetworkType.CONNECTED, FOLLOW_UP_SECONDS, attempt)
        }
    }

    private fun enqueue(name: String, policy: ExistingWorkPolicy, network: NetworkType, delay: Long, attempt: Int) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setInitialDelay(delay, TimeUnit.SECONDS)
            .setInputData(workDataOf(SyncWorker.ATTEMPT to attempt))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, policy, request)
    }

    /** One run in the background. Returns false if it has to be repeated later. */
    internal suspend fun run(attempt: Int): Boolean = mutex.withLock {
        if (user.value == null) return true
        state.value = state.value.copy(running = true)
        try {
            val metered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
            val result = engine.sync(uploadsAllowed = !settings.wifiOnly.value || !metered)
            val ai = api.account().aiProcessingEnabled
            if (result.uploadsWaiting) {
                enqueue("sync-wifi", ExistingWorkPolicy.KEEP, NetworkType.UNMETERED, 0, 0)
            }
            if (result.processing && attempt < MAX_FOLLOW_UPS) request(attempt + 1)
            state.value = SyncStatus(
                lastSuccess = System.currentTimeMillis(),
                uploadsWaiting = result.uploadsWaiting,
                aiProcessing = ai,
            )
            true
        } catch (e: CancellationException) {
            state.value = state.value.copy(running = false, upload = null)
            throw e
        } catch (e: IOException) {
            fail(e, "The server cannot be reached. The next attempt is automatic.")
            false
        } catch (e: OtherAccountException) {
            fail(e, "The videos on this phone belong to another account. Sign in with that account.")
            true
        } catch (e: Exception) {
            fail(e, "Synchronisation failed.")
            true
        }
    }

    private fun fail(e: Exception, message: String) {
        Log.w(TAG, message, e)
        state.value = state.value.copy(running = false, error = message, upload = null)
    }

    private suspend fun <T> orNull(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Request failed", e)
        null
    }

    companion object {
        private const val TAG = "SyncController"
        private const val FOLLOW_UP_SECONDS = 20L
        private const val MAX_FOLLOW_UPS = 15

        /** Returns null if the build has no server or no sign-in configuration. */
        fun create(context: Context, dao: SyncDao, settings: SettingsStore): SyncController? {
            val auth = when {
                BuildConfig.SERVER_URL.isEmpty() -> return null
                BuildConfig.DEV_TOKEN.isNotEmpty() -> DevAuth(BuildConfig.DEV_TOKEN)
                BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotEmpty() -> GoogleAuth(context)
                else -> return null
            }
            return SyncController(context, dao, settings, auth)
        }
    }
}

/**
 * Background run. If the system stops it during a long upload, WorkManager starts it again
 * and the upload continues from the last stored byte.
 */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val sync = (applicationContext as VideoDiaryApp).container.sync ?: return Result.success()
        return if (sync.run(inputData.getInt(ATTEMPT, 0))) Result.success() else Result.retry()
    }

    companion object {
        const val ATTEMPT = "attempt"
    }
}
