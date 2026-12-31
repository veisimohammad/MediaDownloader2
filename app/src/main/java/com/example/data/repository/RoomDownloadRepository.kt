package com.example.data.repository

import com.example.core.database.DownloadDao
import com.example.core.database.DownloadEntity
import com.example.domain.model.DownloadErrorType
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.MediaCategory
import com.example.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomDownloadRepository(
    private val dao: DownloadDao
) : DownloadRepository {

    override fun observeAllDownloads(): Flow<List<DownloadItem>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeCompletedDownloads(): Flow<List<DownloadItem>> =
        dao.observeCompleted().map { list -> list.map { it.toDomain() } }

    override suspend fun getDownloadById(id: String): DownloadItem? =
        dao.getById(id)?.toDomain()

    override suspend fun getAllDownloadsOnce(): List<DownloadItem> =
        dao.getAllOnce().map { it.toDomain() }

    override suspend fun upsert(item: DownloadItem) {
        dao.upsert(item.toEntity())
    }

    override suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        status: DownloadStatus,
        isSegmented: Boolean,
        segmentCount: Int
    ) {
        dao.updateProgress(
            id = id,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            statusName = status.name,
            isSegmented = isSegmented,
            segmentCount = segmentCount
        )
    }

    override suspend fun updateStatus(
        id: String,
        status: DownloadStatus,
        errorType: DownloadErrorType?,
        errorDetail: String?,
        completedAt: Long?,
        filePath: String?,
        contentUri: String?
    ) {
        dao.updateStatus(
            id = id,
            statusName = status.name,
            errorTypeName = errorType?.name,
            errorDetail = errorDetail,
            completedAt = completedAt,
            filePath = filePath,
            contentUri = contentUri
        )
    }

    override suspend fun deleteById(id: String) {
        dao.deleteById(id)
    }

    override suspend fun clearHistory() {
        dao.clearCompleted()
    }

    private fun DownloadEntity.toDomain(): DownloadItem = DownloadItem(
        id = id,
        url = url,
        fileName = fileName,
        filePath = filePath,
        contentUri = contentUri,
        mimeType = mimeType,
        category = runCatching { MediaCategory.valueOf(categoryName) }.getOrDefault(MediaCategory.OTHER),
        thumbnailUrl = thumbnailUrl,
        totalBytes = totalBytes,
        downloadedBytes = downloadedBytes,
        status = runCatching { DownloadStatus.valueOf(statusName) }.getOrDefault(DownloadStatus.FAILED),
        createdAt = createdAt,
        completedAt = completedAt,
        errorType = errorTypeName?.let { name -> runCatching { DownloadErrorType.valueOf(name) }.getOrNull() },
        errorDetail = errorDetail,
        supportsRange = supportsRange,
        isSegmented = isSegmented,
        segmentCount = segmentCount,
        isHls = isHls,
        etag = etag,
        lastModified = lastModified
    )

    private fun DownloadItem.toEntity(): DownloadEntity = DownloadEntity(
        id = id,
        url = url,
        fileName = fileName,
        filePath = filePath,
        contentUri = contentUri,
        mimeType = mimeType,
        categoryName = category.name,
        thumbnailUrl = thumbnailUrl,
        totalBytes = totalBytes,
        downloadedBytes = downloadedBytes,
        statusName = status.name,
        createdAt = createdAt,
        completedAt = completedAt,
        errorTypeName = errorType?.name,
        errorDetail = errorDetail,
        supportsRange = supportsRange,
        isSegmented = isSegmented,
        segmentCount = segmentCount,
        isHls = isHls,
        etag = etag,
        lastModified = lastModified
    )
}
