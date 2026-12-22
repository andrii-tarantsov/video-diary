package dev.videodiary.sync

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import dev.videodiary.data.BuildConfig
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/** Sign-in of the user. The rest of the app does not know which service is behind it. */
interface Auth {
    /** E-mail address or name of the signed-in user, null if nobody is signed in. */
    val user: StateFlow<String?>
    suspend fun signIn(activity: Activity)
    suspend fun signOut()

    /** A valid ID token for the server. */
    suspend fun token(): String
}

/**
 * Google account through Identity Platform.
 * https://firebase.google.com/docs/auth/android/google-signin
 */
class GoogleAuth(private val context: Context) : Auth {
    private val firebase: FirebaseAuth = FirebaseAuth.getInstance(
        FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .build(),
        ),
    )
    private val credentials = CredentialManager.create(context)
    private val state = MutableStateFlow(name())
    override val user: StateFlow<String?> = state

    override suspend fun signIn(activity: Activity) {
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = credentials.getCredential(activity, request).credential
        check(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Unexpected credential" }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        firebase.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        state.value = name()
    }

    override suspend fun signOut() {
        firebase.signOut()
        state.value = null
        credentials.clearCredentialState(ClearCredentialStateRequest())
    }

    override suspend fun token(): String {
        val user = checkNotNull(firebase.currentUser) { "Nobody is signed in" }
        return try {
            checkNotNull(user.getIdToken(false).await().token)
        } catch (e: FirebaseNetworkException) {
            throw IOException(e)
        }
    }

    private fun name(): String? = firebase.currentUser?.let { it.email ?: it.uid }
}

/** Fixed token for the local dev server. Used only in builds made with DEV_TOKEN. */
class DevAuth(private val token: String) : Auth {
    private val state = MutableStateFlow<String?>(null)
    override val user: StateFlow<String?> = state

    override suspend fun signIn(activity: Activity) {
        state.value = token
    }

    override suspend fun signOut() {
        state.value = null
    }

    override suspend fun token() = token
}
