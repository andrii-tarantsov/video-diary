package dev.videodiary.data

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
        const val KEY_TWO_CAMERAS = "two_cameras"
        const val KEY_WINDOW_X = "window_x"
        const val KEY_WINDOW_Y = "window_y"
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_ACCOUNT = "sync_account"
        const val KEY_CURSOR = "sync_cursor"
    }
}
