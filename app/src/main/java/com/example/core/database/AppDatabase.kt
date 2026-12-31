package com.example.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val url: String,
    val fileName: String,
    val filePath: String? = null,
    val contentUri: String? = null,
    val mimeType: String = "application/octet-stream",
    val categoryName: String = "OTHER",
    val thumbnailUrl: String? = null,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val statusName: String = "QUEUED",
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val errorTypeName: String? = null,
    val errorDetail: String? = null,
    val supportsRange: Boolean = false,
    val isSegmented: Boolean = false,
    val segmentCount: Int = 1,
    val isHls: Boolean = false,
    val etag: String? = null,
    val lastModified: String? = null
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE statusName = 'COMPLETED' ORDER BY completedAt DESC, createdAt DESC")
    fun observeCompleted(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query(
        """
        UPDATE downloads 
        SET downloadedBytes = :downloadedBytes, 
            totalBytes = :totalBytes, 
            statusName = :statusName, 
            isSegmented = :isSegmented, 
            segmentCount = :segmentCount 
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        statusName: String,
        isSegmented: Boolean,
        segmentCount: Int
    )

    @Query(
        """
        UPDATE downloads 
        SET statusName = :statusName, 
            errorTypeName = :errorTypeName, 
            errorDetail = :errorDetail, 
            completedAt = COALESCE(:completedAt, completedAt),
            filePath = COALESCE(:filePath, filePath),
            contentUri = COALESCE(:contentUri, contentUri)
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: String,
        statusName: String,
        errorTypeName: String?,
        errorDetail: String?,
        completedAt: Long?,
        filePath: String?,
        contentUri: String?
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE statusName = 'COMPLETED'")
    suspend fun clearCompleted()
}

@Database(entities = [DownloadEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
}
