package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val virtualPath: String,
    val title: String,
    val volumeId: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_archives")
data class RecentArchiveEntity(
    @PrimaryKey val virtualPath: String,
    val name: String,
    val format: String,
    val openedAt: Long = System.currentTimeMillis()
)

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY addedAt ASC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE virtualPath = :virtualPath")
    suspend fun deleteByPath(virtualPath: String)

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun count(): Int
}

@Dao
interface RecentArchiveDao {
    @Query("SELECT * FROM recent_archives ORDER BY openedAt DESC LIMIT 10")
    fun observeRecent(): Flow<List<RecentArchiveEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun record(entry: RecentArchiveEntity)
}

@Database(
    entities = [BookmarkEntity::class, RecentArchiveEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PackRightDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun recentArchiveDao(): RecentArchiveDao

    companion object {
        @Volatile
        private var INSTANCE: PackRightDatabase? = null

        fun getInstance(context: Context): PackRightDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PackRightDatabase::class.java,
                    "packright.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
