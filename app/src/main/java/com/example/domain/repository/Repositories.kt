package com.example.domain.repository

import com.example.domain.model.AppSettings
import com.example.domain.model.DownloadErrorType
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface DownloadRepository {
    fun observeAllDownloads(): Flow<List<DownloadItem>>
    fun observeCompletedDownloads(): Flow<List<DownloadItem>>
    suspend fun getDownloadById(id: String): DownloadItem?
    suspend fun getAllDownloadsOnce(): List<DownloadItem>
    suspend fun upsert(item: DownloadItem)
    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        status: DownloadStatus,
        isSegmented: Boolean,
        segmentCount: Int
    )
    suspend fun updateStatus(
        id: String,
        status: DownloadStatus,
        errorType: DownloadErrorType? = null,
        errorDetail: String? = null,
        completedAt: Long? = null,
        filePath: String? = null,
        contentUri: String? = null
    )
    suspend fun deleteById(id: String)
    suspend fun clearHistory()
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setMaxConcurrentDownloads(limit: Int)
    suspend fun setSegmentCount(count: Int)
    suspend fun setNotificationsEnabled(enabled: Boolean)
    suspend fun setWifiOnlyDownloads(wifiOnly: Boolean)
    suspend fun setAutoRetryCount(retries: Int)
    suspend fun setCustomDirectory(treeUri: String?, displayName: String?)
}
