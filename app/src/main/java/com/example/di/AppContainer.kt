package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.core.database.AppDatabase
import com.example.core.network.HttpClientProvider
import com.example.core.network.NetworkMonitor
import com.example.core.storage.StorageManager
import com.example.data.repository.DataStoreSettingsRepository
import com.example.data.repository.RoomDownloadRepository
import com.example.domain.repository.DownloadRepository
import com.example.domain.repository.SettingsRepository
import com.example.downloadengine.DownloadEngine
import com.example.downloadengine.DownloadNotificationManager
import com.example.mediaprocessing.MediaExtractorEngine
import com.example.mediaprocessing.NativeMediaProcessor

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            AppDatabase::class.java,
            "media_downloader.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    val storageManager: StorageManager by lazy {
        StorageManager(appContext)
    }

    val networkMonitor: NetworkMonitor by lazy {
        NetworkMonitor(appContext)
    }

    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(appContext)
    }

    val downloadRepository: DownloadRepository by lazy {
        RoomDownloadRepository(database.downloadDao())
    }

    val mediaExtractorEngine: MediaExtractorEngine by lazy {
        MediaExtractorEngine(HttpClientProvider.client)
    }

    val nativeMediaProcessor: NativeMediaProcessor by lazy {
        NativeMediaProcessor(appContext, storageManager)
    }

    val notificationManager: DownloadNotificationManager by lazy {
        DownloadNotificationManager(appContext)
    }

    val downloadEngine: DownloadEngine by lazy {
        DownloadEngine(
            context = appContext,
            httpClient = HttpClientProvider.client,
            downloadRepository = downloadRepository,
            settingsRepository = settingsRepository,
            storageManager = storageManager,
            networkMonitor = networkMonitor,
            extractorEngine = mediaExtractorEngine,
            notificationManager = notificationManager
        )
    }
}
