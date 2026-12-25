package dev.videodiary.sync

import dev.videodiary.domain.LocalCopies
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import java.util.Locale
import android.app.Activity
import dev.videodiary.domain.LiveText
import dev.videodiary.domain.DiaryAnswer
import dev.videodiary.domain.Recognizer
import dev.videodiary.domain.SearchModel
import dev.videodiary.speech.PhoneSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import android.os.Build
import android.net.NetworkCapabilities
import android.net.Network
import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.videodiary.data.BuildConfig
import androidx.credentials.exceptions.GetCredentialCancellationException
import dev.videodiary.domain.SignInCancelled
import dev.videodiary.domain.SyncService
import dev.videodiary.domain.SyncStatus
import dev.videodiary.data.SettingsStore
import dev.videodiary.data.SyncDao
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Implemented by the Application, so that the background worker finds the running controller. */
interface SyncHost {
    val syncController: SyncController?
}

/** Entry point of the synchronisation for the UI and for background work. */
class SyncController private constructor(
    private val context: Context,
    private val dao: SyncDao,
    private val settings: SettingsStore,
    private val auth: Auth,
) : SyncService {
    private val state = MutableStateFlow(SyncStatus())
    private val api = ServerApi(BuildConfig.SERVER_URL, auth::token)
    private val telemetry = Telemetry(File(context.filesDir, "client-events.log"), api, appBuild(context))
    private val engine = SyncEngine(
        dao,
        api,
        ResumableUploader(),
        settings,
        onUploadProgress = { uuid, percent ->
            if (state.value.upload != uuid to percent) state.value = state.value.copy(upload = uuid to percent)
        },
        onEvent = telemetry::log,
    )
    private val http = OkHttpClient()
    private val speech = PhoneSpeech(context)
    private val chatGpt = ChatGpt(context)
    private val quick = QuickProcessing(context, settings, api, engine, speech, chatGpt, ::logEvent)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    override val status: StateFlow<SyncStatus> = state

    init {
        // Lives as long as the process, like the controller. It only informs the screens: WorkManager itself waits
        // for the network before it runs a synchronisation.
        val manager = context.getSystemService(ConnectivityManager::class.java)
        state.value = SyncStatus(online = manager.activeNetwork != null)
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = state.update { it.copy(online = true) }

            override fun onLost(network: Network) = state.update { it.copy(online = false) }
        })
        telemetry.log(
            "app_start",
            detail = "android=${Build.VERSION.SDK_INT} model=${Build.MODEL} locale=${Locale.getDefault().toLanguageTag()} " +
                "free_mb=${context.filesDir.usableSpace / 1_000_000} network=${Telemetry.network(context)} " +
                "signed_in=${auth.user.value != null} chatgpt=${chatGpt.signedIn.value}",
        )
        // Every setting at the start and after each change, so that a report tells how the app was set up.
        val names = listOf(
            "way", "recognizer", "language", "search_model", "developer", "two_cameras", "auto_record",
            "exact_location", "wifi_only", "skin", "theme", "background", "noise_reduction",
        )
        val values = listOf<Flow<Any?>>(
            settings.processingMode, settings.recognizer, settings.speechLanguage, settings.searchModel,
            settings.developerMode, settings.twoCameras, settings.autoRecord, settings.exactLocation,
            settings.wifiOnly, settings.skin, settings.theme, settings.background, settings.noiseReduction,
        )
        scope.launch {
            combine(values) { now -> names.indices.joinToString(" ") { "${names[it]}=${now[it]}" } }
                .collect { telemetry.log("settings", detail = it) }
        }
    }
    override val user: StateFlow<String?> = auth.user
    override val wifiOnly: StateFlow<Boolean> = settings.wifiOnly

    override suspend fun signIn(host: Any) {
        try {
            auth.signIn(host as Activity)
        } catch (_: GetCredentialCancellationException) {
            throw SignInCancelled()
        }
        request()
    }

    /** The notes stay on the phone. */
    override suspend fun signOut() {
        auth.signOut()
        state.update { SyncStatus(online = it.online) }
    }

    /** Deletes the account with everything on the server. Recordings made on this phone stay here. */
    override suspend fun deleteAccount(): Unit = mutex.withLock {
        api.deleteAccount()
        dao.removeWithoutFile()
        dao.resetAll()
        settings.accountId = null
        settings.cursor = null
        signOut()
    }

    override suspend fun localCopies(): LocalCopies = withContext(Dispatchers.IO) {
        val files = dao.withServerCopy().map { File(it.filePath) }
        LocalCopies(files.size, files.sumOf { it.length() })
    }

    override suspend fun deleteLocalCopies(): LocalCopies = mutex.withLock {
        var removed = LocalCopies()
        for (note in dao.withServerCopy()) {
            // The server confirms its copy now, and the preview is kept for the gallery.
            if (orNull { api.playback(note.uuid) } == null || thumbnail(note.uuid) == null) continue
            val file = File(note.filePath)
            val size = file.length()
            dao.forgetFile(note.id)
            withContext(Dispatchers.IO) { file.delete() }
            removed = LocalCopies(removed.count + 1, removed.bytes + size)
        }
        logEvent("local_copies", "deleted=${removed.count} bytes=${removed.bytes}")
        removed
    }

    override fun syncNow() = request()

    override fun setWifiOnly(value: Boolean) {
        settings.setWifiOnly(value)
        request()
    }

    override suspend fun setAiProcessing(enabled: Boolean) {
        val account = api.setAiProcessing(enabled)
        state.value = state.value.copy(aiProcessing = account.aiProcessingEnabled)
    }

    override suspend fun videoUrl(uuid: String): String? = orNull { api.playback(uuid).videoUrl }

    override suspend fun transcript(uuid: String): String? = orNull { api.transcript(uuid).text }

    /** Ids of the notes in which the words are said or written, null if the server did not answer. */
    override suspend fun search(text: String): Set<String>? = orNull { api.search(text).items.map { it.videoId }.toSet() }

    override val processingRuns: StateFlow<List<String>> get() = quick.runs
    override val processingNow: StateFlow<String?> get() = quick.now

    override fun startLiveText() = quick.startLive()

    override fun processRecording(noteId: Long, live: LiveText?) {
        if (user.value == null) return
        scope.launch {
            // Not under the lock of the synchronisation: a long upload must not delay the tags.
            quick.process(noteId, live)
            request()
        }
    }

    override suspend fun ask(question: String): DiaryAnswer? {
        val started = System.currentTimeMillis()
        val answer = orNull {
            val result = api.ask(question, SearchModel.of(settings.searchModel.value).id)
            DiaryAnswer(result.answer ?: "No recordings with a transcript yet.", result.sources)
        }
        // Neither the question nor the answer is logged.
        logEvent("ask", "ok=${answer != null} ms=${System.currentTimeMillis() - started} sources=${answer?.sources?.size}")
        return answer
    }

    override val chatGptSignedIn: StateFlow<Boolean> get() = chatGpt.signedIn
    override suspend fun signInChatGpt(host: Any): String? {
        logEvent("chatgpt", "sign_in started")
        val error = chatGpt.signIn(host as Activity)
        logEvent("chatgpt", "sign_in " + (error ?: "done"))
        return error
    }

    override fun signOutChatGpt() {
        logEvent("chatgpt", "sign_out")
        chatGpt.signOut()
    }

    override suspend fun prepareRecognizer(): String {
        val recognizer = Recognizer.of(settings.recognizer.value)
        val language = settings.speechLanguage.value
        return try {
            speech.prepare(recognizer, language).also { logEvent("recognizer", "${recognizer.name} $language: $it") }
        } catch (e: Exception) {
            logEvent("recognizer", "${recognizer.name} $language failed: ${Telemetry.describe(e)}")
            throw e
        }
    }

    /** Asks the server to repeat the steps that are not done, for example after AI processing was turned on. */
    override suspend fun reprocess(uuid: String) {
        orNull { api.reprocess(uuid) }
        request(attempt = 1)
    }

    /** Preview image of a note that was recorded on another phone. It is downloaded once. */
    override suspend fun thumbnail(uuid: String): File? {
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

    private fun enqueue(
        name: String,
        policy: ExistingWorkPolicy,
        network: NetworkType,
        delay: Long,
        attempt: Int,
        failures: Int = 0,
    ) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setInitialDelay(delay, TimeUnit.SECONDS)
            .setInputData(workDataOf(SyncWorker.ATTEMPT to attempt, SyncWorker.FAILURES to failures))
            // Also used by Android when it stops a run.
            .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_SECONDS, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, policy, request)
    }

    /** Adds a technical event of another part of the app. It is sent with the next synchronisation. */
    fun logEvent(name: String, detail: String) = telemetry.log(name, detail = detail)

    /** Technical events of this phone, for sharing with the developer. */
    override fun technicalLog(): String = telemetry.history()

    /**
     * Repeats a failed run as soon as there is a network. The pause does not grow with every failure, because
     * a mobile connection that comes and goes would then lead to long waits. Only a long series of failures,
     * for example while the server is down, is repeated rarely.
     */
    internal fun retryAfterFailure(failures: Int) {
        val delay = if (failures < QUICK_RETRIES) RETRY_SECONDS else SLOW_RETRY_SECONDS
        // Two names in turn: a run never replaces or waits for itself.
        enqueue("sync-retry-${failures % 2}", ExistingWorkPolicy.REPLACE, NetworkType.CONNECTED, delay, 0, failures + 1)
    }

    /** One run in the background. Returns false if it has to be repeated later. */
    internal suspend fun run(attempt: Int, retry: Int = 0): Boolean = mutex.withLock {
        if (user.value == null) return true
        telemetry.log("sync_start", detail = "network=${Telemetry.network(context)} retry=$retry follow_up=$attempt")
        return watched { sync(attempt) }
    }

    /** Records network changes and the upload progress while [block] runs. */
    private suspend fun <T> watched(block: suspend () -> T): T = coroutineScope {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        var network = Telemetry.network(context)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(changed: Network, capabilities: NetworkCapabilities) {
                record(Telemetry.describe(capabilities))
            }

            override fun onLost(lost: Network) = record("none")

            private fun record(now: String) {
                if (now != network) {
                    network = now
                    telemetry.log("network", detail = now)
                }
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        val ticker = launch {
            while (true) {
                delay(REPORT_MILLIS)
                state.value.upload?.let { (uuid, percent) ->
                    telemetry.log("upload_progress", uuid, "percent=$percent network=$network")
                }
                telemetry.flush()
            }
        }
        try {
            block()
        } finally {
            ticker.cancel()
            manager.unregisterNetworkCallback(callback)
        }
    }

    private suspend fun sync(attempt: Int): Boolean {
        state.value = state.value.copy(running = true)
        return try {
            val metered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
            val result = engine.sync(uploadsAllowed = !settings.wifiOnly.value || !metered)
            val account = api.account()
            if (result.uploadsWaiting) {
                enqueue("sync-wifi", ExistingWorkPolicy.KEEP, NetworkType.UNMETERED, 0, 0)
            }
            if (result.processing && attempt < MAX_FOLLOW_UPS) request(attempt + 1)
            state.value = SyncStatus(
                lastSuccess = System.currentTimeMillis(),
                uploadsWaiting = result.uploadsWaiting,
                aiProcessing = account.aiProcessingEnabled,
                online = state.value.online,
                backupInPlan = account.has("cloud_sync"),
                aiInPlan = account.has("ai_processing"),
            )
            telemetry.log("sync_done", detail = "uploads_waiting=${result.uploadsWaiting} processing=${result.processing}")
            telemetry.flush()
            true
        } catch (e: CancellationException) {
            state.value = state.value.copy(running = false, upload = null)
            telemetry.log("sync_stopped")
            throw e
        } catch (e: IOException) {
            fail(e, "The server cannot be reached. The next attempt is automatic.")
            telemetry.flush()
            false
        } catch (e: OtherAccountException) {
            fail(e, "The videos on this phone belong to another account. Sign in with that account.")
            true
        } catch (e: Exception) {
            fail(e, "Synchronisation failed.")
            telemetry.flush()
            true
        }
    }

    /** Android stopped the background run, for example because it took too long. */
    internal fun stoppedBySystem(reason: Int) = telemetry.log("worker_stopped", detail = "reason=$reason")

    private fun fail(e: Exception, message: String) {
        Log.w(TAG, message, e)
        telemetry.log("sync_failed", detail = Telemetry.describe(e))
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
        private fun appBuild(context: Context): Int =
            PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)).toInt()

        private const val TAG = "SyncController"
        private const val FOLLOW_UP_SECONDS = 20L
        private const val MAX_FOLLOW_UPS = 15
        private const val RETRY_SECONDS = 10L
        private const val SLOW_RETRY_SECONDS = 300L
        private const val QUICK_RETRIES = 30
        private const val REPORT_MILLIS = 30_000L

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
        val sync = (applicationContext as SyncHost).syncController ?: return Result.success()
        val failures = inputData.getInt(FAILURES, 0)
        return try {
            if (!sync.run(inputData.getInt(ATTEMPT, 0), failures)) sync.retryAfterFailure(failures)
            Result.success()
        } catch (e: CancellationException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) sync.stoppedBySystem(stopReason)
            throw e
        }
    }

    companion object {
        const val ATTEMPT = "attempt"
        const val FAILURES = "failures"
    }
}
