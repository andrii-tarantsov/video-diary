package dev.videodiary.server

import java.nio.file.Path
import java.sql.DriverManager
import java.time.Duration
import java.util.UUID
import javax.sql.DataSource

/** PostgreSQL for tests. See README.md for the local container; CI provides a service container. */
object TestDatabase {
    private val url = System.getenv("TEST_DB_URL") ?: "jdbc:postgresql://127.0.0.1:55432/videodiary_test"

    /** Test processes run in parallel, so each one has its own schema. */
    private val schema = "test_" + (System.getProperty("org.gradle.test.worker") ?: "local")

    val dataSource: DataSource by lazy {
        DriverManager.getConnection(url, "test", "test").use { c ->
            c.createStatement().use { it.execute("DROP SCHEMA IF EXISTS $schema CASCADE; CREATE SCHEMA $schema") }
        }
        openDatabase(DatabaseConfig("$url?currentSchema=$schema", "test", "test", maxPoolSize = 3))
            .also(::migrateDatabase)
    }

    fun clean() {
        dataSource.transaction { c -> c.createStatement().use { it.execute("TRUNCATE accounts CASCADE") } }
    }
}

class FakeObjectStore : ObjectStore {
    val objects = mutableMapOf<String, StoredObject>()

    override fun startUpload(key: String, contentType: String, sizeBytes: Long) = "https://upload.test/$key"
    override fun stat(key: String) = objects[key]
    override fun signedUrl(key: String, validFor: Duration) = "https://signed.test/$key"
    override fun download(key: String, target: Path) = error("not used")
    override fun upload(key: String, contentType: String, source: Path) = error("not used")
    override fun deletePrefix(prefix: String) {
        objects.keys.removeIf { it.startsWith(prefix) }
    }
}

class RecordingQueue : ProcessingQueue {
    val videos = mutableListOf<UUID>()
    override fun enqueue(account: UUID, video: UUID) {
        videos += video
    }
}
