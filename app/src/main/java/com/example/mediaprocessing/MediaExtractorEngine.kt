package com.example.mediaprocessing

import com.example.core.common.DownloadErrorClassifier
import com.example.core.common.UrlValidationResult
import com.example.core.common.UrlValidator
import com.example.domain.model.DownloadErrorType
import com.example.domain.model.MediaFormatOption
import com.example.domain.model.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.UUID

sealed interface MetadataExtractionResult {
    data class Success(val metadata: MediaMetadata) : MetadataExtractionResult
    data class Error(val errorType: DownloadErrorType, val detail: String? = null) : MetadataExtractionResult
}

data class HlsVariant(
    val url: String,
    val bandwidthBps: Long?,
    val resolution: String?,
    val codecs: String?
)

data class HlsMediaPlaylist(
    val segmentUrls: List<String>,
    val totalDurationSeconds: Long,
    val isEncrypted: Boolean
)

class MediaExtractorEngine(
    private val httpClient: OkHttpClient
) {
    suspend fun inspectUrl(rawUrl: String): MetadataExtractionResult = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validate(rawUrl)
        if (validation !is UrlValidationResult.Valid) {
            return@withContext MetadataExtractionResult.Error(
                DownloadErrorType.INVALID_URL,
                (validation as? UrlValidationResult.Invalid)?.reason
            )
        }
        val url = validation.normalizedUrl
        val host = validation.host

        try {
            // Try HEAD first; fall back to ranged GET if server rejects HEAD
            val headProbe = probeHeaders(url)
            if (headProbe.errorType != null) {
                return@withContext MetadataExtractionResult.Error(headProbe.errorType, headProbe.errorDetail)
            }

            val finalUrl = headProbe.finalUrl
            val finalHost = finalUrl.toHttpUrlOrNull()?.host ?: host
            val mimeType = headProbe.contentType.substringBefore(';').trim().lowercase()
            val lowerUrl = finalUrl.substringBefore('?').lowercase()

            when {
                isHlsManifest(mimeType, lowerUrl) -> inspectHls(finalUrl, finalHost)
                mimeType == "text/html" || mimeType == "application/xhtml+xml" -> inspectHtmlPage(finalUrl, finalHost)
                else -> buildDirectFileMetadata(finalUrl, finalHost, headProbe)
            }
        } catch (e: Exception) {
            val classified = DownloadErrorClassifier.classifyThrowable(e)
            MetadataExtractionResult.Error(classified.type, classified.detail)
        }
    }

    private data class ProbeResult(
        val finalUrl: String = "",
        val contentType: String = "application/octet-stream",
        val contentLength: Long = -1L,
        val acceptRanges: Boolean = false,
        val contentDisposition: String? = null,
        val etag: String? = null,
        val lastModified: String? = null,
        val errorType: DownloadErrorType? = null,
        val errorDetail: String? = null
    )

    private fun probeHeaders(url: String): ProbeResult {
        val headReq = Request.Builder().url(url).head().build()
        httpClient.newCall(headReq).execute().use { resp ->
            if (resp.isSuccessful) {
                return extractProbe(resp.request.url.toString(), resp)
            }
            if (resp.code == 401 || resp.code == 403) {
                // Some CDNs block HEAD but allow GET; double check with 1-byte GET
            } else if (resp.code != 405 && resp.code != 400 && resp.code != 501) {
                return ProbeResult(
                    errorType = DownloadErrorClassifier.classifyHttpCode(resp.code),
                    errorDetail = "HTTP ${resp.code}"
                )
            }
        }

        val getReq = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-0")
            .get()
            .build()

        httpClient.newCall(getReq).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                return ProbeResult(
                    errorType = DownloadErrorClassifier.classifyHttpCode(resp.code),
                    errorDetail = "HTTP ${resp.code}"
                )
            }
            val isPartial = resp.code == 206
            val contentRange = resp.header("Content-Range")
            val totalFromRange = contentRange?.substringAfter('/', "")?.trim()?.toLongOrNull()
            val rawLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
            val effectiveLength = if (isPartial && totalFromRange != null) totalFromRange else rawLength
            val acceptRangesHeader = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
            val contentType = resp.header("Content-Type") ?: "application/octet-stream"
            return ProbeResult(
                finalUrl = resp.request.url.toString(),
                contentType = contentType,
                contentLength = effectiveLength,
                acceptRanges = isPartial || acceptRangesHeader,
                contentDisposition = resp.header("Content-Disposition"),
                etag = resp.header("ETag"),
                lastModified = resp.header("Last-Modified")
            )
        }
    }

    private fun extractProbe(finalUrl: String, resp: okhttp3.Response): ProbeResult {
        val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
        return ProbeResult(
            finalUrl = finalUrl,
            contentType = resp.header("Content-Type") ?: "application/octet-stream",
            contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L,
            acceptRanges = acceptRanges,
            contentDisposition = resp.header("Content-Disposition"),
            etag = resp.header("ETag"),
            lastModified = resp.header("Last-Modified")
        )
    }

    private fun buildDirectFileMetadata(
        url: String,
        host: String,
        probe: ProbeResult
    ): MetadataExtractionResult {
        val mime = probe.contentType.substringBefore(';').trim().ifBlank { "application/octet-stream" }
        val fileName = detectFileName(url, probe.contentDisposition, mime)
        val ext = fileName.substringAfterLast('.', "").lowercase().ifBlank { extensionForMime(mime) }
        val isAudioOnly = mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "wav", "flac")
        val title = fileName.substringBeforeLast('.')

        val format = MediaFormatOption(
            id = "direct_${UUID.randomUUID().toString().take(8)}",
            url = url,
            label = "${ext.uppercase().ifBlank { "FILE" }} • ${if (isAudioOnly) "Audio" else "Direct"}",
            qualityLabel = if (probe.acceptRanges) "Original (Resumable)" else "Original",
            extension = ext.ifBlank { "bin" },
            mimeType = mime,
            contentLength = probe.contentLength,
            isAudioOnly = isAudioOnly,
            isHls = false,
            supportsRange = probe.acceptRanges
        )

        return MetadataExtractionResult.Success(
            MediaMetadata(
                sourceUrl = url,
                title = title,
                detectedFileName = fileName,
                detectedMimeType = mime,
                contentLength = probe.contentLength,
                thumbnailUrl = if (mime.startsWith("image/")) url else null,
                host = host,
                isDirectFile = true,
                acceptRanges = probe.acceptRanges,
                etag = probe.etag,
                lastModified = probe.lastModified,
                formats = listOf(format)
            )
        )
    }

    private fun inspectHls(url: String, host: String): MetadataExtractionResult {
        val req = Request.Builder().url(url).get().build()
        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                return MetadataExtractionResult.Error(
                    DownloadErrorClassifier.classifyHttpCode(resp.code),
                    "HTTP ${resp.code}"
                )
            }
            readBodySafely(resp, 512 * 1024)
        }

        if (containsEncryptionKeyTag(body)) {
            return MetadataExtractionResult.Error(
                DownloadErrorType.DRM_PROTECTED,
                "Encrypted HLS playlist is not supported"
            )
        }

        if (body.contains("#EXT-X-STREAM-INF")) {
            val variants = parseHlsMasterPlaylist(body, url)
            if (variants.isEmpty()) {
                return MetadataExtractionResult.Error(DownloadErrorType.UNSUPPORTED_SITE, "Empty HLS master playlist")
            }
            val formats = variants.sortedByDescending { it.bandwidthBps ?: 0L }.mapIndexed { idx, v ->
                val quality = v.resolution ?: v.bandwidthBps?.let { "${it / 1000} kbps" } ?: "Stream ${idx + 1}"
                MediaFormatOption(
                    id = "hls_$idx",
                    url = v.url,
                    label = "HLS • $quality",
                    qualityLabel = quality,
                    extension = "ts",
                    mimeType = "video/mp2t",
                    contentLength = -1L,
                    isHls = true,
                    bitrateBps = v.bandwidthBps,
                    resolution = v.resolution
                )
            }
            val baseName = UrlValidator.sanitizeFileName(
                url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.'),
                "hls_video"
            )
            return MetadataExtractionResult.Success(
                MediaMetadata(
                    sourceUrl = url,
                    title = baseName,
                    detectedFileName = "$baseName.ts",
                    detectedMimeType = "video/mp2t",
                    host = host,
                    isDirectFile = false,
                    formats = formats
                )
            )
        }

        val mediaPlaylist = parseHlsMediaPlaylist(body, url)
        if (mediaPlaylist.isEncrypted) {
            return MetadataExtractionResult.Error(
                DownloadErrorType.DRM_PROTECTED,
                "Encrypted HLS stream (#EXT-X-KEY)"
            )
        }
        val baseName = UrlValidator.sanitizeFileName(
            url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.'),
            "hls_stream"
        )
        return MetadataExtractionResult.Success(
            MediaMetadata(
                sourceUrl = url,
                title = baseName,
                detectedFileName = "$baseName.ts",
                detectedMimeType = "video/mp2t",
                durationSeconds = mediaPlaylist.totalDurationSeconds.takeIf { it > 0L },
                host = host,
                isDirectFile = false,
                formats = listOf(
                    MediaFormatOption(
                        id = "hls_default",
                        url = url,
                        label = "HLS Stream (TS)",
                        qualityLabel = "${mediaPlaylist.segmentUrls.size} seg",
                        extension = "ts",
                        mimeType = "video/mp2t",
                        isHls = true
                    )
                )
            )
        )
    }

    private fun inspectHtmlPage(url: String, host: String): MetadataExtractionResult {
        val req = Request.Builder().url(url).get().build()
        val html = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                return MetadataExtractionResult.Error(
                    DownloadErrorClassifier.classifyHttpCode(resp.code),
                    "HTTP ${resp.code}"
                )
            }
            readBodySafely(resp, 512 * 1024)
        }

        val title = extractMetaContent(html, "og:title")
            ?: extractMetaContent(html, "twitter:title")
            ?: Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)?.let { decodeHtmlEntities(it).trim() }
            ?: host

        val thumbnailRaw = extractMetaContent(html, "og:image")
            ?: extractMetaContent(html, "twitter:image")
        val thumbnailUrl = thumbnailRaw?.let { resolveRelativeUrl(url, it) }

        val durationSeconds = extractJsonLdDuration(html)

        // Check for DRM indicators without attempting bypass
        val lowerHtml = html.lowercase()
        val hasDrmMarkers = lowerHtml.contains("com.widevine.alpha") ||
            lowerHtml.contains("fairplay") ||
            lowerHtml.contains("playready")

        val discoveredUrls = linkedMapOf<String, String>() // url -> mime hint

        // Open Graph & Twitter video/audio tags
        listOf("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream").forEach { key ->
            extractMetaContent(html, key)?.let { raw ->
                resolveRelativeUrl(url, raw)?.let { resolved ->
                    if (looksLikeMediaUrl(resolved)) discoveredUrls.putIfAbsent(resolved, "video/mp4")
                }
            }
        }
        extractMetaContent(html, "og:audio")?.let { raw ->
            resolveRelativeUrl(url, raw)?.let { resolved ->
                if (looksLikeMediaUrl(resolved)) discoveredUrls.putIfAbsent(resolved, "audio/mpeg")
            }
        }

        // <video>, <audio>, <source> tags
        val mediaTagRegex = Regex("""<(?:video|audio|source)\b[^>]*\bsrc=["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
        mediaTagRegex.findAll(html).forEach { match ->
            val tag = match.value
            val src = decodeHtmlEntities(match.groupValues[1])
            val resolved = resolveRelativeUrl(url, src) ?: return@forEach
            val typeAttr = Regex("""type=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(tag)?.groupValues?.getOrNull(1)
            discoveredUrls.putIfAbsent(resolved, typeAttr ?: inferMimeFromUrl(resolved))
        }

        // JSON-LD contentUrl
        Regex(""""contentUrl"\s*:\s*"([^"]+)"""").findAll(html).forEach { match ->
            val raw = match.groupValues[1].replace("\\/", "/")
            resolveRelativeUrl(url, raw)?.let { resolved ->
                if (looksLikeMediaUrl(resolved)) {
                    discoveredUrls.putIfAbsent(resolved, inferMimeFromUrl(resolved))
                }
            }
        }

        val formats = discoveredUrls.entries.take(12).mapIndexed { idx, (mediaUrl, mimeHint) ->
            val ext = mediaUrl.substringBefore('?').substringAfterLast('.', "").lowercase()
                .ifBlank { extensionForMime(mimeHint) }
            val isHls = isHlsManifest(mimeHint, mediaUrl.lowercase())
            val isAudio = mimeHint.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "wav")
            MediaFormatOption(
                id = "extracted_$idx",
                url = mediaUrl,
                label = when {
                    isHls -> "HLS Stream"
                    isAudio -> "${ext.uppercase()} Audio"
                    else -> "${ext.uppercase().ifBlank { "VIDEO" }} Video"
                },
                qualityLabel = if (isHls) "Adaptive" else if (isAudio) "Audio" else "Direct",
                extension = if (isHls) "ts" else ext.ifBlank { "mp4" },
                mimeType = if (isHls) "video/mp2t" else mimeHint,
                isAudioOnly = isAudio,
                isHls = isHls
            )
        }

        val safeFileName = UrlValidator.sanitizeFileName(title, "web_media") +
            ".${formats.firstOrNull()?.extension ?: "mp4"}"

        val noticeType = when {
            formats.isEmpty() && hasDrmMarkers -> DownloadErrorType.DRM_PROTECTED
            formats.isEmpty() -> DownloadErrorType.UNSUPPORTED_SITE
            else -> null
        }

        return MetadataExtractionResult.Success(
            MediaMetadata(
                sourceUrl = url,
                title = title,
                detectedFileName = safeFileName,
                detectedMimeType = formats.firstOrNull()?.mimeType ?: "video/mp4",
                thumbnailUrl = thumbnailUrl,
                durationSeconds = durationSeconds,
                host = host,
                isDirectFile = false,
                formats = formats,
                noticeType = noticeType
            )
        )
    }

    fun fetchAndParseHlsMediaPlaylist(playlistUrl: String): HlsMediaPlaylist {
        val req = Request.Builder().url(playlistUrl).get().build()
        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HLS HTTP ${resp.code}")
            readBodySafely(resp, 2 * 1024 * 1024)
        }
        return parseHlsMediaPlaylist(body, playlistUrl)
    }

    companion object {
        fun isHlsManifest(mimeType: String, lowerUrl: String): Boolean {
            return mimeType.contains("mpegurl") || lowerUrl.endsWith(".m3u8")
        }

        fun parseHlsMasterPlaylist(content: String, baseUrl: String): List<HlsVariant> {
            val lines = content.lineSequence().map { it.trim() }.toList()
            val variants = mutableListOf<HlsVariant>()
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    val res = Regex("""RESOLUTION=(\d+x\d+)""").find(line)?.groupValues?.getOrNull(1)
                    val codecs = Regex("""CODECS="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    var j = i + 1
                    while (j < lines.size && (lines[j].isEmpty() || lines[j].startsWith("#"))) j++
                    if (j < lines.size) {
                        resolveRelativeUrl(baseUrl, lines[j])?.let { resolved ->
                            variants.add(HlsVariant(resolved, bw, res, codecs))
                        }
                    }
                    i = j
                }
                i++
            }
            return variants
        }

        fun containsEncryptionKeyTag(content: String): Boolean =
            content.lineSequence().map { it.trim() }.any { line ->
                (line.startsWith("#EXT-X-KEY:", ignoreCase = true) ||
                    line.startsWith("#EXT-X-SESSION-KEY:", ignoreCase = true)) &&
                    isEncryptionKeyTag(line)
            }

        private fun isEncryptionKeyTag(line: String): Boolean {
            val method = Regex("""(?:^|,)\\s*METHOD\\s*=\\s*([^,\\s]+)""", RegexOption.IGNORE_CASE)
                .find(line)?.groupValues?.getOrNull(1)
                ?: return true // Treat malformed key declarations as encrypted.
            return !method.equals("NONE", ignoreCase = true)
        }

        fun parseHlsMediaPlaylist(content: String, baseUrl: String): HlsMediaPlaylist {
            val lines = content.lineSequence().map { it.trim() }.toList()
            val segments = mutableListOf<String>()
            var totalDuration = 0.0
            var encrypted = false

            for (line in lines) {
                when {
                    line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                        if (isEncryptionKeyTag(line)) encrypted = true
                    }
                    line.startsWith("#EXTINF:") -> {
                        val secs = line.removePrefix("#EXTINF:").substringBefore(',').toDoubleOrNull()
                        if (secs != null) totalDuration += secs
                    }
                    line.isNotEmpty() && !line.startsWith("#") -> {
                        resolveRelativeUrl(baseUrl, line)?.let { segments.add(it) }
                    }
                }
            }
            return HlsMediaPlaylist(
                segmentUrls = segments,
                totalDurationSeconds = totalDuration.toLong(),
                isEncrypted = encrypted
            )
        }

        fun detectFileName(url: String, contentDisposition: String?, mimeType: String): String {
            if (!contentDisposition.isNullOrBlank()) {
                val utf8Match = Regex("""filename\*\s*=\s*UTF-8''([^;\s]+)""", RegexOption.IGNORE_CASE)
                    .find(contentDisposition)?.groupValues?.getOrNull(1)
                if (!utf8Match.isNullOrBlank()) {
                    return UrlValidator.sanitizeFileName(utf8Match)
                }
                val stdMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
                    .find(contentDisposition)?.groupValues?.getOrNull(1)
                if (!stdMatch.isNullOrBlank()) {
                    return UrlValidator.sanitizeFileName(stdMatch)
                }
            }

            val fromUrl = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
            val sanitized = UrlValidator.sanitizeFileName(fromUrl, "download")
            val hasExtension = sanitized.contains('.') && sanitized.substringAfterLast('.').length in 1..6
            return if (hasExtension) {
                sanitized
            } else {
                val ext = extensionForMime(mimeType)
                if (ext.isNotBlank()) "$sanitized.$ext" else sanitized
            }
        }

        fun extensionForMime(mimeType: String): String = when (mimeType.substringBefore(';').trim().lowercase()) {
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "video/quicktime" -> "mov"
            "video/mp2t" -> "ts"
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/x-m4a" -> "m4a"
            "audio/aac" -> "aac"
            "audio/ogg" -> "ogg"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/flac" -> "flac"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            else -> ""
        }

        private fun inferMimeFromUrl(url: String): String {
            val ext = url.substringBefore('?').substringAfterLast('.', "").lowercase()
            return when (ext) {
                "mp4" -> "video/mp4"
                "webm" -> "video/webm"
                "mkv" -> "video/x-matroska"
                "m3u8" -> "application/vnd.apple.mpegurl"
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                "ogg" -> "audio/ogg"
                "wav" -> "audio/wav"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "pdf" -> "application/pdf"
                else -> "application/octet-stream"
            }
        }

        private fun looksLikeMediaUrl(url: String): Boolean {
            val clean = url.substringBefore('?').lowercase()
            return listOf(".mp4", ".webm", ".mkv", ".mov", ".m3u8", ".mp3", ".m4a", ".aac", ".ogg", ".wav", ".flac")
                .any { clean.endsWith(it) }
        }

        private fun resolveRelativeUrl(baseUrl: String, candidate: String): String? {
            val cleaned = candidate.trim()
            if (cleaned.isEmpty()) return null
            val base = baseUrl.toHttpUrlOrNull() ?: return null
            val resolved = base.resolve(cleaned)?.toString() ?: return null
            return (UrlValidator.validate(resolved) as? UrlValidationResult.Valid)?.normalizedUrl
        }

        private fun extractMetaContent(html: String, propertyName: String): String? {
            val escaped = Regex.escape(propertyName)
            val pattern1 = Regex(
                """<meta[^>]+(?:property|name)=["']$escaped["'][^>]+content=["']([^"']+)["']""",
                RegexOption.IGNORE_CASE
            )
            val pattern2 = Regex(
                """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']$escaped["']""",
                RegexOption.IGNORE_CASE
            )
            val raw = pattern1.find(html)?.groupValues?.getOrNull(1)
                ?: pattern2.find(html)?.groupValues?.getOrNull(1)
            return raw?.let { decodeHtmlEntities(it).trim() }?.takeIf { it.isNotEmpty() }
        }

        private fun extractJsonLdDuration(html: String): Long? {
            val iso = Regex(""""duration"\s*:\s*"PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?"""", RegexOption.IGNORE_CASE)
                .find(html) ?: return null
            val h = iso.groupValues[1].toLongOrNull() ?: 0L
            val m = iso.groupValues[2].toLongOrNull() ?: 0L
            val s = iso.groupValues[3].toLongOrNull() ?: 0L
            return (h * 3600L + m * 60L + s).takeIf { it > 0L }
        }

        private fun decodeHtmlEntities(value: String): String {
            return value
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        }

        private fun readBodySafely(resp: okhttp3.Response, maxBytes: Int): String {
            val source = resp.body?.source() ?: return ""
            source.request(maxBytes.toLong())
            val available = source.buffer.size.coerceAtMost(maxBytes.toLong())
            return source.buffer.readUtf8(available)
        }
    }
}
