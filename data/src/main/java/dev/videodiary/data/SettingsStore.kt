package dev.videodiary.data

import dev.videodiary.domain.SPEECH_LANGUAGES

import android.content.Context
import dev.videodiary.domain.SettingsRepository
import dev.videodiary.sync.SyncMemory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** App settings kept on the phone. New settings are added here as properties. */
class SettingsStore(context: Context) : SyncMemory, SettingsRepository {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val themeState = MutableStateFlow(prefs.getString(KEY_THEME, null))
    override val theme: StateFlow<String?> = themeState

    override fun setTheme(name: String) {
        prefs.edit().putString(KEY_THEME, name).apply()
        themeState.value = name
    }

    private val backgroundState = MutableStateFlow(prefs.getString(KEY_BACKGROUND, null))
    override val background: StateFlow<String?> = backgroundState

    override fun setBackground(name: String) {
        prefs.edit().putString(KEY_BACKGROUND, name).apply()
        backgroundState.value = name
    }

    private val skinState = MutableStateFlow(prefs.getString(KEY_SKIN, null))
    override val skin: StateFlow<String?> = skinState

    override fun setSkin(name: String) {
        prefs.edit().putString(KEY_SKIN, name).apply()
        skinState.value = name
    }

    private val exactLocationState = MutableStateFlow(prefs.getBoolean(KEY_EXACT_LOCATION, false))
    override val exactLocation: StateFlow<Boolean> = exactLocationState

    override fun setExactLocation(value: Boolean) {
        prefs.edit().putBoolean(KEY_EXACT_LOCATION, value).apply()
        exactLocationState.value = value
    }

    private val autoRecordState = MutableStateFlow(prefs.getBoolean(KEY_AUTO_RECORD, false))
    override val autoRecord: StateFlow<Boolean> = autoRecordState

    override fun setAutoRecord(value: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RECORD, value).apply()
        autoRecordState.value = value
    }

    private val developerModeState = MutableStateFlow(prefs.getBoolean(KEY_DEVELOPER, false))
    override val developerMode: StateFlow<Boolean> = developerModeState

    override fun setDeveloperMode(value: Boolean) {
        prefs.edit().putBoolean(KEY_DEVELOPER, value).apply()
        developerModeState.value = value
    }

    private val noiseReductionState = MutableStateFlow(prefs.getBoolean(KEY_NOISE, false))
    override val noiseReduction: StateFlow<Boolean> = noiseReductionState

    override fun setNoiseReduction(value: Boolean) {
        prefs.edit().putBoolean(KEY_NOISE, value).apply()
        noiseReductionState.value = value
    }

    private fun stored(key: String) = MutableStateFlow(prefs.getString(key, null))

    private val processingModeState = stored(KEY_PROCESSING_MODE)
    override val processingMode: StateFlow<String?> = processingModeState
    override fun setProcessingMode(name: String) {
        prefs.edit().putString(KEY_PROCESSING_MODE, name).apply()
        processingModeState.value = name
    }

    private val recognizerState = stored(KEY_RECOGNIZER)
    override val recognizer: StateFlow<String?> = recognizerState
    override fun setRecognizer(name: String) {
        prefs.edit().putString(KEY_RECOGNIZER, name).apply()
        recognizerState.value = name
    }

    private val speechLanguageState = MutableStateFlow(prefs.getString(KEY_SPEECH_LANGUAGE, null) ?: SPEECH_LANGUAGES[0])
    override val speechLanguage: StateFlow<String> = speechLanguageState
    override fun setSpeechLanguage(tag: String) {
        prefs.edit().putString(KEY_SPEECH_LANGUAGE, tag).apply()
        speechLanguageState.value = tag
    }

    private val searchModelState = stored(KEY_SEARCH_MODEL)
    override val searchModel: StateFlow<String?> = searchModelState
    override fun setSearchModel(id: String) {
        prefs.edit().putString(KEY_SEARCH_MODEL, id).apply()
        searchModelState.value = id
    }

    private val twoCamerasState = MutableStateFlow(prefs.getBoolean(KEY_TWO_CAMERAS, false))
    override val twoCameras: StateFlow<Boolean> = twoCamerasState

    override fun setTwoCameras(value: Boolean) {
        prefs.edit().putBoolean(KEY_TWO_CAMERAS, value).apply()
        twoCamerasState.value = value
    }

    override var windowPosition: Pair<Float, Float>?
        get() = if (prefs.contains(KEY_WINDOW_X)) {
            prefs.getFloat(KEY_WINDOW_X, 0f) to prefs.getFloat(KEY_WINDOW_Y, 0f)
        } else {
            null
        }
        set(value) {
            if (value == null) return
            prefs.edit().putFloat(KEY_WINDOW_X, value.first).putFloat(KEY_WINDOW_Y, value.second).apply()
        }

    override var locationAsked: Boolean
        get() = prefs.getBoolean(KEY_LOCATION_ASKED, false)
        set(value) = prefs.edit().putBoolean(KEY_LOCATION_ASKED, value).apply()

    private val wifiOnlyState = MutableStateFlow(prefs.getBoolean(KEY_WIFI_ONLY, true))

    /** Videos are uploaded on unmetered networks only. */
    val wifiOnly: StateFlow<Boolean> = wifiOnlyState

    fun setWifiOnly(value: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply()
        wifiOnlyState.value = value
    }

    override var accountId: String?
        get() = prefs.getString(KEY_ACCOUNT, null)
        set(value) = prefs.edit().putString(KEY_ACCOUNT, value).apply()

    override var cursor: String?
        get() = prefs.getString(KEY_CURSOR, null)
        set(value) = prefs.edit().putString(KEY_CURSOR, value).apply()

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_SKIN = "skin"
        const val KEY_BACKGROUND = "background"
        const val KEY_EXACT_LOCATION = "exact_location"
        const val KEY_LOCATION_ASKED = "location_asked"
        const val KEY_AUTO_RECORD = "auto_record"
        const val KEY_NOISE = "noise_reduction"
        const val KEY_DEVELOPER = "developer_mode"
        const val KEY_PROCESSING_MODE = "processing_mode"
        const val KEY_RECOGNIZER = "recognizer"
        const val KEY_SPEECH_LANGUAGE = "speech_language"
        const val KEY_SEARCH_MODEL = "search_model"
        const val KEY_TWO_CAMERAS = "two_cameras"
        const val KEY_WINDOW_X = "window_grid_x"
        const val KEY_WINDOW_Y = "window_grid_y"
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_ACCOUNT = "sync_account"
        const val KEY_CURSOR = "sync_cursor"
    }
}
