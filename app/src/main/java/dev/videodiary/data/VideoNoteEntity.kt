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
    /** Note id on the server. Null until the note is synced. */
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
)

@Dao
interface VideoNoteDao {

    @Query("SELECT * FROM video_notes WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VideoNoteEntity>>

    @Insert
    suspend fun insert(entity: VideoNoteEntity): Long

    // Targeted updates, so that columns unknown to the UI (e.g. remoteId) are never overwritten.
    @Query("UPDATE video_notes SET tags = :tags, updatedAt = :now WHERE id = :id")
    suspend fun updateTags(id: Long, tags: String, now: Long)

    @Query("UPDATE video_notes SET deletedAt = :now, updatedAt = :now WHERE id = :id")
    suspend fun markDeleted(id: Long, now: Long)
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

@Database(entities = [VideoNoteEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun videoNoteDao(): VideoNoteDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "video_diary.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
