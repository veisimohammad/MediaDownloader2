package com.example.downloadengine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.common.AppStrings
import com.example.core.common.Formatters
import com.example.domain.model.AppLanguage
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus

class DownloadNotificationManager(private val context: Context) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        const val CHANNEL_ID = "media_downloads_channel"
        const val FOREGROUND_NOTIFICATION_ID = 1001
        private const val ITEM_NOTIFICATION_BASE = 2000

        const val ACTION_PAUSE = "com.example.downloadengine.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.downloadengine.ACTION_RESUME"
        const val ACTION_CANCEL = "com.example.downloadengine.ACTION_CANCEL"
        const val EXTRA_DOWNLOAD_ID = "extra_download_id"
    }

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_downloads_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_downloads_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildSummaryNotification(
        activeItems: List<DownloadItem>,
        language: AppLanguage
    ): Notification {
        val strings = AppStrings.forLanguage(language)
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val primary = activeItems.firstOrNull()
        val title = primary?.fileName ?: strings.appName
        val progress = primary?.let { (it.progressFraction * 100).toInt() } ?: 0
        val indeterminate = primary == null || primary.totalBytes <= 0L || primary.status == DownloadStatus.MERGING

        val subtitle = when {
            primary == null -> strings.appTagline
            activeItems.size > 1 -> {
                val countText = Formatters.localizeDigits("${activeItems.size}", language)
                if (language == AppLanguage.PERSIAN) "دانلودهای فعال: $countText" else "Active downloads: $countText"
            }
            primary.status == DownloadStatus.MERGING -> strings.statusLabel(DownloadStatus.MERGING)
            else -> {
                val speed = Formatters.formatSpeed(primary.speedBytesPerSec, language)
                val pct = Formatters.formatPercent(primary.progressFraction, language)
                if (primary.totalBytes > 0L) "$pct • $speed" else speed
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress, indeterminate)

        if (primary != null) {
            builder.addAction(
                android.R.drawable.ic_media_pause,
                strings.pause,
                serviceActionPendingIntent(ACTION_PAUSE, primary.id, 1)
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                strings.cancel,
                serviceActionPendingIntent(ACTION_CANCEL, primary.id, 2)
            )
        }
        return builder.build()
    }

    fun postCompletionNotification(item: DownloadItem, language: AppLanguage, enabled: Boolean) {
        if (!enabled) return
        val strings = AppStrings.forLanguage(language)
        val openAppIntent = PendingIntent.getActivity(
            context,
            item.id.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(strings.statusLabel(DownloadStatus.COMPLETED))
            .setContentText(item.fileName)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
        runCatching {
            manager.notify(ITEM_NOTIFICATION_BASE + (item.id.hashCode() and 0x7FFF), notification)
        }
    }

    fun postFailureNotification(item: DownloadItem, language: AppLanguage, enabled: Boolean) {
        if (!enabled) return
        val strings = AppStrings.forLanguage(language)
        val errorMsg = item.errorType?.let { strings.errorMessage(it) } ?: strings.statusLabel(DownloadStatus.FAILED)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(item.fileName)
            .setContentText(errorMsg)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_media_play,
                strings.retry,
                serviceActionPendingIntent(ACTION_RESUME, item.id, 3)
            )
            .build()
        runCatching {
            manager.notify(ITEM_NOTIFICATION_BASE + (item.id.hashCode() and 0x7FFF), notification)
        }
    }

    fun updateForegroundNotification(activeItems: List<DownloadItem>, language: AppLanguage) {
        runCatching {
            manager.notify(FOREGROUND_NOTIFICATION_ID, buildSummaryNotification(activeItems, language))
        }
    }

    private fun serviceActionPendingIntent(action: String, downloadId: String, reqOffset: Int): PendingIntent {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            this.action = action
            putExtra(EXTRA_DOWNLOAD_ID, downloadId)
        }
        val code = (downloadId.hashCode() and 0x0FFF) * 10 + reqOffset
        return PendingIntent.getService(
            context,
            code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
