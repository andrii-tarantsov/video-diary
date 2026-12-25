package dev.videodiary.server

import java.sql.Connection
import java.sql.ResultSet
import java.util.UUID
import javax.sql.DataSource

/** A sign-in confirmed by an identity provider. */
data class Identity(val provider: String, val subject: String, val email: String?, val emailVerified: Boolean = false)

class AccountRepository(private val db: DataSource, private val region: String) {

    /** Returns the account of [identity] and creates it at the first sign-in. */
    fun resolve(identity: Identity): Account = db.transaction { c ->
        find(c, identity) ?: run {
            // Serialises concurrent first requests of the same identity.
            c.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))").use {
                it.setString(1, "${identity.provider}:${identity.subject}")
                it.execute()
            }
            find(c, identity) ?: create(c, identity)
        }
    }

    fun get(id: UUID): Account? = db.transaction { c -> get(c, id) }

    fun update(id: UUID, patch: AccountPatch): Account? = db.transaction { c ->
        c.prepareStatement(
            """
            UPDATE accounts SET
                ai_consent_at = CASE WHEN ? AND NOT ai_processing_enabled THEN now() ELSE ai_consent_at END,
                ai_processing_enabled = coalesce(?, ai_processing_enabled),
                location_precision = coalesce(?, location_precision),
                language_hint = CASE WHEN ?::text IS NULL THEN language_hint ELSE nullif(?, '') END
            WHERE id = ?
            """,
        ).use {
            it.setBoolean(1, patch.aiProcessingEnabled == true)
            it.setObject(2, patch.aiProcessingEnabled, java.sql.Types.BOOLEAN)
            it.setString(3, patch.locationPrecision)
            it.setString(4, patch.languageHint)
            it.setString(5, patch.languageHint)
            it.setObject(6, id)
            it.executeUpdate()
        }
        get(c, id)
    }

    /** The data is removed by [Maintenance]; until then the account cannot be used. */
    fun requestDeletion(id: UUID) = db.transaction { c ->
        c.prepareStatement("UPDATE accounts SET status = 'deletion_pending' WHERE id = ?")
            .use { it.bind(id); it.executeUpdate() }
        Unit
    }

    private fun create(c: Connection, identity: Identity): Account {
        val id = UUID.randomUUID()
        c.prepareStatement("INSERT INTO accounts (id, region) VALUES (?, ?)").use {
            it.setObject(1, id)
            it.setString(2, region)
            it.executeUpdate()
        }
        c.prepareStatement("INSERT INTO identities (provider, subject, account_id, email) VALUES (?, ?, ?, ?)").use {
            it.setString(1, identity.provider)
            it.setString(2, identity.subject)
            it.setObject(3, id)
            it.setString(4, identity.email)
            it.executeUpdate()
        }
        return checkNotNull(get(c, id))
    }

    private fun find(c: Connection, identity: Identity): Account? =
        c.prepareStatement("$SELECT WHERE i.provider = ? AND i.subject = ?").use {
            it.setString(1, identity.provider)
            it.setString(2, identity.subject)
            it.executeQuery().use { rs -> if (rs.next()) rs.toAccount() else null }
        }

    private fun get(c: Connection, id: UUID): Account? =
        c.prepareStatement("$SELECT WHERE a.id = ? ORDER BY i.provider, i.subject LIMIT 1").use {
            it.setObject(1, id)
            it.executeQuery().use { rs -> if (rs.next()) rs.toAccount() else null }
        }

    private fun ResultSet.toAccount() = Account(
        id = getObject("id", UUID::class.java),
        status = getString("status"),
        aiProcessingEnabled = getBoolean("ai_processing_enabled"),
        locationPrecision = getString("location_precision"),
        languageHint = getString("language_hint"),
        email = getString("email"),
        features = (getArray("features").array as Array<*>).map { it as String },
    )

    private companion object {
        val SELECT = "SELECT a.*, i.email, ARRAY(SELECT f.key FROM features f WHERE " +
            Entitlements.condition("a.id", "f.key") + " ORDER BY f.key) AS features " +
            "FROM accounts a JOIN identities i ON i.account_id = a.id"
    }
}
