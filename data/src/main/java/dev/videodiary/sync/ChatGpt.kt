package dev.videodiary.sync

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.first
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.addJsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * "Sign in with ChatGPT" with plan usage, the flow for open-source and locally run apps:
 * https://developers.openai.com/siwc/token-sharing-open-source
 * The documentation describes it for a computer; its use on Android is a trial. The tokens are used for the
 * user's own requests only and are not verified as an identity.
 */
class ChatGpt(context: Context) {
    private val prefs = context.getSharedPreferences("chatgpt", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder().readTimeout(2, TimeUnit.MINUTES).build()
    private val state = MutableStateFlow(prefs.getString(REFRESH, null) != null)
    val signedIn: StateFlow<Boolean> = state

    fun signOut() {
        prefs.edit().remove(ACCESS).remove(REFRESH).remove(EXPIRES).apply()
        state.value = false
    }

    /** Opens the browser and waits for the answer on this phone. Returns null on success, else what went wrong. */
    suspend fun signIn(activity: Activity): String? = withContext(Dispatchers.IO) {
        try {
            ServerSocket(PORT, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 5 * 60_000
                val verifier = random()
                val expected = random()
                val hostId = prefs.getString(HOST, null)
                    ?: "urn:uuid:${UUID.randomUUID()}".also { prefs.edit().putString(HOST, it).apply() }
                val registered = prefs.getString(CLIENT, null)
                val challenge = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
                val url = "https://auth.openai.com/api/accounts/authorize".toHttpUrl().newBuilder()
                    .addQueryParameter("client_id", registered ?: "dynamic_agent_client")
                    .apply { if (registered == null) addQueryParameter("agent_name_hint", "Video Diary") }
                    .addQueryParameter("ext_agent_host_id", hostId)
                    .addQueryParameter("response_type", "code")
                    .addQueryParameter("redirect_uri", REDIRECT)
                    .addQueryParameter("scope", "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct")
                    .addQueryParameter("resource", API)
                    .addQueryParameter("state", expected)
                    .addQueryParameter("nonce", random())
                    .addQueryParameter("code_challenge_method", "S256")
                    .addQueryParameter("code_challenge", challenge)
                    .build()
                withContext(Dispatchers.Main) {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())))
                }
                var callback: Uri? = null
                while (callback == null) {
                    server.accept().use { socket ->
                        val line = socket.getInputStream().bufferedReader().readLine().orEmpty()
                        val path = line.split(' ').getOrNull(1).orEmpty()
                        if (path.startsWith("/auth/callback")) callback = Uri.parse("http://127.0.0.1$path")
                        val page = "<!doctype html><meta name=viewport content='width=device-width'>" +
                            "<p style='font:24px sans-serif'>Sign-in received. Return to Video Diary to finish.</p>"
                        socket.getOutputStream().write(
                            ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\n" +
                                "Content-Length: ${page.length}\r\n\r\n$page").toByteArray(),
                        )
                    }
                }
                val answer = callback!!
                answer.getQueryParameter("error")?.let { return@withContext "OpenAI refused: $it" }
                if (answer.getQueryParameter("state") != expected) return@withContext "The answer does not belong to this sign-in"
                val client = answer.getQueryParameter("client_id") ?: registered
                    ?: return@withContext "OpenAI returned no client id"
                prefs.edit().putString(CLIENT, client).apply()
                // The browser is still in front, and Android 15 and newer refuses the network to an app in the
                // background: https://developer.android.com/about/versions/15/behavior-changes-all
                (activity as LifecycleOwner).lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                token(
                    FormBody.Builder().add("grant_type", "authorization_code").add("client_id", client)
                        .add("code", answer.getQueryParameter("code").orEmpty()).add("code_verifier", verifier)
                        .add("redirect_uri", REDIRECT).add("resource", API).build(),
                )
                state.value = true
                null
            }
        } catch (e: Exception) {
            "Sign-in failed: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun token(form: FormBody) {
        val request = Request.Builder().url("https://auth.openai.com/api/accounts/oauth/token").post(form).build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { "Token request returned ${response.code}" }
            val json = Json.parseToJsonElement(text).jsonObject
            prefs.edit()
                .putString(ACCESS, json.getValue("access_token").jsonPrimitive.content)
                .putString(REFRESH, json["refresh_token"]?.jsonPrimitive?.content ?: prefs.getString(REFRESH, null))
                .putLong(EXPIRES, System.currentTimeMillis() + json.getValue("expires_in").jsonPrimitive.long * 1000)
                .apply()
        }
    }

    private fun accessToken(): String {
        if (System.currentTimeMillis() > prefs.getLong(EXPIRES, 0) - 60_000) {
            token(
                FormBody.Builder().add("grant_type", "refresh_token")
                    .add("client_id", checkNotNull(prefs.getString(CLIENT, null)))
                    .add("refresh_token", checkNotNull(prefs.getString(REFRESH, null)) { "Not signed in with ChatGPT" })
                    .add("resource", API).build(),
            )
        }
        return checkNotNull(prefs.getString(ACCESS, null)) { "Not signed in with ChatGPT" }
    }

    private fun send(request: Request.Builder): String {
        val built = request.header("Authorization", "Bearer ${accessToken()}").build()
        http.newCall(built).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { "OpenAI returned ${response.code} ${text.take(200)}" }
            return text
        }
    }

    /** The first model that the plan lists. The documentation asks to take models from this list. */
    private fun model(preferred: String): String {
        val list = Json.parseToJsonElement(send(Request.Builder().url("$API/models"))).jsonObject
        val models = (list["models"] ?: list["data"])!!.jsonArray.map { it.jsonObject }
            .filter { it["visibility"]?.jsonPrimitive?.content.let { v -> v == null || v == "list" } }
            .mapNotNull { (it["slug"] ?: it["id"])?.jsonPrimitive?.content }
        return models.firstOrNull { it == preferred } ?: models.first()
    }

    /** Tags and mood of a transcript with the same instructions as the server uses. Returns model and JSON. */
    suspend fun tags(setup: RemoteTaggingSetup, transcript: String): Pair<String, JsonObject> =
        withContext(Dispatchers.IO) {
            val model = model(setup.model)
            val input = buildJsonObject {
                put("transcript", transcript)
                putJsonArray("existing_tags") { setup.existingTags.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
            }
            val body = buildJsonObject {
                put("model", model)
                put("store", false)
                put("stream", true)
                put("instructions", setup.instructions)
                putJsonArray("input") {
                    addJsonObject {
                        put("type", "message")
                        put("role", "user")
                        put("content", input.toString())
                    }
                }
                putJsonObject("text") {
                    putJsonObject("format") {
                        put("type", "json_schema")
                        put("name", "video_tags")
                        put("strict", true)
                        put("schema", Json.parseToJsonElement(setup.schema))
                    }
                }
            }
            val events = send(
                Request.Builder().url("$API/responses")
                    .post(body.toString().toRequestBody("application/json".toMediaType())),
            )
            val output = StringBuilder()
            var completed = false
            events.lineSequence().filter { it.startsWith("data:") }.forEach { line ->
                val event = runCatching { Json.parseToJsonElement(line.removePrefix("data:").trim()).jsonObject }
                    .getOrNull() ?: return@forEach
                when (event["type"]?.jsonPrimitive?.content) {
                    "response.output_text.delta" -> output.append(event.getValue("delta").jsonPrimitive.content)
                    "response.completed" -> completed = true
                    "response.failed", "response.incomplete", "error" -> error("OpenAI: ${line.take(200)}")
                }
            }
            check(completed) { "The answer of OpenAI was not completed" }
            model to Json.parseToJsonElement(output.toString()).jsonObject
        }

    private companion object {
        const val PORT = 1455
        const val REDIRECT = "http://127.0.0.1:$PORT/auth/callback"
        const val API = "https://api.openai.com/v1"
        const val ACCESS = "access"
        const val REFRESH = "refresh"
        const val EXPIRES = "expires"
        const val CLIENT = "client"
        const val HOST = "host"

        fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

        fun random() = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })
    }
}
