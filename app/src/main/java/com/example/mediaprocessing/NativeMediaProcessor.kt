package com.example.mediaprocessing

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.core.common.UrlValidator
import com.example.core.storage.SavedFileResult
import com.example.core.storage.StorageManager
import com.example.domain.model.DownloadErrorType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

sealed interface LocalProcessingResult {
    data class Success(val savedFile: SavedFileResult) : LocalProcessingResult
    data class Failure(val errorType: DownloadErrorType, val message: String) : LocalProcessingResult
}

/**
 * Zero-bloat native Android media processor using MediaExtractor + MediaMuxer.
 * Works natively across all CPU architectures (arm64-v8a, armeabi-v7a, x86_64, x86)
 * without requiring dynamic code loading or external FFmpeg binaries.
 */
class NativeMediaProcessor(
    private val context: Context,
    private val storageManager: StorageManager
) {
    suspend fun extractAudioToM4a(
        videoUri: Uri,
        desiredNameWithoutExt: String,
        customTreeUri: String?,
        onProgress: (Float) -> Unit
    ): LocalProcessingResult = withContext(Dispatchers.IO) {
        val tempFile = File(storageManager.getTempSegmentsDir(), "extract_${System.currentTimeMillis()}.m4a")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(context, videoUri, null)
            val audioTrackIndex = findTrackIndex(extractor, "audio/")
                ?: return@withContext LocalProcessingResult.Failure(
                    DownloadErrorType.PROCESSING_ERROR,
                    "No audio track found in video"
                )
            extractor.selectTrack(audioTrackIndex)
            val format = extractor.getTrackFormat(audioTrackIndex)
            val durationUs = format.getLongSafe(MediaFormat.KEY_DURATION)
            val bufferSize = format.getIntSafe(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrack = muxer.addTrack(format)
            muxer.start()

            copySamples(extractor, muxer, outTrack, durationUs, bufferSize, 0f, 1f, onProgress)

            muxer.stop()
            muxer.release()
            muxer = null
            extractor.release()

            val fileName = "${UrlValidator.sanitizeFileName(desiredNameWithoutExt, "extracted_audio")}.m4a"
            val saved = storageManager.exportToCustomTreeOrDefault(tempFile, fileName, "audio/mp4", customTreeUri)
            LocalProcessingResult.Success(saved)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            LocalProcessingResult.Failure(
                DownloadErrorType.PROCESSING_ERROR,
                e.message ?: "Audio extraction failed"
            )
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    suspend fun mergeVideoAndAudioToMp4(
        videoUri: Uri,
        audioUri: Uri,
        desiredNameWithoutExt: String,
        customTreeUri: String?,
        onProgress: (Float) -> Unit
    ): LocalProcessingResult = withContext(Dispatchers.IO) {
        val tempFile = File(storageManager.getTempSegmentsDir(), "merge_${System.currentTimeMillis()}.mp4")
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(context, videoUri, null)
            audioExtractor.setDataSource(context, audioUri, null)

            val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
                ?: return@withContext LocalProcessingResult.Failure(
                    DownloadErrorType.PROCESSING_ERROR,
                    "No video track found in selected video file"
                )
            val audioTrackIdx = findTrackIndex(audioExtractor, "audio/")
                ?: return@withContext LocalProcessingResult.Failure(
                    DownloadErrorType.PROCESSING_ERROR,
                    "No audio track found in selected audio file"
                )

            videoExtractor.selectTrack(videoTrackIdx)
            audioExtractor.selectTrack(audioTrackIdx)

            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)
            val audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)

            val videoDurationUs = videoFormat.getLongSafe(MediaFormat.KEY_DURATION)
            val audioDurationUs = audioFormat.getLongSafe(MediaFormat.KEY_DURATION)

            val videoBufSize = videoFormat.getIntSafe(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(1024 * 1024)
            val audioBufSize = audioFormat.getIntSafe(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            copySamples(videoExtractor, muxer, outVideoTrack, videoDurationUs, videoBufSize, 0f, 0.7f, onProgress)
            copySamples(audioExtractor, muxer, outAudioTrack, audioDurationUs, audioBufSize, 0.7f, 1.0f, onProgress)

            muxer.stop()
            muxer.release()
            muxer = null

            val fileName = "${UrlValidator.sanitizeFileName(desiredNameWithoutExt, "merged_video")}.mp4"
            val saved = storageManager.exportToCustomTreeOrDefault(tempFile, fileName, "video/mp4", customTreeUri)
            LocalProcessingResult.Success(saved)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            LocalProcessingResult.Failure(
                DownloadErrorType.PROCESSING_ERROR,
                e.message ?: "Muxing failed (ensure MP4/H.264/AAC compatible inputs)"
            )
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private suspend fun copySamples(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        outputTrackIndex: Int,
        durationUs: Long,
        bufferSize: Int,
        progressStart: Float,
        progressEnd: Float,
        onProgress: (Float) -> Unit
    ) {
        val buffer = ByteBuffer.allocateDirect(bufferSize)
        val bufferInfo = MediaCodec.BufferInfo()
        var lastReported = -1

        while (true) {
            coroutineContext.ensureActive()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break

            bufferInfo.offset = 0
            bufferInfo.size = sampleSize
            bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
            bufferInfo.flags = extractor.sampleFlags

            muxer.writeSampleData(outputTrackIndex, buffer, bufferInfo)

            if (durationUs > 0L) {
                val localProgress = (bufferInfo.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
                val mapped = progressStart + (progressEnd - progressStart) * localProgress
                val pct = (mapped * 100).toInt()
                if (pct != lastReported) {
                    lastReported = pct
                    onProgress(mapped)
                }
            }

            if (!extractor.advance()) break
        }
        onProgress(progressEnd)
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }

    private fun MediaFormat.getLongSafe(key: String): Long =
        if (containsKey(key)) getLong(key) else 0L

    private fun MediaFormat.getIntSafe(key: String): Int =
        if (containsKey(key)) getInteger(key) else 0
}
