package com.example.domain.model

enum class DownloadStatus {
    QUEUED,
    ANALYZING,
    DOWNLOADING,
    MERGING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED || this == ANALYZING || this == DOWNLOADING || this == MERGING
}

enum class DownloadErrorType {
    NO_INTERNET,
    DNS_FAILURE,
    TIMEOUT,
    HTTP_ERROR,
    INVALID_URL,
    UNAUTHORIZED,
    INSUFFICIENT_STORAGE,
    RANGE_NOT_SUPPORTED,
    FILE_WRITE_ERROR,
    FILE_MERGE_ERROR,
    UNSUPPORTED_SITE,
    DRM_PROTECTED,
    PROCESSING_ERROR,
    UNKNOWN
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    PERSIAN("fa", true),
    ENGLISH("en", false);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: PERSIAN
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: DARK
    }
}

enum class MediaCategory {
    VIDEO,
    AUDIO,
    IMAGE,
    DOCUMENT,
    ARCHIVE,
    OTHER;

    companion object {
        fun fromMimeOrExtension(mimeType: String?, fileName: String): MediaCategory {
            val mime = mimeType?.lowercase().orEmpty()
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when {
                mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi", "m3u8", "ts") -> VIDEO
                mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "wav", "flac", "opus") -> AUDIO
                mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "svg") -> IMAGE
                mime.startsWith("application/pdf") || ext in setOf("pdf", "doc", "docx", "txt", "epub", "csv") -> DOCUMENT
                ext in setOf("zip", "rar", "7z", "tar", "gz") -> ARCHIVE
                else -> OTHER
            }
        }
    }
}

data class MediaFormatOption(
    val id: String,
    val url: String,
    val label: String,
    val qualityLabel: String,
    val extension: String,
    val mimeType: String,
    val contentLength: Long = -1L,
    val isAudioOnly: Boolean = false,
    val isHls: Boolean = false,
    val supportsRange: Boolean = false,
    val bitrateBps: Long? = null,
    val resolution: String? = null
)

data class MediaMetadata(
    val sourceUrl: String,
    val title: String,
    val detectedFileName: String,
    val detectedMimeType: String,
    val contentLength: Long = -1L,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long? = null,
    val host: String,
    val isDirectFile: Boolean,
    val acceptRanges: Boolean = false,
    val etag: String? = null,
    val lastModified: String? = null,
    val formats: List<MediaFormatOption> = emptyList(),
    val noticeType: DownloadErrorType? = null
)

data class DownloadItem(
    val id: String,
    val url: String,
    val fileName: String,
    val filePath: String? = null,
    val contentUri: String? = null,
    val mimeType: String = "application/octet-stream",
    val category: MediaCategory = MediaCategory.OTHER,
    val thumbnailUrl: String? = null,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val errorType: DownloadErrorType? = null,
    val errorDetail: String? = null,
    val supportsRange: Boolean = false,
    val isSegmented: Boolean = false,
    val segmentCount: Int = 1,
    val isHls: Boolean = false,
    val etag: String? = null,
    val lastModified: String? = null
) {
    val progressFraction: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.PERSIAN,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val maxConcurrentDownloads: Int = 2,
    val segmentCount: Int = 4,
    val notificationsEnabled: Boolean = true,
    val customTreeUri: String? = null,
    val customDirectoryDisplayName: String? = null,
    val wifiOnlyDownloads: Boolean = false,
    val autoRetryCount: Int = 2
)

sealed interface MediaProcessingState {
    data object Idle : MediaProcessingState
    data class Running(val taskId: String, val label: String, val progress: Float) : MediaProcessingState
    data class Success(val outputName: String, val outputPath: String, val outputUri: String?) : MediaProcessingState
    data class Failed(val errorType: DownloadErrorType, val message: String) : MediaProcessingState
}
