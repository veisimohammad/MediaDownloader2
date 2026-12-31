package com.example.ui.downloads

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.storage.StorageManager
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.MediaProcessingState
import com.example.domain.repository.SettingsRepository
import com.example.downloadengine.DownloadEngine
import com.example.mediaprocessing.LocalProcessingResult
import com.example.mediaprocessing.NativeMediaProcessor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DownloadFilter {
    ALL,
    ACTIVE,
    PAUSED,
    COMPLETED,
    FAILED
}

class DownloadsViewModel(
    private val downloadEngine: DownloadEngine,
    private val nativeMediaProcessor: NativeMediaProcessor,
    private val settingsRepository: SettingsRepository,
    private val storageManager: StorageManager
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(DownloadFilter.ALL)
    val selectedFilter: StateFlow<DownloadFilter> = _selectedFilter.asStateFlow()

    private val _processingState = MutableStateFlow<MediaProcessingState>(MediaProcessingState.Idle)
    val processingState: StateFlow<MediaProcessingState> = _processingState.asStateFlow()

    private var processingJob: Job? = null

    val allDownloads: StateFlow<List<DownloadItem>> = downloadEngine.downloads

    val filteredDownloads: StateFlow<List<DownloadItem>> = combine(
        downloadEngine.downloads,
        _selectedFilter
    ) { items, filter ->
        when (filter) {
            DownloadFilter.ALL -> items
            DownloadFilter.ACTIVE -> items.filter { it.status.isActive }
            DownloadFilter.PAUSED -> items.filter { it.status == DownloadStatus.PAUSED }
            DownloadFilter.COMPLETED -> items.filter { it.status == DownloadStatus.COMPLETED }
            DownloadFilter.FAILED -> items.filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectFilter(filter: DownloadFilter) {
        _selectedFilter.value = filter
    }

    fun pause(id: String) {
        viewModelScope.launch { downloadEngine.pause(id) }
    }

    fun resume(id: String) {
        viewModelScope.launch { downloadEngine.resume(id) }
    }

    fun cancel(id: String) {
        viewModelScope.launch { downloadEngine.cancel(id) }
    }

    fun extractAudio(videoUri: Uri, taskLabel: String) {
        processingJob?.cancel()
        processingJob = viewModelScope.launch {
            val baseName = storageManager.getFileDisplayName(videoUri).substringBeforeLast('.') + "_audio"
            val customTreeUri = settingsRepository.settings.first().customTreeUri
            _processingState.value = MediaProcessingState.Running("extract", taskLabel, 0f)
            when (val result = nativeMediaProcessor.extractAudioToM4a(videoUri, baseName, customTreeUri) { p ->
                _processingState.value = MediaProcessingState.Running("extract", taskLabel, p)
            }) {
                is LocalProcessingResult.Success -> {
                    _processingState.value = MediaProcessingState.Success(
                        outputName = result.savedFile.finalFileName,
                        outputPath = result.savedFile.filePath.orEmpty(),
                        outputUri = result.savedFile.contentUri
                    )
                }
                is LocalProcessingResult.Failure -> {
                    _processingState.value = MediaProcessingState.Failed(result.errorType, result.message)
                }
            }
        }
    }

    fun mergeVideoAndAudio(videoUri: Uri, audioUri: Uri, taskLabel: String) {
        processingJob?.cancel()
        processingJob = viewModelScope.launch {
            val baseName = storageManager.getFileDisplayName(videoUri).substringBeforeLast('.') + "_merged"
            val customTreeUri = settingsRepository.settings.first().customTreeUri
            _processingState.value = MediaProcessingState.Running("merge", taskLabel, 0f)
            when (val result = nativeMediaProcessor.mergeVideoAndAudioToMp4(videoUri, audioUri, baseName, customTreeUri) { p ->
                _processingState.value = MediaProcessingState.Running("merge", taskLabel, p)
            }) {
                is LocalProcessingResult.Success -> {
                    _processingState.value = MediaProcessingState.Success(
                        outputName = result.savedFile.finalFileName,
                        outputPath = result.savedFile.filePath.orEmpty(),
                        outputUri = result.savedFile.contentUri
                    )
                }
                is LocalProcessingResult.Failure -> {
                    _processingState.value = MediaProcessingState.Failed(result.errorType, result.message)
                }
            }
        }
    }

    fun cancelProcessing() {
        processingJob?.cancel()
        _processingState.value = MediaProcessingState.Idle
    }

    fun resetProcessingState() {
        _processingState.value = MediaProcessingState.Idle
    }

    fun getFileName(uri: Uri): String = storageManager.getFileDisplayName(uri)
}
