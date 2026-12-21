package dev.videodiary.server

import com.google.auth.oauth2.GoogleCredentials
import com.google.cloud.storage.StorageOptions
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

private fun env(name: String): String = checkNotNull(System.getenv(name)) { "Environment variable $name is not set" }

fun main() {
    val database = openDatabase(
        DatabaseConfig(
            jdbcUrl = env("DB_URL"),
            user = env("DB_USER"),
            password = env("DB_PASSWORD"),
            cloudSqlInstance = System.getenv("CLOUD_SQL_INSTANCE"),
        ),
    )
    migrateDatabase(database)

    val credentials = GoogleCredentials.getApplicationDefault()
        .createScoped("https://www.googleapis.com/auth/cloud-platform")
    val services = Services(
        accounts = AccountRepository(database, env("REGION")),
        videos = VideoRepository(database),
        tokens = IdentityPlatformTokenVerifier(env("GOOGLE_CLOUD_PROJECT"), GoogleCertificates()),
        objects = CloudObjectStore(StorageOptions.getDefaultInstance().service, credentials, env("BUCKET")),
        // Replaced by Cloud Tasks together with the worker; until then a video stays in "uploaded".
        queue = { _, _ -> },
    )
    // Cloud Run passes the port in PORT.
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    embeddedServer(Netty, port = port) { videoDiaryModule(services) }.start(wait = true)
}
