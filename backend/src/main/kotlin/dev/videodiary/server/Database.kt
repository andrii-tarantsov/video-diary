package dev.videodiary.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.sql.Connection
import javax.sql.DataSource
import org.flywaydb.core.Flyway

/** Connection settings. With [cloudSqlInstance] the Cloud SQL Java Connector opens the connection. */
data class DatabaseConfig(
    val jdbcUrl: String,
    val user: String,
    val password: String,
    val cloudSqlInstance: String? = null,
    val maxPoolSize: Int = 5,
)

fun openDatabase(config: DatabaseConfig): HikariDataSource {
    val hikari = HikariConfig().apply {
        jdbcUrl = config.jdbcUrl
        username = config.user
        password = config.password
        maximumPoolSize = config.maxPoolSize
        if (config.cloudSqlInstance != null) {
            addDataSourceProperty("socketFactory", "com.google.cloud.sql.postgres.SocketFactory")
            addDataSourceProperty("cloudSqlInstance", config.cloudSqlInstance)
            // Recommended by Google for serverless environments.
            addDataSourceProperty("cloudSqlRefreshStrategy", "lazy")
        }
    }
    return HikariDataSource(hikari)
}

/** Applies the scripts in resources/db/migration that have not been applied yet. */
fun migrateDatabase(dataSource: DataSource) {
    Flyway.configure().dataSource(dataSource).load().migrate()
}

/** Runs [block] in one transaction: commit on success, rollback on any exception. */
fun <T> DataSource.transaction(block: (Connection) -> T): T = connection.use { connection ->
    connection.autoCommit = false
    try {
        val result = block(connection)
        connection.commit()
        result
    } catch (e: Throwable) {
        connection.rollback()
        throw e
    }
}
