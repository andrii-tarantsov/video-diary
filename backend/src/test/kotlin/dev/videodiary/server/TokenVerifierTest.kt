package dev.videodiary.server

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TokenVerifierTest {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val verifier = IdentityPlatformTokenVerifier("project") { id ->
        (pair.public as RSAPublicKey).takeIf { id == "key-1" }
    }

    private fun token(
        project: String = "project",
        issuerProject: String = "project",
        subject: String = "uid-1",
        key: String = "key-1",
        expiresAt: Instant = Instant.now().plusSeconds(3600),
        authTime: Instant = Instant.now().minusSeconds(60),
        algorithm: Algorithm = Algorithm.RSA256(null, pair.private as RSAPrivateKey),
    ): String = JWT.create().withKeyId(key).withAudience(project)
        .withIssuer("https://securetoken.google.com/$issuerProject").withSubject(subject)
        .withIssuedAt(Instant.now().minusSeconds(60)).withExpiresAt(expiresAt)
        .withClaim("auth_time", authTime).withClaim("email", "a@example.com").sign(algorithm)

    @Test
    fun acceptsAValidToken() =
        assertEquals(Identity("identity_platform", "uid-1", "a@example.com"), verifier.verify(token()))

    @Test
    fun rejectsInvalidTokens() {
        val other = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        assertNull(verifier.verify("not-a-token"))
        assertNull(verifier.verify(token(project = "other")))
        assertNull(verifier.verify(token(issuerProject = "other")))
        assertNull(verifier.verify(token(subject = "")))
        assertNull(verifier.verify(token(key = "key-2")))
        assertNull(verifier.verify(token(expiresAt = Instant.now().minusSeconds(10))))
        assertNull(verifier.verify(token(authTime = Instant.now().plusSeconds(600))))
        assertNull(verifier.verify(token(algorithm = Algorithm.HMAC256("secret"))))
        assertNull(verifier.verify(token(algorithm = Algorithm.RSA256(null, other.private as RSAPrivateKey))))
    }
}
