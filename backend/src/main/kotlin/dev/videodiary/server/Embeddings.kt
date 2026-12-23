package dev.videodiary.server

import com.google.auth.oauth2.GoogleCredentials
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Turns texts into vectors that are close when the meanings are close. */
interface Embedder {
    val model: String
    fun documents(texts: List<String>): List<FloatArray>
    fun query(text: String): FloatArray
}

private fun JsonObject.floats(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.float }.toFloatArray()

/** https://developers.openai.com/api/docs/guides/embeddings */
class OpenAiEmbedder(private val client: OpenAiClient) : Embedder {
    override val model = "text-embedding-3-small"

    override fun documents(texts: List<String>): List<FloatArray> = texts.chunked(100).flatMap { batch ->
        val request = buildJsonObject {
            put("model", model)
            putJsonArray("input") { batch.forEach { add(it) } }
        }
        val response = client.post(
            "/embeddings", "application/json", HttpRequest.BodyPublishers.ofString(request.toString()),
        )
        response.getValue("data").jsonArray.map { it.jsonObject.floats("embedding") }
    }

    override fun query(text: String) = documents(listOf(text)).single()
}

/** https://cloud.google.com/vertex-ai/generative-ai/docs/embeddings/get-text-embeddings */
class VertexEmbedder(
    project: String,
    region: String,
    private val credentials: GoogleCredentials,
    private val http: HttpClient = HttpClient.newHttpClient(),
) : Embedder {
    override val model = "gemini-embedding-001"
    private val url = URI.create(
        "https://$region-aiplatform.googleapis.com/v1/projects/$project/locations/$region/publishers/google/models/" +
            "$model:predict",
    )

    // This model takes one text per request.
    override fun documents(texts: List<String>) = texts.map { embed(it, "RETRIEVAL_DOCUMENT") }

    override fun query(text: String) = embed(text, "RETRIEVAL_QUERY")

    private fun embed(text: String, task: String): FloatArray {
        credentials.refreshIfExpired()
        val body = buildJsonObject {
            putJsonArray("instances") {
                addJsonObject {
                    put("content", text)
                    put("task_type", task)
                }
            }
            putJsonObject("parameters") { put("outputDimensionality", 768) }
        }
        val request = HttpRequest.newBuilder(url)
            .header("Authorization", "Bearer ${checkNotNull(credentials.accessToken).tokenValue}")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "Vertex AI returned ${response.statusCode()} for embeddings" }
        return Json.parseToJsonElement(response.body()).jsonObject.getValue("predictions").jsonArray[0].jsonObject
            .getValue("embeddings").jsonObject.floats("values")
    }
}
