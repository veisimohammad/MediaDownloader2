package com.example.core.storage

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.core.common.UrlValidator
import com.example.domain.model.DownloadItem
import java.io.File
import java.io.FileInputStream
import java.io.IOException

data class SavedFileResult(
    val filePath: String?,
    val contentUri: String?,
    val finalFileName: String
)

class StorageManager(
    private val context: Context
) {
    fun getDefaultDownloadsDir(): File {
        val external = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val dir = external ?: File(context.filesDir, "downloads")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getTempSegmentsDir(downloadId: String? = null): File {
        val root = File(context.cacheDir, "temp_downloads")
        val target = if (downloadId != null) File(root, downloadId) else root
        if (!target.exists()) {
            target.mkdirs()
        }
        return target
    }

    fun getAvailableBytes(): Long = runCatching {
        val stat = StatFs(getDefaultDownloadsDir().absolutePath)
        stat.availableBlocksLong * stat.blockSizeLong
    }.getOrDefault(0L)

    fun hasEnoughSpace(requiredBytes: Long): Boolean {
        if (requiredBytes <= 0L) return getAvailableBytes() > 10L * 1024L * 1024L
        val safetyBuffer = 10L * 1024L * 1024L // 10 MB cushion
        return getAvailableBytes() >= requiredBytes + safetyBuffer
    }

    fun resolveUniqueFile(directory: File, desiredName: String): File {
        if (!directory.exists()) directory.mkdirs()
        val sanitized = UrlValidator.sanitizeFileName(desiredName)
        var candidate = File(directory, sanitized)
        if (!candidate.exists()) return candidate

        val dotIndex = sanitized.lastIndexOf('.')
        val base = if (dotIndex > 0) sanitized.substring(0, dotIndex) else sanitized
        val ext = if (dotIndex > 0) sanitized.substring(dotIndex) else ""

        var counter = 1
        while (candidate.exists() && counter < 10_000) {
            candidate = File(directory, "${base}_($counter)$ext")
            counter++
        }
        return candidate
    }

    fun isTreeUriAccessible(treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        return runCatching {
            val uri = Uri.parse(treeUriString)
            val perms = context.contentResolver.persistedUriPermissions
            perms.any { it.uri == uri && it.isWritePermission }
        }.getOrDefault(false)
    }

    fun exportToCustomTreeOrDefault(
        tempOutputFile: File,
        desiredFileName: String,
        mimeType: String,
        customTreeUri: String?
    ): SavedFileResult {
        val sanitized = UrlValidator.sanitizeFileName(desiredFileName)
        if (!customTreeUri.isNullOrBlank() && isTreeUriAccessible(customTreeUri)) {
            val treeUri = Uri.parse(customTreeUri)
            val safResult = runCatching {
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val createdUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    mimeType.ifBlank { "application/octet-stream" },
                    sanitized
                ) ?: throw IOException("Failed to create SAF document")

                context.contentResolver.openOutputStream(createdUri)?.use { out ->
                    FileInputStream(tempOutputFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IOException("Failed to open SAF output stream")

                tempOutputFile.delete()
                SavedFileResult(
                    filePath = null,
                    contentUri = createdUri.toString(),
                    finalFileName = sanitized
                )
            }.getOrNull()
            if (safResult != null) return safResult
        }

        // Save into app-external Downloads folder (scoped storage compliant, no permissions needed)
        val targetFile = resolveUniqueFile(getDefaultDownloadsDir(), sanitized)
        if (tempOutputFile.absolutePath != targetFile.absolutePath) {
            if (!tempOutputFile.renameTo(targetFile)) {
                tempOutputFile.copyTo(targetFile, overwrite = true)
                tempOutputFile.delete()
            }
        }

        val providerUri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            ).toString()
        }.getOrNull()

        return SavedFileResult(
            filePath = targetFile.absolutePath,
            contentUri = providerUri,
            finalFileName = targetFile.name
        )
    }

    /**
     * Optional helper to also copy a file into public MediaStore Downloads on Android 10+.
     * Uses zero permissions.
     */
    fun copyToPublicDownloads(sourceFile: File, displayName: String, mimeType: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, UrlValidator.sanitizeFileName(displayName))
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }

    fun doesDownloadFileExist(item: DownloadItem): Boolean {
        if (!item.filePath.isNullOrBlank()) {
            val file = File(item.filePath)
            if (file.exists() && file.length() > 0L) return true
        }
        if (!item.contentUri.isNullOrBlank()) {
            val uri = Uri.parse(item.contentUri)
            return if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                runCatching {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
                }.getOrDefault(false)
            } else {
                false
            }
        }
        return false
    }

    fun deleteDownloadArtifacts(downloadId: String, filePath: String?, contentUri: String?, deleteFinalFile: Boolean) {
        // Delete temp segment folder
        runCatching {
            val tempDir = File(File(context.cacheDir, "temp_downloads"), downloadId)
            if (tempDir.exists()) tempDir.deleteRecursively()
        }
        if (deleteFinalFile) {
            if (!filePath.isNullOrBlank()) {
                runCatching { File(filePath).delete() }
            }
            if (!contentUri.isNullOrBlank()) {
                val uri = Uri.parse(contentUri)
                if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                    runCatching { context.contentResolver.delete(uri, null, null) }
                }
            }
        }
    }

    fun cleanupAllTempFiles(activeDownloadIds: Set<String>): Long {
        var reclaimed = 0L
        val tempRoot = File(context.cacheDir, "temp_downloads")
        if (!tempRoot.exists()) return 0L
        tempRoot.listFiles()?.forEach { child ->
            if (child.name !in activeDownloadIds) {
                reclaimed += folderSize(child)
                child.deleteRecursively()
            }
        }
        return reclaimed
    }

    fun buildOpenFileIntent(item: DownloadItem): Intent? {
        val uri: Uri = when {
            !item.filePath.isNullOrBlank() && File(item.filePath).exists() -> {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(item.filePath)
                )
            }
            !item.contentUri.isNullOrBlank() -> Uri.parse(item.contentUri)
            else -> return null
        }
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun getDisplayNameForTreeUri(treeUri: Uri): String {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            docId.substringAfterLast(':').ifBlank { docId }
        }.getOrDefault(treeUri.lastPathSegment ?: "Selected Folder")
    }

    fun getFileDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "media_file"
    }

    private fun folderSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }
}
