package com.example

import com.example.core.common.DownloadErrorClassifier
import com.example.core.common.Formatters
import com.example.core.common.UrlValidationResult
import com.example.core.common.UrlValidator
import com.example.domain.model.AppLanguage
import com.example.domain.model.DownloadErrorType
import com.example.downloadengine.RangeSupport
import com.example.mediaprocessing.MediaExtractorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class MediaDownloaderUnitTest {

    @Test
    fun `url validator accepts valid http and https links and rejects dangerous schemes`() {
        val validHttps = UrlValidator.validate("https://example.com/media/video.mp4?token=1")
        assertTrue(validHttps is UrlValidationResult.Valid)

        val autoScheme = UrlValidator.validate("www.example.com/file.zip")
        assertTrue(autoScheme is UrlValidationResult.Valid)
        assertTrue((autoScheme as UrlValidationResult.Valid).normalizedUrl.startsWith("https://"))

        assertTrue(UrlValidator.validate("javascript:alert(1)") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("file:///etc/passwd") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("https://example.com/\r\ninjected") is UrlValidationResult.Invalid)
    }

    @Test
    fun `url extractor and filename sanitizer handle messy input safely`() {
        val extracted = UrlValidator.extractFirstUrlFromText("Check this video: https://cdn.example.org/a.mp4, thanks!")
        assertEquals("https://cdn.example.org/a.mp4", extracted)

        val clean = UrlValidator.sanitizeFileName("../../evil:video*name?.mp4")
        assertEquals("evil_video_name_.mp4", clean)
    }

    @Test
    fun `content range parsing and HTTP 206 validation are strict`() {
        val parsed = RangeSupport.parseContentRange("bytes 100-199/1000")
        assertNotNull(parsed)
        assertEquals(100L, parsed!!.start)
        assertEquals(199L, parsed.end)
        assertEquals(1000L, parsed.totalLength)

        assertTrue(RangeSupport.isValidPartialResponse(206, "bytes 100-199/1000", 100L, 199L))
        assertFalse(RangeSupport.isValidPartialResponse(200, "bytes 100-199/1000", 100L, 199L))
        assertFalse(RangeSupport.isValidPartialResponse(206, "bytes 0-199/1000", 100L, 199L))
        assertNull(RangeSupport.parseContentRange("bytes 200-100/1000"))
        assertNull(RangeSupport.parseContentRange("bytes 0-1000/1000"))
    }

    @Test
    fun `segment planner creates contiguous non-overlapping coverage`() {
        val segments = RangeSupport.planSegments(totalBytes = 1003L, desiredSegments = 4)
        assertEquals(4, segments.size)
        assertEquals(0L, segments.first().start)
        assertEquals(1002L, segments.last().end)
        for (i in 0 until segments.lastIndex) {
            assertEquals(segments[i].end + 1L, segments[i + 1].start)
        }
        assertEquals(1003L, segments.sumOf { it.expectedLength })
    }

    @Test
    fun `hls master and encrypted media playlists are parsed accurately`() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            low/prog.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720
            https://cdn.example.com/hd/prog.m3u8
        """.trimIndent()

        val variants = MediaExtractorEngine.parseHlsMasterPlaylist(master, "https://cdn.example.com/master.m3u8")
        assertEquals(2, variants.size)
        assertEquals("https://cdn.example.com/low/prog.m3u8", variants[0].url)
        assertEquals("1280x720", variants[1].resolution)

        val encrypted = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://keys.example.com/k"
            #EXTINF:4.0,
            seg0.ts
        """.trimIndent()
        val media = MediaExtractorEngine.parseHlsMediaPlaylist(encrypted, "https://cdn.example.com/live/index.m3u8")
        assertTrue(media.isEncrypted)
        assertEquals(1, media.segmentUrls.size)
    }

    @Test
    fun `hls session encryption keys are rejected but METHOD NONE is allowed`() {
        val encryptedMaster = """
            #EXTM3U
            #EXT-X-SESSION-KEY:METHOD=SAMPLE-AES,URI="skd://sample"
            #EXT-X-STREAM-INF:BANDWIDTH=1000000
            variant.m3u8
        """.trimIndent()
        assertTrue(MediaExtractorEngine.containsEncryptionKeyTag(encryptedMaster))

        val clearPlaylist = """
            #EXTM3U
            #EXT-X-KEY:METHOD=NONE
            #EXTINF:4.0,
            segment.ts
        """.trimIndent()
        assertFalse(MediaExtractorEngine.containsEncryptionKeyTag(clearPlaylist))
        assertFalse(MediaExtractorEngine.parseHlsMediaPlaylist(clearPlaylist, "https://cdn.example.com/list.m3u8").isEncrypted)
    }

    @Test
    fun `filename detection prefers content disposition utf8 name`() {
        val name = MediaExtractorEngine.detectFileName(
            url = "https://example.com/dl?id=123",
            contentDisposition = "attachment; filename*=UTF-8''sample%20movie.mp4",
            mimeType = "video/mp4"
        )
        assertEquals("sample movie.mp4", name)
    }

    @Test
    fun `error classifier maps network and storage exceptions accurately`() {
        assertEquals(
            DownloadErrorType.DNS_FAILURE,
            DownloadErrorClassifier.classifyThrowable(UnknownHostException("no host")).type
        )
        assertEquals(
            DownloadErrorType.TIMEOUT,
            DownloadErrorClassifier.classifyThrowable(SocketTimeoutException("timeout")).type
        )
        assertEquals(
            DownloadErrorType.INSUFFICIENT_STORAGE,
            DownloadErrorClassifier.classifyThrowable(IOException("write failed: ENOSPC (No space left on device)")).type
        )
        assertEquals(DownloadErrorType.UNAUTHORIZED, DownloadErrorClassifier.classifyHttpCode(403))
        assertEquals(DownloadErrorType.RANGE_NOT_SUPPORTED, DownloadErrorClassifier.classifyHttpCode(416))
    }

    @Test
    fun `formatters produce accurate Persian and English outputs`() {
        assertEquals("۵۰٪", Formatters.formatPercent(0.5f, AppLanguage.PERSIAN))
        assertEquals("50%", Formatters.formatPercent(0.5f, AppLanguage.ENGLISH))
        assertEquals("1.0 MB", Formatters.formatBytes(1024L * 1024L, AppLanguage.ENGLISH))
        assertEquals("۱.۰ مگابایت", Formatters.formatBytes(1024L * 1024L, AppLanguage.PERSIAN))
        assertEquals("۰۲:۰۵", Formatters.formatDuration(125L, AppLanguage.PERSIAN))
        assertEquals(10L, Formatters.computeEtaSeconds(1000L, 100L))
    }
}
