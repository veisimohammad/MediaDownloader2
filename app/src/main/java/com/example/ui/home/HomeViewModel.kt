package com.example.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.UrlValidationResult
import com.example.core.common.UrlValidator
import com.example.core.network.NetworkMonitor
import com.example.core.network.NetworkStatus
import com.example.domain.model.AppSettings
import com.example.domain.model.DownloadErrorType
import com.example.domain.model.DownloadItem
import com.example.domain.model.MediaFormatOption
import com.example.domain.model.MediaMetadata
import com.example.domain.repository.SettingsRepository
import com.example.downloadengine.DownloadEngine
import com.example.mediaprocessing.MediaExtractorEngine
import com.example.mediaprocessing.MetadataExtractionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val urlInput: String = "",
    val isChecking: Boolean = false,
    val errorType: DownloadErrorType? = null,
    val errorDetail: String? = null,
    val metadata: MediaMetadata? = null,
    val selectedFormatId: String? = null,
    val customFileName: String = "",
    val eventMessage: HomeEvent? = null
)

sealed interface HomeEvent {
    data object DownloadQueued : HomeEvent
    data object WifiOnlyBlocked : HomeEvent
    data object OfflineBlocked : HomeEvent
    data object SharedUrlLoaded : HomeEvent
}

class HomeViewModel(
    private val extractorEngine: MediaExtractorEngine,
    private val downloadEngine: DownloadEngine,
    private val settingsRepository: SettingsRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val activeDownloads: StateFlow<List<DownloadItem>> = downloadEngine.activeItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentDownloads: StateFlow<List<DownloadItem>> = downloadEngine.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val networkStatus: StateFlow<NetworkStatus> = networkMonitor.observeStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), networkMonitor.currentStatus())

    fun onUrlChanged(newUrl: String) {
        _uiState.update {
            it.copy(
                urlInput = newUrl,
                errorType = null,
                errorDetail = null
            )
        }
    }

    fun applySharedUrl(rawText: String) {
        val extracted = UrlValidator.extractFirstUrlFromText(rawText) ?: rawText.trim()
        if (extracted.isNotBlank()) {
            _uiState.update {
                it.copy(
                    urlInput = extracted,
                    errorType = null,
                    errorDetail = null,
                    eventMessage = HomeEvent.SharedUrlLoaded
                )
            }
            checkUrl()
        }
    }

    fun clearInput() {
        _uiState.update {
            HomeUiState()
        }
    }

    fun checkUrl() {
        val input = _uiState.value.urlInput.trim()
        val validation = UrlValidator.validate(input)
        if (validation !is UrlValidationResult.Valid) {
            _uiState.update {
                it.copy(
                    isChecking = false,
                    errorType = DownloadErrorType.INVALID_URL,
                    errorDetail = (validation as? UrlValidationResult.Invalid)?.reason,
                    metadata = null,
                    selectedFormatId = null
                )
            }
            return
        }

        if (!networkMonitor.currentStatus().isConnected) {
            _uiState.update {
                it.copy(
                    isChecking = false,
                    errorType = DownloadErrorType.NO_INTERNET,
                    errorDetail = null,
                    metadata = null
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isChecking = true, errorType = null, errorDetail = null, metadata = null)
            }
            when (val result = extractorEngine.inspectUrl(validation.normalizedUrl)) {
                is MetadataExtractionResult.Success -> {
                    val meta = result.metadata
                    val firstFormat = meta.formats.firstOrNull()
                    _uiState.update {
                        it.copy(
                            isChecking = false,
                            metadata = meta,
                            selectedFormatId = firstFormat?.id,
                            customFileName = meta.detectedFileName,
                            errorType = meta.noticeType,
                            errorDetail = null
                        )
                    }
                }
                is MetadataExtractionResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isChecking = false,
                            errorType = result.errorType,
                            errorDetail = result.detail,
                            metadata = null,
                            selectedFormatId = null
                        )
                    }
                }
            }
        }
    }

    fun selectFormat(format: MediaFormatOption) {
        _uiState.update { state ->
            val currentName = state.metadata?.title ?: "media_download"
            val ext = format.extension.ifBlank { "bin" }
            state.copy(
                selectedFormatId = format.id,
                customFileName = "${UrlValidator.sanitizeFileName(currentName.substringBeforeLast('.'))}.$ext"
            )
        }
    }

    fun startDownload() {
        val state = _uiState.value
        val metadata = state.metadata ?: return
        val format = metadata.formats.firstOrNull { it.id == state.selectedFormatId }
            ?: metadata.formats.firstOrNull()
            ?: return

        viewModelScope.launch {
            val net = networkMonitor.currentStatus()
            if (!net.isConnected) {
                _uiState.update { it.copy(eventMessage = HomeEvent.OfflineBlocked) }
                return@launch
            }
            val settings: AppSettings = settingsRepository.settings.first()
            if (settings.wifiOnlyDownloads && !net.isUnmeteredWifi) {
                _uiState.update { it.copy(eventMessage = HomeEvent.WifiOnlyBlocked) }
                return@launch
            }

            val finalMeta = metadata.copy(
                title = state.customFileName.ifBlank { metadata.detectedFileName }
            )
            downloadEngine.enqueueDownload(finalMeta, format)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            metadata = null,
                            selectedFormatId = null,
                            urlInput = "",
                            eventMessage = HomeEvent.DownloadQueued
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            errorType = DownloadErrorType.INVALID_URL,
                            errorDetail = err.message
                        )
                    }
                }
        }
    }

    fun pauseDownload(id: String) {
        viewModelScope.launch { downloadEngine.pause(id) }
    }

    fun resumeDownload(id: String) {
        viewModelScope.launch { downloadEngine.resume(id) }
    }

    fun cancelDownload(id: String) {
        viewModelScope.launch { downloadEngine.cancel(id) }
    }

    fun consumeEvent() {
        _uiState.update { it.copy(eventMessage = null) }
    }
}
