package dev.videodiary.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "video_notes")
data class VideoNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val filePath: String,
    val createdAt: Long,
    val durationMs: Long,
    /** Tags joined by a separator (see util/Tags). */
    val tags: String,
    /** Note id on the server (equal to uuid). Null until the server has a record of the note. */
    val remoteId: String? = null,
    /** Globally unique id, assigned on the device. */
    @ColumnInfo(defaultValue = "''") val uuid: String,
    /** Last local change, used to resolve sync conflicts. */
    @ColumnInfo(defaultValue = "0") val updatedAt: Long,
    /** Set when the note is deleted, so the deletion can be synced later. */
    val deletedAt: Long? = null,
    /** Video size as displayed (rotation applied). 0 means unknown. */
    @ColumnInfo(defaultValue = "0") val width: Int = 0,
    @ColumnInfo(defaultValue = "0") val height: Int = 0,
    /** Version of the server record that was applied last. */
    @ColumnInfo(defaultValue = "0") val remoteVersion: Int = 0,
    /** Tags as the server knows them. A difference from [tags] is a local change to be sent. */
    @ColumnInfo(defaultValue = "''") val syncedTags: String = "",
    /** Address of the open upload session, kept so that an interrupted upload continues. */
    val uploadUrl: String? = null,
    /** True when the server has the video file. */
    @ColumnInfo(defaultValue = "0") val uploaded: Boolean = false,
    /** Processing status and transcript status reported by the server. */
    val remoteStatus: String? = null,
    val transcriptStatus: String? = null,
    /** Why the server did not accept the note; null if there was no error. */
    val syncError: String? = null,
    /** The mood found by the model and the one chosen by the user; the user's one is shown. */
    val moodModel: String? = null,
    val moodUser: String? = null,
    /** Why the model suggested [moodModel]. */
    val moodReason: String? = null,
    /** The user's mood as the server knows it. A difference from [moodUser] is a local change to be sent. */
    val syncedMoodUser: String? = null,
    /** Where the note was recorded, see [dev.videodiary.domain.GeoPoint]. */
    val lat: Double? = null,
    val lon: Double? = null,
    @ColumnInfo(defaultValue = "0") val locationExact: Boolean = false,
    val placeName: String? = null,
    /** False while the server does not have the location of this row. */
    @ColumnInfo(defaultValue = "0") val locationSent: Boolean = false,
)

@Dao
interface VideoNoteDao {

    @Query("SELECT * FROM video_notes WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VideoNoteEntity>>

    @Insert
    suspend fun insert(entity: VideoNoteEntity): Long

    // Targeted updates, so that columns unknown to the UI (e.g. remoteId) are never overwritten.
    @Query("SELECT * FROM video_notes WHERE id = :id AND deletedAt IS NULL")
    suspend fun note(id: Long): VideoNoteEntity?

    @Query("UPDATE video_notes SET tags = :tags, updatedAt = :now WHERE id = :id")
    suspend fun updateTags(id: Long, tags: String, now: Long)

    @Query("UPDATE video_notes SET moodUser = :mood, updatedAt = :now WHERE id = :id")
    suspend fun updateMood(id: Long, mood: String?, now: Long)

    @Query(
        "UPDATE video_notes SET lat = :lat, lon = :lon, locationExact = :exact, placeName = :placeName, " +
            "locationSent = 0, updatedAt = :now WHERE id = :id",
    )
    suspend fun setLocation(id: Long, lat: Double, lon: Double, exact: Boolean, placeName: String?, now: Long)

    @Query("UPDATE video_notes SET deletedAt = :now, updatedAt = :now WHERE id = :id")
    suspend fun markDeleted(id: Long, now: Long)
}

/** Queries of the sync engine. Updates are targeted, so that a concurrent change by the user is not lost. */
@Dao
interface SyncDao {

    @Query("SELECT * FROM video_notes WHERE deletedAt IS NOT NULL")
    suspend fun deleted(): List<VideoNoteEntity>

    @Query(
        "SELECT * FROM video_notes WHERE deletedAt IS NULL AND (remoteId IS NULL OR uploaded = 0 OR tags != syncedTags " +
            "OR IFNULL(moodUser, '') != IFNULL(syncedMoodUser, '') OR (lat IS NOT NULL AND locationSent = 0)) " +
            "ORDER BY createdAt",
    )
    suspend fun unsynced(): List<VideoNoteEntity>

    @Query("SELECT * FROM video_notes WHERE id = :id AND deletedAt IS NULL")
    suspend fun byId(id: Long): VideoNoteEntity?

    @Query("SELECT * FROM video_notes WHERE uuid = :uuid")
    suspend fun find(uuid: String): VideoNoteEntity?

    @Insert
    suspend fun insert(entity: VideoNoteEntity): Long

    @Query("DELETE FROM video_notes WHERE id = :id")
    suspend fun remove(id: Long)

