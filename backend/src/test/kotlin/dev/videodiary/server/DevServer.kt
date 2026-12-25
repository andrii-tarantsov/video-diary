package dev.videodiary.server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.partialcontent.PartialContent
import io.ktor.server.request.receiveStream
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.sql.DriverManager
import java.time.Duration
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The real API with local replacements of the cloud services: a folder instead of Cloud Storage, a thread instead of
 * Cloud Tasks, tokens of the form "user-<name>" instead of Identity Platform. It is part of the test sources, so it is
 * not in the server image. The AI provider is called only if OPENAI_API_KEY is set; otherwise its answers are fixed.
 */
fun main() {
    val url = System.getenv("TEST_DB_URL") ?: "jdbc:postgresql://127.0.0.1:55432/videodiary_test"
    DriverManager.getConnection(url, "test", "test").use { c ->
        c.createStatement().use { it.execute("CREATE SCHEMA IF NOT EXISTS dev") }
    }
    val db = openDatabase(DatabaseConfig("$url?currentSchema=dev", "test", "test")).also(::migrateDatabase)
    // 10.0.2.2 is this computer as seen from the Android emulator.
    val baseUrl = System.getenv("DEV_BASE_URL") ?: "http://10.0.2.2:8080"
    val root = Path.of(System.getenv("DEV_STORAGE") ?: "build/dev-storage").toAbsolutePath()
    val store = FolderObjectStore(root) { "$baseUrl/dev/objects/$it" }

    val openAi = System.getenv("OPENAI_API_KEY")?.let(::OpenAiClient)
    val processing = ProcessingRepository(db)
    val processor = VideoProcessor(
        processing, FolderObjectStore(root) { root.resolve(it).toString() }, MediaTool(),
        openAi?.let(::OpenAiTranscriber)
            ?: Transcriber { TranscriptText("This is a fixed transcript of the dev server.", "en", "dev", "dev") },
        openAi?.let(::OpenAiTagger) ?: Tagger { _, _, _ -> Analysis(listOf(SuggestedTag("auto tag", 0.9f)), "good", "Fixed reason of the dev server.") },
        keepLog = true,
    )
    val insights = Insights(
        processing, SearchRepository(db), VideoRepository(db),
        openAi?.let(::OpenAiTranscriber)
            ?: Transcriber { TranscriptText("This is a fixed transcript of the dev server.", "en", "dev", "dev") },
        openAi?.let(::OpenAiTagger) ?: object : Tagger {
            override val model = "dev"
            override fun suggest(text: String, placeName: String?, existing: List<String>) =
                Analysis(listOf(SuggestedTag("quick tag", 0.9f)), "good", "Fixed reason of the dev server.")
        },
        openAi?.let(::OpenAiAnswerer) ?: Answerer { _, passages -> Answer(true, "Fixed answer: ${passages.first().text}", listOf(1)) },
        mapOf(
            "openai" to (openAi?.let(::OpenAiEmbedder) ?: object : Embedder {
                override val model = "dev"
                override fun documents(texts: List<String>) = texts.map { floatArrayOf(1f, 0f) }
                override fun query(text: String) = floatArrayOf(1f, 0f)
            }),
        ),
        keepLog = true,
    )
    val worker = Executors.newSingleThreadExecutor()
    val maintenance = Maintenance(db, store)
    Executors.newSingleThreadScheduledExecutor().scheduleWithFixedDelay({ maintenance.run() }, 2, 2, TimeUnit.SECONDS)
    val services = Services(
        AccountRepository(db, "dev"), VideoRepository(db),
        { token -> token.takeIf { it.startsWith("user-") }?.let { Identity("dev", it, "$it@example.com", emailVerified = true) } },
        store, { account, video -> worker.execute { processor.process(account, video, lastAttempt = true) } }, processing,
        ClientEventRepository(db), insights,
    )
    embeddedServer(Netty, port = 8080) {
        // Any "user-<name>" of this list opens the admin page with that token.
        val admins = setOf("user-emulator@example.com", "user-admin@example.com")
        videoDiaryModule(services, AdminConfig(admins, AdminRepository(db), AdminWebConfig(devLogin = true)))
        install(PartialContent)
        routing {
            get("/dev/objects/{key...}") { call.respondFile(store.path(call.key()).toFile()) }
            put("/dev/upload/{key...}") { call.receiveChunk(store.path(call.key())) }
        }
    }.start(wait = true)
}

private fun RoutingCall.key(): String =
    parameters.getAll("key").orEmpty().joinToString("/").also { require(".." !in it) }

/** The part of the Cloud Storage resumable upload protocol that the app uses. */
private suspend fun RoutingCall.receiveChunk(file: Path) {
    val range = checkNotNull(request.headers[HttpHeaders.ContentRange]).removePrefix("bytes ")
    val total = range.substringAfter('/').toLong()
    val stored = withContext(Dispatchers.IO) {
        Files.createDirectories(file.parent)
        RandomAccessFile(file.toFile(), "rw").use { output ->
            if (!range.startsWith("*")) {
                val from = range.substringBefore('-').toLong()
                check(from <= output.length()) { "Gap in the upload" }
                output.seek(from)
                receiveStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    generateSequence { input.read(buffer).takeIf { it >= 0 } }.forEach { output.write(buffer, 0, it) }
                }
            }
            output.length()
        }
    }
    if (stored == total) {
        respond(HttpStatusCode.OK)
    } else {
        if (stored > 0) response.header(HttpHeaders.Range, "bytes=0-${stored - 1}")
        respond(HttpStatusCode.PermanentRedirect)
    }
}

/** Objects as files. [url] gives the address under which an object is read. */
class FolderObjectStore(private val root: Path, private val url: (String) -> String) : ObjectStore {
    fun path(key: String): Path = root.resolve(key)

    override fun startUpload(key: String, contentType: String, sizeBytes: Long) =
        url(key).replace("/dev/objects/", "/dev/upload/")

    override fun stat(key: String): StoredObject? {
        val file = path(key).takeIf(Files::exists) ?: return null
        val crc = CRC32C().apply { update(Files.readAllBytes(file)) }.value.toInt()
        val encoded = Base64.getEncoder().encodeToString(ByteBuffer.allocate(4).putInt(crc).array())
        return StoredObject(Files.size(file), encoded)
    }

    override fun signedUrl(key: String, validFor: Duration) = url(key)

    override fun download(key: String, target: Path) {
        Files.copy(path(key), target)
    }

    override fun upload(key: String, contentType: String, source: Path) {
        Files.createDirectories(path(key).parent)
        Files.copy(source, path(key), StandardCopyOption.REPLACE_EXISTING)
    }

    override fun deletePrefix(prefix: String) {
        path(prefix).toFile().deleteRecursively()
    }
}
