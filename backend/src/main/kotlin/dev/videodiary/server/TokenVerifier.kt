package dev.videodiary.server

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.JWTVerificationException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.cert.CertificateFactory
import java.security.interfaces.RSAPublicKey
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.json.Json

/** Checks an ID token and returns the identity, or null if the token is not valid. */
fun interface TokenVerifier {
    fun verify(token: String): Identity?
}

/** Finds a public key by the `kid` value of a token header. */
fun interface PublicKeySource {
    fun key(id: String): RSAPublicKey?
}

/**
 * Verifies ID tokens of Identity Platform by the rules of
 * https://firebase.google.com/docs/auth/admin/verify-id-tokens (third-party JWT library).
 */
class IdentityPlatformTokenVerifier(private val projectId: String, private val keys: PublicKeySource) : TokenVerifier {

    override fun verify(token: String): Identity? = try {
        val header = JWT.decode(token)
        val key = header.keyId?.takeIf { header.algorithm == "RS256" }?.let(keys::key)
        key?.let {
            // The library also rejects a token whose exp is in the past or whose iat is in the future.
            val jwt = JWT.require(Algorithm.RSA256(it, null))
                .withIssuer("https://securetoken.google.com/$projectId")
                .withAudience(projectId)
                .withClaimPresence("exp")
                .withClaimPresence("iat")
                .build()
                .verify(token)
            val authTime = jwt.getClaim("auth_time").asInstant()
            if (jwt.subject.isNullOrEmpty() || authTime == null || authTime.isAfter(Instant.now())) {
                null
            } else {
                Identity(
                    "identity_platform", jwt.subject, jwt.getClaim("email").asString(),
                    emailVerified = jwt.getClaim("email_verified").asBoolean() == true,
                )
            }
        }
    } catch (e: JWTVerificationException) {
        null
    }
}

/** Public certificates of Identity Platform, kept for the max-age that the endpoint returns. */
class GoogleCertificates(private val http: HttpClient = HttpClient.newHttpClient()) : PublicKeySource {
    private var keys: Map<String, RSAPublicKey> = emptyMap()
    private var expiresAt: Instant = Instant.MIN

    @Synchronized
    override fun key(id: String): RSAPublicKey? {
        if (Instant.now() >= expiresAt) load()
        return keys[id]
    }

    private fun load() {
        val request = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(10)).build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "Certificate endpoint returned ${response.statusCode()}" }
        val factory = CertificateFactory.getInstance("X.509")
        keys = Json.decodeFromString<Map<String, String>>(response.body())
            .mapValues { (_, pem) -> factory.generateCertificate(pem.byteInputStream()).publicKey as RSAPublicKey }
        val maxAge = response.headers().firstValue("Cache-Control").orElse("")
            .let { Regex("""max-age=(\d+)""").find(it) }?.groupValues?.get(1)?.toLong() ?: 0
        expiresAt = Instant.now().plusSeconds(maxAge)
    }

    private companion object {
        const val URL = "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com"
    }
}