    /** Stores the state of the server record. Does nothing and returns 0 if the user has changed the tags meanwhile. */
    @Query(
        "UPDATE video_notes SET remoteId = uuid, remoteVersion = :version, remoteStatus = :status, " +
            "transcriptStatus = :transcriptStatus, tags = :tags, syncedTags = :syncedTags, syncError = NULL, " +
            // A mood that was changed here and not sent yet stays.
            "moodModel = :moodModel, moodReason = :moodReason, syncedMoodUser = :remoteMoodUser, moodUser = CASE " +
            "WHEN IFNULL(moodUser, '') = IFNULL(syncedMoodUser, '') THEN :remoteMoodUser ELSE moodUser END " +
            "WHERE id = :id AND tags = :expectedTags",
    )
    suspend fun applyRemote(
        id: Long,
        version: Int,
        status: String,
        transcriptStatus: String,
        tags: String,
        syncedTags: String,
        expectedTags: String,
        moodModel: String?,
        remoteMoodUser: String?,
        moodReason: String?,
    ): Int

    /** Marks the location as sent, unless it has changed since it was read. */
    @Query("UPDATE video_notes SET locationSent = 1 WHERE id = :id AND lat = :lat AND lon = :lon AND placeName IS :placeName")
    suspend fun setLocationSent(id: Long, lat: Double, lon: Double, placeName: String?)

    /** The location known to the server, for a note that has none here. */
    @Query(
        "UPDATE video_notes SET lat = :lat, lon = :lon, locationExact = :exact, placeName = :placeName, " +
            "locationSent = 1 WHERE id = :id AND lat IS NULL",
    )
    suspend fun adoptLocation(id: Long, lat: Double, lon: Double, exact: Boolean, placeName: String?)

    @Query("UPDATE video_notes SET uploadUrl = :url WHERE id = :id")
    suspend fun setUploadUrl(id: Long, url: String?)

    @Query("UPDATE video_notes SET uploaded = 1, uploadUrl = NULL WHERE id = :id")
    suspend fun setUploaded(id: Long)

    /** Forgets the server: notes with a file on this phone become local notes again. */
    @Query(
        "UPDATE video_notes SET remoteId = NULL, remoteVersion = 0, syncedTags = '', uploadUrl = NULL, uploaded = 0, " +
            "remoteStatus = NULL, transcriptStatus = NULL, syncError = NULL, moodModel = NULL, syncedMoodUser = NULL, " +
            "locationSent = 0",
    )
    suspend fun resetAll()

    /** Notes whose processed video is on the server and also on this phone. */
    @Query(
        "SELECT * FROM video_notes WHERE deletedAt IS NULL AND uploaded = 1 AND remoteStatus = 'ready' " +
            "AND filePath != ''",
    )
    suspend fun withServerCopy(): List<VideoNoteEntity>

    @Query("UPDATE video_notes SET filePath = '' WHERE id = :id")
    suspend fun forgetFile(id: Long)

    /** Notes that exist on the server only, and markers of deletions. */
    @Query("DELETE FROM video_notes WHERE filePath = '' OR deletedAt IS NOT NULL")
    suspend fun removeWithoutFile()

    @Query("UPDATE video_notes SET syncError = :error WHERE id = :id")
    suspend fun setError(id: Long, error: String)
}

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE video_notes ADD COLUMN uuid TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN deletedAt INTEGER")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN width INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN height INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE video_notes SET uuid = lower(hex(randomblob(16))), updatedAt = createdAt")
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE video_notes ADD COLUMN remoteVersion INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN syncedTags TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN uploadUrl TEXT")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN uploaded INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN remoteStatus TEXT")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN transcriptStatus TEXT")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN syncError TEXT")
        // Migration 1 to 2 wrote ids without hyphens; the server accepts the standard UUID form only.
        db.execSQL(
            "UPDATE video_notes SET uuid = substr(uuid, 1, 8) || '-' || substr(uuid, 9, 4) || '-' || " +
                "substr(uuid, 13, 4) || '-' || substr(uuid, 17, 4) || '-' || substr(uuid, 21) WHERE length(uuid) = 32",
        )
    }
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE video_notes ADD COLUMN moodModel TEXT")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN moodUser TEXT")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN syncedMoodUser TEXT")
    }
}

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE video_notes ADD COLUMN lat REAL")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN lon REAL")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN locationExact INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN placeName TEXT")
        db.execSQL("ALTER TABLE video_notes ADD COLUMN locationSent INTEGER NOT NULL DEFAULT 0")
    }
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE video_notes ADD COLUMN moodReason TEXT")
    }
}

@Database(entities = [VideoNoteEntity::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun videoNoteDao(): VideoNoteDao
    abstract fun syncDao(): SyncDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "video_diary.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
    }
}
