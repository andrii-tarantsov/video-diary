package dev.videodiary.domain

import java.io.File
import kotlinx.coroutines.flow.StateFlow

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
    /** Whether the phone has a network. */
    val online: Boolean = true,
    /** Whether the plan includes the copy on the server, and transcripts with automatic tags. */
    val backupInPlan: Boolean = true,
    val aiInPlan: Boolean = true,
)

/** Video files on this phone that the server also has: how many and their size. */
data class LocalCopies(val count: Int = 0, val bytes: Long = 0)

/** The user closed the sign-in dialog. */
class SignInCancelled : Exception()

/** The account and the copy of the diary on the server, as the rest of the app sees them. */
interface SyncService {
    val status: StateFlow<SyncStatus>

    /** E-mail address or name of the signed-in user, null if nobody is signed in. */
    val user: StateFlow<String?>
    val wifiOnly: StateFlow<Boolean>

    /** [host] is the screen of the platform that can show the sign-in dialog (an Activity on Android). */
    suspend fun signIn(host: Any)

    /** The notes stay on the phone. */
    suspend fun signOut()

    /** Deletes the account with everything on the server. Recordings made on this phone stay here. */
    suspend fun deleteAccount()

    /** The files that [deleteLocalCopies] would remove. */
    suspend fun localCopies(): LocalCopies

    /**
     * Removes the video files that the server has. The notes stay, and their videos are then played from the server.
     * A file stays if the server does not confirm its copy now. Returns what was removed.
     */
    suspend fun deleteLocalCopies(): LocalCopies

    /** Sends local changes and fetches changes as soon as there is a network. */
    fun syncNow()
    fun setWifiOnly(value: Boolean)
    suspend fun setAiProcessing(enabled: Boolean)

    suspend fun videoUrl(uuid: String): String?
    suspend fun transcript(uuid: String): String?

    /** Ids of the notes in which the words are said or written, null if the server did not answer. */
    suspend fun search(text: String): Set<String>?

    /** Makes text, tags and mood of a new recording in the way chosen in the settings. */
    fun processRecording(noteId: Long, live: LiveText?)

    /** Starts recognition for a recording that is about to begin, if the chosen way needs it. */
    fun startLiveText(): LiveText?

    /** How long the recent recordings took until their tags, newest first, for comparing the ways. */
    val processingRuns: StateFlow<List<String>>

    /** What is being done for the newest recording, null when nothing is. */
    val processingNow: StateFlow<String?>

    /** Answer to a question about the diary, null if the server did not answer. */
    suspend fun ask(question: String): DiaryAnswer?

    /** Signed in with ChatGPT for way E. [host] is the screen that can open the browser. */
    val chatGptSignedIn: StateFlow<Boolean>
    suspend fun signInChatGpt(host: Any): String?
    fun signOutChatGpt()

    /** Downloads what the recognizer on the phone needs and reports its state. */
    suspend fun prepareRecognizer(): String

    /** Asks the server to repeat the steps that are not done. */
    suspend fun reprocess(uuid: String)

    /** Preview image of a note that was recorded on another phone. */
    suspend fun thumbnail(uuid: String): File?

    /** Technical events of this phone, for sharing with the developer. */
    fun technicalLog(): String
}
