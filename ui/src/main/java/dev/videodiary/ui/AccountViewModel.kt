package dev.videodiary.ui

import kotlinx.coroutines.async
import dev.videodiary.domain.LocalCopies
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.videodiary.domain.SignInCancelled
import dev.videodiary.domain.SyncService
import dev.videodiary.domain.SyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountState(val user: String?, val status: SyncStatus, val wifiOnly: Boolean)

/** What a screen can ask the account and the synchronisation to do. */
interface AccountActions {
    /** [host] is the screen that shows the sign-in dialog. */
    fun signIn(host: Any)
    fun signOut()
    fun deleteAccount()
    fun syncNow()
    fun setWifiOnly(value: Boolean)
    suspend fun localCopies(): LocalCopies
    suspend fun deleteLocalCopies(): LocalCopies
    fun setAiProcessing(enabled: Boolean)
    fun reprocess(uuid: String)
    fun technicalLog(): String
}

class AccountViewModel(private val sync: SyncService?) : ViewModel(), AccountActions {

    /** Null if this build has no server. */
    val state: StateFlow<AccountState?> = if (sync == null) {
        MutableStateFlow(null)
    } else {
        combine(sync.user, sync.status, sync.wifiOnly) { user, status, wifiOnly -> AccountState(user, status, wifiOnly) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                AccountState(sync.user.value, sync.status.value, sync.wifiOnly.value),
            )
    }

    private val failureChannel = Channel<String>(Channel.BUFFERED)

    /** Texts to show when an action did not work. */
    val failures = failureChannel.receiveAsFlow()

    override fun signIn(host: Any) = run { it.signIn(host) }
    override fun signOut() = run { it.signOut() }
    override fun deleteAccount() = run { it.deleteAccount() }
    override fun syncNow() = run { it.syncNow() }
    override suspend fun localCopies() = sync?.localCopies() ?: LocalCopies()
    // In the scope of the model: leaving the screen does not stop the removal halfway.
    override suspend fun deleteLocalCopies() =
        viewModelScope.async { sync?.deleteLocalCopies() ?: LocalCopies() }.await()
    override fun setWifiOnly(value: Boolean) = run { it.setWifiOnly(value) }
    override fun setAiProcessing(enabled: Boolean) = run { it.setAiProcessing(enabled) }
    override fun reprocess(uuid: String) = run { it.reprocess(uuid) }
    override fun technicalLog(): String = sync?.technicalLog().orEmpty()

    private fun run(action: suspend (SyncService) -> Unit) {
        val service = sync ?: return
        viewModelScope.launch {
            try {
                action(service)
            } catch (e: CancellationException) {
                throw e
            } catch (_: SignInCancelled) {
                // Closing the sign-in dialog is not a failure.
            } catch (e: Exception) {
                Log.w("AccountViewModel", "Action failed", e)
                failureChannel.send("That did not work. Try again later.")
            }
        }
    }
}
