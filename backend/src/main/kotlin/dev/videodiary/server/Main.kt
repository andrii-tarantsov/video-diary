package dev.videodiary.server

import com.google.auth.oauth2.GoogleCredentials
import com.google.cloud.storage.StorageOptions
import com.google.cloud.tasks.v2.CloudTasksClient
import com.google.cloud.tasks.v2.QueueName
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

private fun env(name: String): String = checkNotNull(System.getenv(name)) { "Environment variable $name is not set" }

/** Attempts of one processing task. Must equal max_attempts of the queue in infra/. */
private const val MAX_ATTEMPTS = 5

/** Runs the API, or the worker if ROLE is "worker". Both services use the same image. */
fun main() {
    val worker = System.getenv("ROLE") == "worker"
    val database = openDatabase(
        DatabaseConfig(
            jdbcUrl = env("DB_URL"),
            user = env("DB_USER"),
            password = env("DB_PASSWORD"),
            cloudSqlInstance = System.getenv("CLOUD_SQL_INSTANCE"),
            // A worker handles one task at a time; the smallest database accepts few connections.
            maxPoolSize = if (worker) 2 else 5,
        ),
    )
    migrateDatabase(database)

    val credentials = GoogleCredentials.getApplicationDefault()
        .createScoped("https://www.googleapis.com/auth/cloud-platform")
    val objects = CloudObjectStore(StorageOptions.getDefaultInstance().service, credentials, env("BUCKET"))
    val processing = ProcessingRepository(database)
    // Cloud Run passes the port in PORT.
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080

    if (worker) {
        val openAi = System.getenv("OPENAI_API_KEY")?.let(::OpenAiClient)
        val processor = VideoProcessor(
            processing, objects, MediaTool(), openAi?.let(::OpenAiTranscriber), openAi?.let(::OpenAiTagger),
            keepLog = System.getenv("KEEP_PROCESSING_LOG") == "true",
        )
        embeddedServer(Netty, port = port) { workerModule(processor, Maintenance(database, objects), MAX_ATTEMPTS) }.start(wait = true)
        return
    }

    val project = env("GOOGLE_CLOUD_PROJECT")
    val insights = System.getenv("OPENAI_API_KEY")?.let(::OpenAiClient)?.let { openAi ->
        Insights(
            processing, SearchRepository(database), VideoRepository(database),
            OpenAiTranscriber(openAi), OpenAiTagger(openAi), OpenAiAnswerer(openAi),
            mapOf("openai" to OpenAiEmbedder(openAi), "google" to VertexEmbedder(project, env("REGION"), credentials)),
            keepLog = System.getenv("KEEP_PROCESSING_LOG") == "true",
        )
    }
    val services = Services(
        accounts = AccountRepository(database, env("REGION")),
        videos = VideoRepository(database),
        tokens = IdentityPlatformTokenVerifier(project, GoogleCertificates()),
        objects = objects,
        queue = CloudTasksQueue(
            CloudTasksClient.create(),
            QueueName.of(project, env("REGION"), env("TASK_QUEUE")),
            workerUrl = env("WORKER_URL"),
            serviceAccount = env("TASK_SERVICE_ACCOUNT"),
        ),
        processing = processing,
        clientEvents = ClientEventRepository(database),
        insights = insights,
    )
    // The admin page exists only if addresses are allowed to use it.
    val adminEmails = System.getenv("ADMIN_EMAILS").orEmpty().split(',').map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }.toSet()
    val admin = if (adminEmails.isEmpty()) {
        null
    } else {
        AdminConfig(
            adminEmails, AdminRepository(database),
            AdminWebConfig(apiKey = env("FIREBASE_WEB_API_KEY"), authDomain = "$project.firebaseapp.com", projectId = project),
        )
    }
    embeddedServer(Netty, port = port) { videoDiaryModule(services, admin) }.start(wait = true)
}
