package dev.videodiary.server

/** Checks an ID token and returns the user id, or null if the token is not valid. */
fun interface TokenVerifier {
    suspend fun verify(token: String): String?
}
