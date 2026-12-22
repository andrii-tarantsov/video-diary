package dev.videodiary.domain

import kotlinx.coroutines.flow.StateFlow

/** Settings kept on the phone. The appearance is stored as names; their meaning belongs to the design module. */
interface SettingsRepository {
    /** Null if the user has not chosen one. */
    val theme: StateFlow<String?>
    val background: StateFlow<String?>
    fun setTheme(name: String)
    fun setBackground(name: String)
}
