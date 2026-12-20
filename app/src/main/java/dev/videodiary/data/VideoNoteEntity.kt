package dev.videodiary.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "video_notes")
data class VideoNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val filePath: String,
    val createdAt: Long,
    val durationMs: Long,
    /** Теги, склеенные через разделитель (см. util/Tags). */
    val tags: String,
    /** Id записи на сервере. Пока всегда null — задел под синхронизацию. */
    val remoteId: String? = null,
)

@Dao
interface VideoNoteDao {

    @Query("SELECT * FROM video_notes ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VideoNoteEntity>>

    @Insert
    suspend fun insert(entity: VideoNoteEntity): Long

    @Update
    suspend fun update(entity: VideoNoteEntity)

    @Delete
    suspend fun delete(entity: VideoNoteEntity)
}

@Database(entities = [VideoNoteEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun videoNoteDao(): VideoNoteDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "video_diary.db").build()
    }
}
