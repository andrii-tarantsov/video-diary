package dev.videodiary.domain

import kotlinx.coroutines.flow.StateFlow

/** Settings kept on the phone. The appearance is stored as names; their meaning belongs to the design module. */
interface SettingsRepository {
    /** Null if the user has not chosen one. */
    val theme: StateFlow<String?>
    val background: StateFlow<String?>
    fun setTheme(name: String)
    fun setBackground(name: String)

    /** The whole look of the app; null if the user has not chosen one. */
    val skin: StateFlow<String?>
    fun setSkin(name: String)

    /** Save the exact coordinates of a recording instead of approximate ones. */
    val exactLocation: StateFlow<Boolean>
    fun setExactLocation(value: Boolean)

    /** Start recording as soon as the record screen of the app opens. */
    val autoRecord: StateFlow<Boolean>
    fun setAutoRecord(value: Boolean)

    /** Shows on every screen how tags are made and what happened to the last recording. */
    val developerMode: StateFlow<Boolean>
    fun setDeveloperMode(value: Boolean)

    /** Remove noise from the sound while recording. */
    val noiseReduction: StateFlow<Boolean>
    fun setNoiseReduction(value: Boolean)

    /** Names of [ProcessingMode] and [Recognizer], a language tag, and the id of a [SearchModel]. */
    val processingMode: StateFlow<String?>
    fun setProcessingMode(name: String)
    val recognizer: StateFlow<String?>
    fun setRecognizer(name: String)
    val speechLanguage: StateFlow<String>
    fun setSpeechLanguage(tag: String)
    val searchModel: StateFlow<String?>
    fun setSearchModel(id: String)

    /** Record with the front and the back camera at the same time, on phones that can. */
    val twoCameras: StateFlow<Boolean>
    fun setTwoCameras(value: Boolean)

    /** Where the user put the small window, as parts of the screen from the top left; null if never moved. */
    var windowPosition: Pair<Float, Float>?

    /** The permission for the location is asked for once without the user's request. */
    var locationAsked: Boolean
}
