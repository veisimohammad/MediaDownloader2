package com.example.core.common

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.domain.model.AppLanguage
import com.example.domain.model.DownloadErrorType
import com.example.domain.model.DownloadStatus

@Immutable
data class AppStrings(
    val language: AppLanguage,
    val appName: String,
    val appTagline: String,
    // Navigation
    val navHome: String,
    val navDownloads: String,
    val navHistory: String,
    val navSettings: String,
    // Home
    val urlInputLabel: String,
    val urlInputPlaceholder: String,
    val checkUrl: String,
    val checkingUrl: String,
    val pasteFromClipboard: String,
    val clearInput: String,
    val startDownload: String,
    val qualityLabel: String,
    val formatLabel: String,
    val activeDownloadsTitle: String,
    val seeAll: String,
    val noActiveDownloadsTitle: String,
    val noActiveDownloadsSubtitle: String,
    val directFileBadge: String,
    val rangeSupportedBadge: String,
    val rangeNotSupportedBadge: String,
    val hlsStreamBadge: String,
    val sizeLabel: String,
    val hostLabel: String,
    val durationLabel: String,
    val downloadQueuedMessage: String,
    val offlineBanner: String,
    val wifiOnlyBlockedMessage: String,
    val mediaToolsShortcut: String,
    val mediaToolsShortcutDesc: String,
    // Downloads
    val downloadsTitle: String,
    val filterAll: String,
    val filterActive: String,
    val filterPaused: String,
    val filterCompleted: String,
    val filterFailed: String,
    val pause: String,
    val resume: String,
    val cancel: String,
    val retry: String,
    val openFile: String,
    val deleteRecord: String,
    val emptyDownloadsTitle: String,
    val emptyDownloadsSubtitle: String,
    val segmentedBadge: String,
    val singleStreamBadge: String,
    // Media Processing Tools
    val mediaToolsTitle: String,
    val extractAudioTitle: String,
    val extractAudioDesc: String,
    val mergeTracksTitle: String,
    val mergeTracksDesc: String,
    val pickVideoFile: String,
    val pickAudioFile: String,
    val startExtraction: String,
    val startMerge: String,
    val processingCancel: String,
    val processingCompleted: String,
    val processingNoFileSelected: String,
    val selectedFileLabel: String,
    // History
    val historyTitle: String,
    val clearHistory: String,
    val clearHistoryConfirmTitle: String,
    val clearHistoryConfirmBody: String,
    val deleteHistoryTitle: String,
    val deleteHistoryBody: String,
    val deleteFileAlso: String,
    val confirmDelete: String,
    val dismiss: String,
    val emptyHistoryTitle: String,
    val emptyHistorySubtitle: String,
    val fileMissingBadge: String,
    val downloadedAtLabel: String,
    // Settings
    val settingsTitle: String,
    val sectionAppearance: String,
    val languageTitle: String,
    val themeTitle: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDark: String,
    val sectionDownloads: String,
    val storageLocationTitle: String,
    val defaultStorageLabel: String,
    val changeFolder: String,
    val resetFolder: String,
    val storageFreeLabel: String,
    val maxConcurrentTitle: String,
    val segmentsPerDownloadTitle: String,
    val autoRetryTitle: String,
    val wifiOnlyTitle: String,
    val wifiOnlySubtitle: String,
    val notificationsTitle: String,
    val notificationsSubtitle: String,
    val notificationPermissionNeeded: String,
    val sectionMaintenance: String,
    val cleanupTempTitle: String,
    val cleanupTempSubtitle: String,
    val cleanupDoneMessage: String,
    val aboutTitle: String,
    val aboutSubtitle: String,
    // About
    val aboutVersionLabel: String,
    val aboutDescription: String,
    val aboutDeveloperLabel: String,
    val aboutDeveloperName: String,
    val aboutEngineLabel: String,
    val aboutEngineDesc: String,
    val aboutComplianceNote: String,
    val back: String,
    // Snackbar / generic
    val openFileFailed: String,
    val invalidDirectoryPermission: String,
    val shareUrlLoaded: String,
    val clipboardEmpty: String,
    val segmentsLabel: String
) {
    fun statusLabel(status: DownloadStatus): String = if (language == AppLanguage.PERSIAN) {
        when (status) {
            DownloadStatus.QUEUED -> "در صف انتظار"
            DownloadStatus.ANALYZING -> "در حال بررسی"
            DownloadStatus.DOWNLOADING -> "در حال دانلود"
            DownloadStatus.MERGING -> "در حال ادغام"
            DownloadStatus.PAUSED -> "متوقف شده"
            DownloadStatus.COMPLETED -> "تکمیل شده"
            DownloadStatus.FAILED -> "ناموفق"
            DownloadStatus.CANCELLED -> "لغو شده"
        }
    } else {
        when (status) {
            DownloadStatus.QUEUED -> "Queued"
            DownloadStatus.ANALYZING -> "Analyzing"
            DownloadStatus.DOWNLOADING -> "Downloading"
            DownloadStatus.MERGING -> "Merging"
            DownloadStatus.PAUSED -> "Paused"
            DownloadStatus.COMPLETED -> "Completed"
            DownloadStatus.FAILED -> "Failed"
            DownloadStatus.CANCELLED -> "Cancelled"
        }
    }

    fun errorMessage(errorType: DownloadErrorType, detail: String? = null): String {
        val base = if (language == AppLanguage.PERSIAN) {
            when (errorType) {
                DownloadErrorType.NO_INTERNET -> "اتصال اینترنت برقرار نیست. لطفاً شبکه را بررسی کنید."
                DownloadErrorType.DNS_FAILURE -> "نشانی سرور پیدا نشد (خطای DNS). آدرس را بررسی کنید."
                DownloadErrorType.TIMEOUT -> "زمان پاسخ‌گویی سرور به پایان رسید. دوباره تلاش کنید."
                DownloadErrorType.HTTP_ERROR -> "خطای سرور هنگام دریافت فایل."
                DownloadErrorType.INVALID_URL -> "آدرس وارد شده نامعتبر است. فقط لینک‌های http/https مجاز هستند."
                DownloadErrorType.UNAUTHORIZED -> "دسترسی به این فایل مجاز نیست (خطای ۴۰۱/۴۰۳)."
                DownloadErrorType.INSUFFICIENT_STORAGE -> "فضای ذخیره‌سازی دستگاه کافی نیست."
                DownloadErrorType.RANGE_NOT_SUPPORTED -> "سرور از ادامه دانلود یا دانلود چندبخشی پشتیبانی نمی‌کند."
                DownloadErrorType.FILE_WRITE_ERROR -> "خطا در نوشتن فایل در مسیر ذخیره‌سازی."
                DownloadErrorType.FILE_MERGE_ERROR -> "خطا در ادغام بخش‌های دانلود شده."
                DownloadErrorType.UNSUPPORTED_SITE -> "لینک مستقیم رسانه یا جریان HLS در این صفحه یافت نشد. این برنامه فقط محتوای مجاز و قابل دسترس را پشتیبانی می‌کند."
                DownloadErrorType.DRM_PROTECTED -> "این محتوا دارای محافظت DRM یا محدودیت دسترسی است و قابل دانلود نیست."
                DownloadErrorType.PROCESSING_ERROR -> "خطا در پردازش فایل رسانه محلی."
                DownloadErrorType.UNKNOWN -> "خطای غیرمنتظره رخ داد."
            }
        } else {
            when (errorType) {
                DownloadErrorType.NO_INTERNET -> "No internet connection. Please check your network."
                DownloadErrorType.DNS_FAILURE -> "Could not resolve host (DNS error). Check the URL."
                DownloadErrorType.TIMEOUT -> "Server timed out. Please try again."
                DownloadErrorType.HTTP_ERROR -> "Server returned an HTTP error."
                DownloadErrorType.INVALID_URL -> "Invalid URL. Only valid http/https links are allowed."
                DownloadErrorType.UNAUTHORIZED -> "Access denied (HTTP 401/403)."
                DownloadErrorType.INSUFFICIENT_STORAGE -> "Insufficient device storage space."
                DownloadErrorType.RANGE_NOT_SUPPORTED -> "Server does not support Range requests or resume."
                DownloadErrorType.FILE_WRITE_ERROR -> "Failed to write file to the selected storage."
                DownloadErrorType.FILE_MERGE_ERROR -> "Failed to merge downloaded segments."
                DownloadErrorType.UNSUPPORTED_SITE -> "No direct media file or HLS stream found on this page. Only authorized direct/open media is supported."
                DownloadErrorType.DRM_PROTECTED -> "This content appears to be DRM-protected or access-restricted."
                DownloadErrorType.PROCESSING_ERROR -> "Local media processing failed."
                DownloadErrorType.UNKNOWN -> "An unexpected error occurred."
            }
        }
        return if (!detail.isNullOrBlank()) "$base ($detail)" else base
    }

    companion object {
        val Persian = AppStrings(
            language = AppLanguage.PERSIAN,
            appName = "دانلودر رسانه",
            appTagline = "مدیریت سریع و ایمن دانلود",
            navHome = "خانه",
            navDownloads = "دانلودها",
            navHistory = "تاریخچه",
            navSettings = "تنظیمات",
            urlInputLabel = "لینک رسانه یا فایل",
            urlInputPlaceholder = "https://example.com/video.mp4",
            checkUrl = "بررسی لینک",
            checkingUrl = "در حال بررسی…",
            pasteFromClipboard = "جای‌گذاری از کلیپ‌بورد",
            clearInput = "پاک کردن",
            startDownload = "شروع دانلود",
            qualityLabel = "انتخاب کیفیت",
            formatLabel = "فرمت فایل",
            activeDownloadsTitle = "دانلودهای فعال",
            seeAll = "مشاهده همه",
            noActiveDownloadsTitle = "صف دانلود خالی است",
            noActiveDownloadsSubtitle = "یک لینک مستقیم HTTP/HTTPS، صفحه وب دارای ویدیو یا فایل HLS (.m3u8) وارد کنید.",
            directFileBadge = "فایل مستقیم",
            rangeSupportedBadge = "چندبخشی / قابل ادامه",
            rangeNotSupportedBadge = "تک‌اتصاله",
            hlsStreamBadge = "جریان HLS",
            sizeLabel = "حجم",
            hostLabel = "میزبان",
            durationLabel = "مدت",
            downloadQueuedMessage = "دانلود به صف اضافه شد.",
            offlineBanner = "حالت آفلاین — اتصال اینترنت برقرار نیست.",
            wifiOnlyBlockedMessage = "دانلود روی اینترنت همراه مسدود است (تنظیم فقط Wi-Fi فعال است).",
            mediaToolsShortcut = "ابزارهای پردازش رسانه",
            mediaToolsShortcutDesc = "استخراج صدا (M4A) و ادغام فایل ویدیو و صوت محلی",
            downloadsTitle = "مدیریت دانلودها",
            filterAll = "همه",
            filterActive = "فعال",
            filterPaused = "متوقف",
            filterCompleted = "تکمیل‌شده",
            filterFailed = "ناموفق",
            pause = "توقف",
            resume = "ادامه",
            cancel = "لغو",
            retry = "تلاش مجدد",
            openFile = "باز کردن",
            deleteRecord = "حذف",
            emptyDownloadsTitle = "موردی در این بخش نیست",
            emptyDownloadsSubtitle = "دانلودهای جدید از بخش خانه اینجا نمایش داده می‌شوند.",
            segmentedBadge = "چندبخشی",
            singleStreamBadge = "تک‌جریانه",
            mediaToolsTitle = "ابزار رسانه محلی",
            extractAudioTitle = "استخراج صدا از ویدیو",
            extractAudioDesc = "استخراج مستقیم ترک صوتی (M4A) بدون افت کیفیت با MediaMuxer اندروید",
            mergeTracksTitle = "ادغام ویدیو و صدا",
            mergeTracksDesc = "ترکیب یک فایل ویدیوی بی‌صدا و یک فایل صوتی به خروجی MP4",
            pickVideoFile = "انتخاب ویدیو",
            pickAudioFile = "انتخاب صدا",
            startExtraction = "استخراج صدا",
            startMerge = "ادغام فایل‌ها",
            processingCancel = "لغو عملیات",
            processingCompleted = "فایل با موفقیت ذخیره شد",
            processingNoFileSelected = "ابتدا فایل‌های مورد نیاز را انتخاب کنید.",
            selectedFileLabel = "فایل انتخاب‌شده",
            historyTitle = "تاریخچه دانلودها",
            clearHistory = "پاک‌سازی تاریخچه",
            clearHistoryConfirmTitle = "پاک‌سازی کل تاریخچه",
            clearHistoryConfirmBody = "تمام رکوردهای تکمیل‌شده از تاریخچه حذف می‌شوند. فایل‌های ذخیره شده دست‌نخورده باقی می‌مانند.",
            deleteHistoryTitle = "حذف رکورد تاریخچه",
            deleteHistoryBody = "آیا می‌خواهید این مورد از تاریخچه حذف شود؟",
            deleteFileAlso = "فایل ذخیره شده روی دستگاه هم حذف شود",
            confirmDelete = "حذف",
            dismiss = "انصراف",
            emptyHistoryTitle = "تاریخچه‌ای ثبت نشده است",
            emptyHistorySubtitle = "دانلودهای تکمیل‌شده همراه با تاریخ و حجم فایل اینجا نمایش داده می‌شوند.",
            fileMissingBadge = "فایل یافت نشد",
            downloadedAtLabel = "زمان تکمیل",
            settingsTitle = "تنظیمات",
            sectionAppearance = "ظاهر و زبان",
            languageTitle = "زبان برنامه",
            themeTitle = "پوسته نمایش",
            themeSystem = "مطابق سیستم",
            themeLight = "روشن",
            themeDark = "تیره",
            sectionDownloads = "موتور دانلود و ذخیره‌سازی",
            storageLocationTitle = "مسیر ذخیره‌سازی",
            defaultStorageLabel = "پوشه اختصاصی دانلود برنامه",
            changeFolder = "انتخاب پوشه",
            resetFolder = "بازنشانی به پیش‌فرض",
            storageFreeLabel = "فضای آزاد",
            maxConcurrentTitle = "حداکثر دانلود همزمان",
            segmentsPerDownloadTitle = "تعداد بخش‌های دانلود",
            autoRetryTitle = "تلاش مجدد خودکار",
            wifiOnlyTitle = "دانلود فقط با Wi-Fi",
            wifiOnlySubtitle = "از مصرف اینترنت همراه جلوگیری می‌کند",
            notificationsTitle = "اعلان‌های دانلود",
            notificationsSubtitle = "نمایش پیشرفت و دکمه‌های توقف/ادامه در نوار اعلان",
            notificationPermissionNeeded = "برای نمایش اعلان پیشرفت، مجوز اعلان لازم است.",
            sectionMaintenance = "نگهداری و اطلاعات",
            cleanupTempTitle = "پاک‌سازی فایل‌های موقت",
            cleanupTempSubtitle = "حذف بخش‌های ناقص و فایل‌های کش موقت",
            cleanupDoneMessage = "فایل‌های موقت پاک‌سازی شدند.",
            aboutTitle = "درباره برنامه",
            aboutSubtitle = "نسخه، معماری موتور و اطلاعات توسعه‌دهنده",
            aboutVersionLabel = "نسخه برنامه",
            aboutDescription = "اپلیکیشن مدیریت دانلود چندبخشی HTTP/HTTPS با پشتیبانی از زبان فارسی (RTL) و انگلیسی، ذخیره پایدار صف با Room، تنظیمات DataStore، استخراج فراداده وب و HLS، سرویس پس‌زمینه سازگار با اندروید و ابزار بومی ادغام و استخراج صدا.",
            aboutDeveloperLabel = "توسعه‌دهنده",
            aboutDeveloperName = "تیم مهندسی Media Downloader",
            aboutEngineLabel = "موتور دانلود و پردازش",
            aboutEngineDesc = "موتور OkHttp چندبخشی با اعتبارسنجی HTTP 206 و Content-Range، ادغام امن بخش‌ها، و پردازش بومی MediaExtractor/MediaMuxer بدون باینری‌های سنگین و مطابق با سیاست‌های گوگل پلی.",
            aboutComplianceNote = "فقط برای دانلود محتوایی استفاده شود که مجوز دسترسی به آن را دارید. هیچ مکانیسم DRM یا محدودیت دسترسی دور زده نمی‌شود.",
            back = "بازگشت",
            openFileFailed = "برنامه‌ای برای باز کردن این نوع فایل یافت نشد.",
            invalidDirectoryPermission = "دسترسی به پوشه انتخاب‌شده منقضی شده است؛ به مسیر پیش‌فرض بازگشت.",
            shareUrlLoaded = "لینک اشتراک‌گذاری‌شده بارگذاری شد.",
            clipboardEmpty = "کلیپ‌بورد خالی است.",
            segmentsLabel = "بخش"
        )

        val English = AppStrings(
            language = AppLanguage.ENGLISH,
            appName = "Media Downloader",
            appTagline = "Fast, reliable media manager",
            navHome = "Home",
            navDownloads = "Downloads",
            navHistory = "History",
            navSettings = "Settings",
            urlInputLabel = "Media or file URL",
            urlInputPlaceholder = "https://example.com/video.mp4",
            checkUrl = "Check URL",
            checkingUrl = "Checking…",
            pasteFromClipboard = "Paste from clipboard",
            clearInput = "Clear",
            startDownload = "Start Download",
            qualityLabel = "Quality",
            formatLabel = "Format",
            activeDownloadsTitle = "Active Downloads",
            seeAll = "See all",
            noActiveDownloadsTitle = "Queue is empty",
            noActiveDownloadsSubtitle = "Paste a direct HTTP/HTTPS URL, a webpage with embedded video/audio, or an HLS (.m3u8) playlist.",
            directFileBadge = "Direct file",
            rangeSupportedBadge = "Segmented / Resumable",
            rangeNotSupportedBadge = "Single stream",
            hlsStreamBadge = "HLS stream",
            sizeLabel = "Size",
            hostLabel = "Host",
            durationLabel = "Duration",
            downloadQueuedMessage = "Download added to queue.",
            offlineBanner = "Offline — no internet connection.",
            wifiOnlyBlockedMessage = "Downloads paused on cellular data (Wi-Fi only enabled).",
            mediaToolsShortcut = "Local Media Tools",
            mediaToolsShortcutDesc = "Extract audio (M4A) and mux local video + audio tracks",
            downloadsTitle = "Downloads",
            filterAll = "All",
            filterActive = "Active",
            filterPaused = "Paused",
            filterCompleted = "Completed",
            filterFailed = "Failed",
            pause = "Pause",
            resume = "Resume",
            cancel = "Cancel",
            retry = "Retry",
            openFile = "Open",
            deleteRecord = "Delete",
            emptyDownloadsTitle = "Nothing in this tab",
            emptyDownloadsSubtitle = "Queued and completed downloads started from Home will appear here.",
            segmentedBadge = "Segmented",
            singleStreamBadge = "Single",
            mediaToolsTitle = "Local Media Tools",
            extractAudioTitle = "Extract Audio from Video",
            extractAudioDesc = "Lossless audio track extraction (M4A) using native Android MediaMuxer",
            mergeTracksTitle = "Merge Video & Audio",
            mergeTracksDesc = "Combine separate video and audio files into a single MP4",
            pickVideoFile = "Pick Video",
            pickAudioFile = "Pick Audio",
            startExtraction = "Extract Audio",
            startMerge = "Merge Tracks",
            processingCancel = "Cancel",
            processingCompleted = "Output saved successfully",
            processingNoFileSelected = "Select the required input files first.",
            selectedFileLabel = "Selected file",
            historyTitle = "Download History",
            clearHistory = "Clear history",
            clearHistoryConfirmTitle = "Clear all history",
            clearHistoryConfirmBody = "All completed history records will be removed. Saved files on disk will stay intact.",
            deleteHistoryTitle = "Delete history record",
            deleteHistoryBody = "Remove this item from your download history?",
            deleteFileAlso = "Also delete actual file from device",
            confirmDelete = "Delete",
            dismiss = "Cancel",
            emptyHistoryTitle = "No completed downloads yet",
            emptyHistorySubtitle = "Finished downloads with date, size, and file type appear here.",
            fileMissingBadge = "File missing",
            downloadedAtLabel = "Completed",
            settingsTitle = "Settings",
            sectionAppearance = "Appearance & Language",
            languageTitle = "App Language",
            themeTitle = "Theme",
            themeSystem = "Follow system",
            themeLight = "Light",
            themeDark = "Dark",
            sectionDownloads = "Download Engine & Storage",
            storageLocationTitle = "Download directory",
            defaultStorageLabel = "App Downloads folder",
            changeFolder = "Choose folder",
            resetFolder = "Reset default",
            storageFreeLabel = "Free space",
            maxConcurrentTitle = "Max concurrent downloads",
            segmentsPerDownloadTitle = "Segments per download",
            autoRetryTitle = "Automatic retries",
            wifiOnlyTitle = "Wi-Fi only downloads",
            wifiOnlySubtitle = "Prevent downloads over metered cellular data",
            notificationsTitle = "Download notifications",
            notificationsSubtitle = "Show progress with pause/resume controls",
            notificationPermissionNeeded = "Notification permission is required for progress alerts.",
            sectionMaintenance = "Maintenance & About",
            cleanupTempTitle = "Clean temporary files",
            cleanupTempSubtitle = "Delete incomplete segments and cache artifacts",
            cleanupDoneMessage = "Temporary files cleaned.",
            aboutTitle = "About Media Downloader",
            aboutSubtitle = "Version, engine architecture & developer info",
            aboutVersionLabel = "Version",
            aboutDescription = "A reliable, RTL-first Persian and English Android download manager featuring segmented HTTP/HTTPS downloads with Range validation, Room persistence, DataStore preferences, HLS/HTML media metadata extraction, Foreground Service execution, and native MediaMuxer processing.",
            aboutDeveloperLabel = "Developer",
            aboutDeveloperName = "Media Downloader Engineering Team",
            aboutEngineLabel = "Engine & Processing",
            aboutEngineDesc = "OkHttp segmented engine with HTTP 206 & Content-Range verification, safe segment merging, and zero-bloat native MediaExtractor/MediaMuxer processing aligned with Google Play policies.",
            aboutComplianceNote = "Use only for content you are authorized to access and download. DRM and access restrictions are never bypassed.",
            back = "Back",
            openFileFailed = "No app found to open this file type.",
            invalidDirectoryPermission = "Selected folder permission expired; reverted to default storage.",
            shareUrlLoaded = "Shared URL loaded.",
            clipboardEmpty = "Clipboard is empty.",
            segmentsLabel = "segments"
        )

        fun forLanguage(language: AppLanguage): AppStrings =
            if (language == AppLanguage.PERSIAN) Persian else English
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings.Persian }
