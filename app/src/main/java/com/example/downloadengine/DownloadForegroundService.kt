package com.example.downloadengine

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.MediaDownloaderApp
import com.example.domain.model.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var currentLanguage: AppLanguage = AppLanguage.PERSIAN

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as? MediaDownloaderApp ?: return
        val container = app.container

        serviceScope.launch {
            container.settingsRepository.settings.collectLatest { settings ->
                currentLanguage = settings.language
            }
        }

        val initialNotification = container.notificationManager.buildSummaryNotification(
            emptyList(),
            currentLanguage
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    DownloadNotificationManager.FOREGROUND_NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(
                    DownloadNotificationManager.FOREGROUND_NOTIFICATION_ID,
                    initialNotification
                )
            }
        }

        observerJob = serviceScope.launch {
            container.downloadEngine.activeItems.collectLatest { active ->
                if (active.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    container.notificationManager.updateForegroundNotification(active, currentLanguage)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? MediaDownloaderApp ?: return START_NOT_STICKY
        val engine = app.container.downloadEngine
        val id = intent?.getStringExtra(DownloadNotificationManager.EXTRA_DOWNLOAD_ID)

        when (intent?.action) {
            DownloadNotificationManager.ACTION_PAUSE -> {
                if (!id.isNullOrBlank()) serviceScope.launch { engine.pause(id) }
            }
            DownloadNotificationManager.ACTION_RESUME -> {
                if (!id.isNullOrBlank()) serviceScope.launch { engine.resume(id) }
            }
            DownloadNotificationManager.ACTION_CANCEL -> {
                if (!id.isNullOrBlank()) serviceScope.launch { engine.cancel(id) }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun ensureRunning(context: Context) {
            runCatching {
                val intent = Intent(context, DownloadForegroundService::class.java)
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
