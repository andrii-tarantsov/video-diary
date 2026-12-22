package dev.videodiary.server

import com.google.cloud.tasks.v2.CloudTasksClient
import com.google.cloud.tasks.v2.HttpMethod
import com.google.cloud.tasks.v2.HttpRequest
import com.google.cloud.tasks.v2.OidcToken
import com.google.cloud.tasks.v2.QueueName
import com.google.cloud.tasks.v2.Task
import com.google.protobuf.ByteString
import com.google.protobuf.Duration
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ProcessVideoTask(
    @SerialName("account_id") val accountId: String,
    @SerialName("video_id") val videoId: String,
)

/**
 * The worker service. It does not check the caller itself: the Cloud Run service must require authentication,
 * so that Cloud Run admits only the service account of the task queue.
 */
fun Application.workerModule(processor: VideoProcessor, maintenance: Maintenance, maxAttempts: Int) {
    install(ContentNegotiation) { json() }
    routing {
        get("/health") { call.respondText("ok") }
        // Called once a day by Cloud Scheduler.
        post("/internal/maintenance") {
            withContext(Dispatchers.IO) { maintenance.run() }
            call.respond(HttpStatusCode.NoContent)
        }
        // Any exception becomes a 500 response, after which Cloud Tasks repeats the task.
        post("/internal/process-video") {
            val task = call.receive<ProcessVideoTask>()
            val retries = call.request.headers["X-CloudTasks-TaskRetryCount"]?.toIntOrNull() ?: 0
            withContext(Dispatchers.IO) {
                processor.process(
                    UUID.fromString(task.accountId), UUID.fromString(task.videoId), retries + 1 >= maxAttempts,
                )
            }
            call.respond(HttpStatusCode.NoContent)
        }
    }
}

/** https://docs.cloud.google.com/tasks/docs/creating-http-target-tasks */
class CloudTasksQueue(
    private val client: CloudTasksClient,
    private val queue: QueueName,
    private val workerUrl: String,
    private val serviceAccount: String,
) : ProcessingQueue {

    override fun enqueue(account: UUID, video: UUID) {
        val body = Json.encodeToString(ProcessVideoTask(account.toString(), video.toString()))
        val request = HttpRequest.newBuilder()
            .setHttpMethod(HttpMethod.POST)
            .setUrl("$workerUrl/internal/process-video")
            .putHeaders("Content-Type", "application/json")
            .setBody(ByteString.copyFromUtf8(body))
            .setOidcToken(OidcToken.newBuilder().setServiceAccountEmail(serviceAccount).setAudience(workerUrl))
        // 30 minutes is the maximum for HTTP targets.
        val task = Task.newBuilder().setHttpRequest(request)
            .setDispatchDeadline(Duration.newBuilder().setSeconds(30 * 60))
            .build()
        client.createTask(queue, task)
    }
}
