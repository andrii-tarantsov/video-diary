package dev.videodiary.server

import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

fun main() {
    // Cloud Run passes the port in PORT.
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    // Every token is rejected until Identity Platform verification is implemented.
    val tokens = TokenVerifier { null }
    embeddedServer(Netty, port = port) {
        videoDiaryModule(InMemoryVideoRepository(), tokens)
    }.start(wait = true)
}
