package com.example.downloadengine

import android.content.Context
import com.example.core.common.DownloadErrorClassifier
import com.example.core.common.Formatters
import com.example.core.common.UrlValidationResult
import com.example.core.common.UrlValidator
import com.example.core.network.NetworkMonitor
import com.example.core.storage.StorageManager
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppSettings
import com.example.domain.model.DownloadErrorType
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFormatOption
import com.example.domain.model.MediaMetadata
import com.example.domain.repository.DownloadRepository
import com.example.domain.repository.SettingsRepository
import com.example.mediaprocessing.MediaExtractorEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

data class LiveMetrics(
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val status: DownloadStatus? = null,
    val isSegmented: Boolean = false,
    val segmentCount: Int = 1
)

class DownloadEngine(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val downloadRepository: DownloadRepository,
    private val settingsRepository: SettingsRepository,
    private val storageManager: StorageManager,
    private val networkMonitor: NetworkMonitor,
    private val extractorEngine: MediaExtractorEngine,
    private val notificationManager: DownloadNotificationManager
) {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val schedulerMutex = Mutex()
    private val runningJobs = ConcurrentHashMap<String, Job>()
    private val pausedIds = ConcurrentHashMap.newKeySet<String>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()

    private val _liveMetrics = MutableStateFlow<Map<String, LiveMetrics>>(emptyMap())

    val downloads: StateFlow<List<DownloadItem>> = combine(
        downloadRepository.observeAllDownloads(),
        _liveMetrics
    ) { items, metricsMap ->
        items.map { item ->
            val live = metricsMap[item.id]
            if (live != null && (item.status.isActive || live.status?.isActive == true)) {
                item.copy(
                    downloadedBytes = maxOf(item.downloadedBytes, live.downloadedBytes),
                    totalBytes = if (live.totalBytes > 0L) live.totalBytes else item.totalBytes,
                    speedBytesPerSec = live.speedBytesPerSec,
                    etaSeconds = live.etaSeconds,
                    status = live.status ?: item.status,
                    isSegmented = live.isSegmented,
                    segmentCount = live.segmentCount
                )
            } else {
                item
            }
        }
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val activeItems: StateFlow<List<DownloadItem>> = combine(downloads) { arr ->
        arr[0].filter { it.status.isActive }
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    init {
        engineScope.launch {
            reconcileOnStartup()
        }
    }

    private suspend fun reconcileOnStartup() {
        runCatching {
            val all = downloadRepository.getAllDownloadsOnce()
            all.forEach { item ->
                if (item.status == DownloadStatus.DOWNLOADING ||
                    item.status == DownloadStatus.ANALYZING ||
                    item.status == DownloadStatus.MERGING
                ) {
                    downloadRepository.updateStatus(
                        id = item.id,
                        status = DownloadStatus.PAUSED,
                        errorType = null,
                        errorDetail = null
                    )
                }
            }
        }
    }

    suspend fun enqueueDownload(
        metadata: MediaMetadata,
        selectedFormat: MediaFormatOption
    ): Result<String> {
        val valid = UrlValidator.validate(selectedFormat.url)
        if (valid !is UrlValidationResult.Valid) {
            return Result.failure(IllegalArgumentException("Invalid URL"))
        }

        val id = UUID.randomUUID().toString()
        val ext = selectedFormat.extension.ifBlank {
            MediaExtractorEngine.extensionForMime(selectedFormat.mimeType)
        }
        val baseTitle = UrlValidator.sanitizeFileName(metadata.title, "media_download")
        val finalName = if (baseTitle.contains('.') && baseTitle.substringAfterLast('.').length in 1..6) {
            baseTitle
        } else if (ext.isNotBlank()) {
            "$baseTitle.$ext"
        } else {
            baseTitle
        }

        val settings = settingsRepository.settings.first()
        val item = DownloadItem(
            id = id,
            url = valid.normalizedUrl,
            fileName = finalName,
            mimeType = selectedFormat.mimeType.ifBlank { "application/octet-stream" },
            category = MediaCategory.fromMimeOrExtension(selectedFormat.mimeType, finalName),
            thumbnailUrl = metadata.thumbnailUrl,
            totalBytes = if (selectedFormat.contentLength > 0L) selectedFormat.contentLength else metadata.contentLength,
            downloadedBytes = 0L,
            status = DownloadStatus.QUEUED,
            supportsRange = selectedFormat.supportsRange || metadata.acceptRanges,
            isSegmented = false,
            segmentCount = settings.segmentCount.coerceIn(1, 8),
            isHls = selectedFormat.isHls,
            etag = metadata.etag,
            lastModified = metadata.lastModified
        )

        downloadRepository.upsert(item)
        schedulePending()
        return Result.success(id)
    }

    suspend fun enqueueDirectUrl(url: String): Result<String> {
        val valid = UrlValidator.validate(url)
        if (valid !is UrlValidationResult.Valid) {
            return Result.failure(IllegalArgumentException("Invalid URL"))
        }
        val settings = settingsRepository.settings.first()
        val fileName = MediaExtractorEngine.detectFileName(valid.normalizedUrl, null, "application/octet-stream")
        val item = DownloadItem(
            id = UUID.randomUUID().toString(),
            url = valid.normalizedUrl,
            fileName = fileName,
            mimeType = "application/octet-stream",
            category = MediaCategory.fromMimeOrExtension(null, fileName),
            status = DownloadStatus.QUEUED,
            segmentCount = settings.segmentCount.coerceIn(1, 8)
        )
        downloadRepository.upsert(item)
        schedulePending()
        return Result.success(item.id)
    }

    suspend fun pause(id: String) {
        pausedIds.add(id)
        runningJobs.remove(id)?.cancel()
        _liveMetrics.update { it - id }
        downloadRepository.updateStatus(
            id = id,
            status = DownloadStatus.PAUSED,
            errorType = null,
            errorDetail = null
        )
        schedulePending()
    }

    suspend fun resume(id: String) {
        pausedIds.remove(id)
        cancelledIds.remove(id)
        val item = downloadRepository.getDownloadById(id) ?: return
        if (item.status == DownloadStatus.COMPLETED) return
        downloadRepository.updateStatus(
            id = id,
            status = DownloadStatus.QUEUED,
            errorType = null,
            errorDetail = null
        )
        schedulePending()
    }

    suspend fun cancel(id: String) {
        cancelledIds.add(id)
        pausedIds.remove(id)
        runningJobs.remove(id)?.cancel()
        _liveMetrics.update { it - id }
        val item = downloadRepository.getDownloadById(id)
        storageManager.deleteDownloadArtifacts(
            downloadId = id,
            filePath = item?.filePath,
            contentUri = item?.contentUri,
            deleteFinalFile = false
        )
        downloadRepository.updateStatus(
            id = id,
            status = DownloadStatus.CANCELLED,
            errorType = null,
            errorDetail = null
        )
        schedulePending()
    }

    suspend fun deleteRecord(id: String, deleteFile: Boolean) {
        pausedIds.add(id)
        runningJobs.remove(id)?.cancel()
        _liveMetrics.update { it - id }
        val item = downloadRepository.getDownloadById(id)
        storageManager.deleteDownloadArtifacts(
            downloadId = id,
            filePath = item?.filePath,
            contentUri = item?.contentUri,
            deleteFinalFile = deleteFile
        )
        downloadRepository.deleteById(id)
    }

    suspend fun cleanupTempFiles(): Long {
        val activeIds = runningJobs.keys.toSet()
        return storageManager.cleanupAllTempFiles(activeIds)
    }

    private suspend fun schedulePending(): Unit = schedulerMutex.withLock {
        val settings = settingsRepository.settings.first()
        val limit = settings.maxConcurrentDownloads.coerceIn(1, 5)
        val currentActive = runningJobs.size
        if (currentActive >= limit) return@withLock

        val all = downloadRepository.getAllDownloadsOnce()
        val queued = all
            .filter { it.status == DownloadStatus.QUEUED && !runningJobs.containsKey(it.id) }
            .sortedBy { it.createdAt }

        val slots = limit - currentActive
        val toStart = queued.take(slots)
        if (toStart.isNotEmpty()) {
            DownloadForegroundService.ensureRunning(context)
        }

        toStart.forEach { item ->
            pausedIds.remove(item.id)
            cancelledIds.remove(item.id)
            val job = engineScope.launch {
                try {
                    runDownloadWithRetries(item, settings)
                } finally {
                    runningJobs.remove(item.id)
                    _liveMetrics.update { it - item.id }
                    schedulePending()
                }
            }
            runningJobs[item.id] = job
        }
    }

    private suspend fun runDownloadWithRetries(item: DownloadItem, settings: AppSettings) {
        val maxRetries = settings.autoRetryCount.coerceIn(0, 5)
        var attempt = 0

        while (true) {
            coroutineContext.ensureActive()
            val net = networkMonitor.currentStatus()
            if (!net.isConnected) {
                markFailed(item, DownloadErrorType.NO_INTERNET, null, settings)
                return
            }
            if (settings.wifiOnlyDownloads && !net.isUnmeteredWifi) {
                markPaused(item.id)
                return
            }

            try {
                executeDownloadAttempt(item, settings)
                return
            } catch (ce: CancellationException) {
                if (pausedIds.contains(item.id)) {
                    markPaused(item.id)
                } else if (cancelledIds.contains(item.id)) {
                    // Already updated by cancel()
                }
                throw ce
            } catch (e: DownloadFailureException) {
                val retryable = e.errorType == DownloadErrorType.TIMEOUT ||
                    e.errorType == DownloadErrorType.NO_INTERNET ||
                    e.errorType == DownloadErrorType.UNKNOWN
                if (retryable && attempt < maxRetries && !pausedIds.contains(item.id) && !cancelledIds.contains(item.id)) {
                    attempt++
                    delay(1_200L * attempt)
                    continue
                }
                markFailed(item, e.errorType, e.detail, settings)
                return
            } catch (e: Exception) {
                val classified = DownloadErrorClassifier.classifyThrowable(e)
                val retryable = classified.type == DownloadErrorType.TIMEOUT || classified.type == DownloadErrorType.NO_INTERNET
                if (retryable && attempt < maxRetries && !pausedIds.contains(item.id) && !cancelledIds.contains(item.id)) {
                    attempt++
                    delay(1_200L * attempt)
                    continue
                }
                markFailed(item, classified.type, classified.detail, settings)
                return
            }
        }
    }

    private suspend fun executeDownloadAttempt(initial: DownloadItem, settings: AppSettings) {
        if (initial.isHls) {
            executeHlsDownload(initial, settings)
            return
        }

        // Verify storage space before starting
        if (!storageManager.hasEnoughSpace(initial.totalBytes)) {
            throw DownloadFailureException(DownloadErrorType.INSUFFICIENT_STORAGE)
        }

        // Probe server if we don't know total size or Range capability yet
        var current = initial
        if (current.totalBytes <= 0L || current.mimeType == "application/octet-stream") {
            updateLive(current.id, current.downloadedBytes, current.totalBytes, 0L, DownloadStatus.ANALYZING, false, 1)
            val probe = probeForDownload(current.url)
            val resolvedName = if (current.fileName == "download") {
                MediaExtractorEngine.detectFileName(current.url, probe.contentDisposition, probe.mimeType)
            } else {
                current.fileName
            }
            current = current.copy(
                fileName = resolvedName,
                mimeType = probe.mimeType,
                category = MediaCategory.fromMimeOrExtension(probe.mimeType, resolvedName),
                totalBytes = if (probe.totalBytes > 0L) probe.totalBytes else current.totalBytes,
                supportsRange = probe.supportsRange,
                etag = probe.etag ?: current.etag,
                lastModified = probe.lastModified ?: current.lastModified
            )
            downloadRepository.upsert(current)
        }

        if (!storageManager.hasEnoughSpace(current.totalBytes)) {
            throw DownloadFailureException(DownloadErrorType.INSUFFICIENT_STORAGE)
        }

        val desiredSegments = settings.segmentCount.coerceIn(1, 8)
        val useSegmented = current.supportsRange &&
            current.totalBytes >= MIN_SEGMENTED_BYTES &&
            desiredSegments > 1

        val tempMerged = if (useSegmented) {
            try {
                downloadSegmented(current, desiredSegments)
            } catch (e: FallbackToSingleStreamException) {
                downloadSingleConnection(current.copy(supportsRange = false))
            }
        } else {
            downloadSingleConnection(current)
        }

        coroutineContext.ensureActive()
        updateLive(current.id, current.totalBytes.coerceAtLeast(tempMerged.length()), current.totalBytes, 0L, DownloadStatus.MERGING, useSegmented, if (useSegmented) desiredSegments else 1)

        val saved = storageManager.exportToCustomTreeOrDefault(
            tempOutputFile = tempMerged,
            desiredFileName = current.fileName,
            mimeType = current.mimeType,
            customTreeUri = settings.customTreeUri
        )

        storageManager.deleteDownloadArtifacts(current.id, null, null, deleteFinalFile = false)

        val completedAt = System.currentTimeMillis()
        val finalTotal = if (current.totalBytes > 0L) current.totalBytes else tempMerged.length()
        downloadRepository.updateProgress(
            id = current.id,
            downloadedBytes = finalTotal,
            totalBytes = finalTotal,
            status = DownloadStatus.COMPLETED,
            isSegmented = useSegmented,
            segmentCount = if (useSegmented) desiredSegments else 1
        )
        downloadRepository.updateStatus(
            id = current.id,
            status = DownloadStatus.COMPLETED,
            errorType = null,
            errorDetail = null,
            completedAt = completedAt,
            filePath = saved.filePath,
            contentUri = saved.contentUri
        )

        val finishedItem = current.copy(
            fileName = saved.finalFileName,
            filePath = saved.filePath,
            contentUri = saved.contentUri,
            totalBytes = finalTotal,
            downloadedBytes = finalTotal,
            status = DownloadStatus.COMPLETED,
            completedAt = completedAt
        )
        notificationManager.postCompletionNotification(finishedItem, settings.language, settings.notificationsEnabled)
    }

    private suspend fun downloadSegmented(item: DownloadItem, segmentCount: Int): File {
        val ranges = RangeSupport.planSegments(item.totalBytes, segmentCount)
        val tempDir = storageManager.getTempSegmentsDir(item.id)
        val totalDownloaded = AtomicLong(0L)

        // Pre-count existing valid partial bytes for true resume
        val existingBytes = ranges.sumOf { range ->
            val segFile = File(tempDir, "seg_${range.index}.part")
            if (segFile.exists()) segFile.length().coerceAtMost(range.expectedLength) else 0L
        }
        totalDownloaded.set(existingBytes)

        val speedTracker = SpeedTracker(existingBytes)
        val lastDbPersist = AtomicLong(0L)

        val publishProgress: suspend () -> Unit = {
            val done = totalDownloaded.get()
            val speed = speedTracker.sample(done)
            val eta = Formatters.computeEtaSeconds((item.totalBytes - done).coerceAtLeast(0L), speed)
            updateLive(item.id, done, item.totalBytes, speed, DownloadStatus.DOWNLOADING, true, ranges.size, eta)
            val now = System.currentTimeMillis()
            if (now - lastDbPersist.get() > DB_THROTTLE_MS) {
                lastDbPersist.set(now)
                downloadRepository.updateProgress(item.id, done, item.totalBytes, DownloadStatus.DOWNLOADING, true, ranges.size)
            }
        }

        publishProgress()

        coroutineScope {
            ranges.map { range ->
                async(Dispatchers.IO) {
                    val segFile = File(tempDir, "seg_${range.index}.part")
                    var already = if (segFile.exists()) segFile.length() else 0L
                    if (already > range.expectedLength) {
                        segFile.delete()
                        already = 0L
                    }
                    if (already == range.expectedLength) {
                        return@async
                    }

                    val requestStart = range.start + already
                    val reqBuilder = Request.Builder()
                        .url(item.url)
                        .header("Range", "bytes=$requestStart-${range.end}")
                    if (!item.etag.isNullOrBlank()) {
                        reqBuilder.header("If-Range", item.etag)
                    }

                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        if (resp.code == 200) {
                            // Server ignored Range header; safely fall back to single connection
                            throw FallbackToSingleStreamException()
                        }
                        if (!RangeSupport.isValidPartialResponse(resp.code, resp.header("Content-Range"), requestStart, range.end)) {
                            throw DownloadFailureException(
                                DownloadErrorType.RANGE_NOT_SUPPORTED,
                                "HTTP ${resp.code} / ${resp.header("Content-Range")}"
                            )
                        }

                        val body = resp.body ?: throw DownloadFailureException(DownloadErrorType.HTTP_ERROR, "Empty response")
                        RandomAccessFile(segFile, "rw").use { raf ->
                            raf.seek(already)
                            val buffer = ByteArray(IO_BUFFER_SIZE)
                            val input = body.byteStream()
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                raf.write(buffer, 0, read)
                                totalDownloaded.addAndGet(read.toLong())
                                publishProgress()
                            }
                        }
                    }

                    if (segFile.length() != range.expectedLength) {
                        throw DownloadFailureException(
                            DownloadErrorType.FILE_MERGE_ERROR,
                            "Segment ${range.index} incomplete (${segFile.length()}/${range.expectedLength})"
                        )
                    }
                }
            }.awaitAll()
        }

        // Safely merge verified segments sequentially
        val mergedFile = File(tempDir, "merged_output.tmp")
        try {
            BufferedOutputStream(FileOutputStream(mergedFile, false), IO_BUFFER_SIZE).use { out ->
                val buffer = ByteArray(IO_BUFFER_SIZE)
                for (range in ranges) {
                    coroutineContext.ensureActive()
                    val segFile = File(tempDir, "seg_${range.index}.part")
                    if (!segFile.exists() || segFile.length() != range.expectedLength) {
                        throw DownloadFailureException(DownloadErrorType.FILE_MERGE_ERROR, "Missing segment ${range.index}")
                    }
                    FileInputStream(segFile).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
                out.flush()
            }
        } catch (e: IOException) {
            mergedFile.delete()
            throw DownloadFailureException(DownloadErrorType.FILE_MERGE_ERROR, e.message)
        }

        if (mergedFile.length() != item.totalBytes) {
            mergedFile.delete()
            throw DownloadFailureException(
                DownloadErrorType.FILE_MERGE_ERROR,
                "Size mismatch (${mergedFile.length()}/${item.totalBytes})"
            )
        }
        return mergedFile
    }

    private suspend fun downloadSingleConnection(item: DownloadItem): File {
        val tempDir = storageManager.getTempSegmentsDir(item.id)
        val partFile = File(tempDir, "single.part")
        var existingBytes = if (partFile.exists() && item.supportsRange) partFile.length() else 0L
        if (item.totalBytes > 0L && existingBytes >= item.totalBytes) {
            return partFile
        }

        val reqBuilder = Request.Builder().url(item.url)
        if (existingBytes > 0L && item.supportsRange) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
            if (!item.etag.isNullOrBlank()) {
                reqBuilder.header("If-Range", item.etag)
            }
        } else {
            existingBytes = 0L
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val appending: Boolean
            when {
                existingBytes > 0L && RangeSupport.isValidPartialResponse(resp.code, resp.header("Content-Range"), existingBytes) -> {
                    appending = true
                }
                resp.isSuccessful -> {
                    appending = false
                    existingBytes = 0L
                }
                else -> {
                    throw DownloadFailureException(
                        DownloadErrorClassifier.classifyHttpCode(resp.code),
                        "HTTP ${resp.code}"
                    )
                }
            }

            val total = if (appending) {
                RangeSupport.parseContentRange(resp.header("Content-Range"))?.totalLength ?: item.totalBytes
            } else {
                resp.body?.contentLength()?.takeIf { it > 0L } ?: item.totalBytes
            }

            val body = resp.body ?: throw DownloadFailureException(DownloadErrorType.HTTP_ERROR, "Empty body")
            val speedTracker = SpeedTracker(existingBytes)
            var downloaded = existingBytes
            var lastDbPersist = 0L

            FileOutputStream(partFile, appending).use { fos ->
                val out = BufferedOutputStream(fos, IO_BUFFER_SIZE)
                val input = body.byteStream()
                val buffer = ByteArray(IO_BUFFER_SIZE)
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    downloaded += read
                    val speed = speedTracker.sample(downloaded)
                    val eta = if (total > 0L) Formatters.computeEtaSeconds((total - downloaded).coerceAtLeast(0L), speed) else null
                    updateLive(item.id, downloaded, total, speed, DownloadStatus.DOWNLOADING, false, 1, eta)
                    val now = System.currentTimeMillis()
                    if (now - lastDbPersist > DB_THROTTLE_MS) {
                        lastDbPersist = now
                        downloadRepository.updateProgress(item.id, downloaded, total, DownloadStatus.DOWNLOADING, false, 1)
                    }
                }
                out.flush()
            }
        }
        return partFile
    }

    private suspend fun executeHlsDownload(item: DownloadItem, settings: AppSettings) {
        updateLive(item.id, 0L, -1L, 0L, DownloadStatus.ANALYZING, false, 1)
        val playlist = extractorEngine.fetchAndParseHlsMediaPlaylist(item.url)
        if (playlist.isEncrypted) {
            throw DownloadFailureException(DownloadErrorType.DRM_PROTECTED, "Encrypted HLS stream")
        }
        if (playlist.segmentUrls.isEmpty()) {
            throw DownloadFailureException(DownloadErrorType.UNSUPPORTED_SITE, "Empty HLS playlist")
        }

        val tempDir = storageManager.getTempSegmentsDir(item.id)
        val outFile = File(tempDir, "hls_merged.ts")
        val totalSegments = playlist.segmentUrls.size
        var downloadedBytes = 0L
        val speedTracker = SpeedTracker(0L)

        BufferedOutputStream(FileOutputStream(outFile, false), IO_BUFFER_SIZE).use { out ->
            val buffer = ByteArray(IO_BUFFER_SIZE)
            playlist.segmentUrls.forEachIndexed { idx, segUrl ->
                coroutineContext.ensureActive()
                val req = Request.Builder().url(segUrl).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw DownloadFailureException(
                            DownloadErrorClassifier.classifyHttpCode(resp.code),
                            "HLS segment $idx HTTP ${resp.code}"
                        )
                    }
                    val input = resp.body?.byteStream() ?: return@use
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        downloadedBytes += read
                    }
                }
                val pseudoTotal = ((downloadedBytes.toDouble() / (idx + 1).toDouble()) * totalSegments).toLong()
                val speed = speedTracker.sample(downloadedBytes)
                updateLive(item.id, downloadedBytes, pseudoTotal, speed, DownloadStatus.DOWNLOADING, true, totalSegments)
                downloadRepository.updateProgress(item.id, downloadedBytes, pseudoTotal, DownloadStatus.DOWNLOADING, true, totalSegments)
            }
            out.flush()
        }

        val saved = storageManager.exportToCustomTreeOrDefault(
            tempOutputFile = outFile,
            desiredFileName = item.fileName,
            mimeType = "video/mp2t",
            customTreeUri = settings.customTreeUri
        )
        storageManager.deleteDownloadArtifacts(item.id, null, null, deleteFinalFile = false)

        val completedAt = System.currentTimeMillis()
        downloadRepository.updateProgress(item.id, downloadedBytes, downloadedBytes, DownloadStatus.COMPLETED, true, totalSegments)
        downloadRepository.updateStatus(
            id = item.id,
            status = DownloadStatus.COMPLETED,
            errorType = null,
            errorDetail = null,
            completedAt = completedAt,
            filePath = saved.filePath,
            contentUri = saved.contentUri
        )
        notificationManager.postCompletionNotification(
            item.copy(fileName = saved.finalFileName, status = DownloadStatus.COMPLETED),
            settings.language,
            settings.notificationsEnabled
        )
    }

    private data class QuickProbe(
        val totalBytes: Long,
        val supportsRange: Boolean,
        val mimeType: String,
        val contentDisposition: String?,
        val etag: String?,
        val lastModified: String?
    )

    private fun probeForDownload(url: String): QuickProbe {
        val req = Request.Builder().url(url).head().build()
        httpClient.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) {
                return QuickProbe(
                    totalBytes = resp.header("Content-Length")?.toLongOrNull() ?: -1L,
                    supportsRange = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true,
                    mimeType = resp.header("Content-Type")?.substringBefore(';')?.trim() ?: "application/octet-stream",
                    contentDisposition = resp.header("Content-Disposition"),
                    etag = resp.header("ETag"),
                    lastModified = resp.header("Last-Modified")
                )
            }
        }
        val rangeReq = Request.Builder().url(url).header("Range", "bytes=0-0").get().build()
        httpClient.newCall(rangeReq).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                throw DownloadFailureException(DownloadErrorClassifier.classifyHttpCode(resp.code), "HTTP ${resp.code}")
            }
            val parsed = RangeSupport.parseContentRange(resp.header("Content-Range"))
            val total = if (resp.code == 206 && parsed?.totalLength != null) {
                parsed.totalLength
            } else {
                resp.header("Content-Length")?.toLongOrNull() ?: -1L
            }
            return QuickProbe(
                totalBytes = total,
                supportsRange = resp.code == 206 || resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true,
                mimeType = resp.header("Content-Type")?.substringBefore(';')?.trim() ?: "application/octet-stream",
                contentDisposition = resp.header("Content-Disposition"),
                etag = resp.header("ETag"),
                lastModified = resp.header("Last-Modified")
            )
        }
    }

    private suspend fun markPaused(id: String) {
        _liveMetrics.update { it - id }
        downloadRepository.updateStatus(id, DownloadStatus.PAUSED, null, null)
    }

    private suspend fun markFailed(
        item: DownloadItem,
        errorType: DownloadErrorType,
        detail: String?,
        settings: AppSettings
    ) {
        _liveMetrics.update { it - item.id }
        downloadRepository.updateStatus(item.id, DownloadStatus.FAILED, errorType, detail)
        notificationManager.postFailureNotification(
            item.copy(status = DownloadStatus.FAILED, errorType = errorType, errorDetail = detail),
            settings.language,
            settings.notificationsEnabled
        )
    }

    private fun updateLive(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        status: DownloadStatus,
        isSegmented: Boolean,
        segmentCount: Int,
        etaSeconds: Long? = null
    ) {
        _liveMetrics.update { map ->
            map + (id to LiveMetrics(
                downloadedBytes = downloadedBytes,
                totalBytes = totalBytes,
                speedBytesPerSec = speedBytesPerSec,
                etaSeconds = etaSeconds,
                status = status,
                isSegmented = isSegmented,
                segmentCount = segmentCount
            ))
        }
    }

    private class SpeedTracker(startBytes: Long) {
        private var lastTimeMs = System.currentTimeMillis()
        private var lastBytes = startBytes
        private var smoothedSpeed = 0.0

        @Synchronized
        fun sample(currentBytes: Long): Long {
            val now = System.currentTimeMillis()
            val dt = now - lastTimeMs
            if (dt >= 350L) {
                val deltaBytes = (currentBytes - lastBytes).coerceAtLeast(0L)
                val instant = (deltaBytes * 1000.0) / dt.toDouble()
                smoothedSpeed = if (smoothedSpeed == 0.0) instant else smoothedSpeed * 0.65 + instant * 0.35
                lastTimeMs = now
                lastBytes = currentBytes
            }
            return smoothedSpeed.toLong()
        }
    }

    private class DownloadFailureException(
        val errorType: DownloadErrorType,
        val detail: String? = null
    ) : Exception(detail ?: errorType.name)

    private class FallbackToSingleStreamException : Exception()

    companion object {
        private const val MIN_SEGMENTED_BYTES = 256L * 1024L // 256 KB minimum for multi-segment
        private const val IO_BUFFER_SIZE = 32 * 1024
        private const val DB_THROTTLE_MS = 600L
    }
}
