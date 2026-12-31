package com.example.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.storage.StorageManager
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppSettings
import com.example.domain.model.ThemeMode
import com.example.domain.repository.SettingsRepository
import com.example.downloadengine.DownloadEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val downloadEngine: DownloadEngine,
    private val storageManager: StorageManager
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _freeSpaceBytes = MutableStateFlow(storageManager.getAvailableBytes())
    val freeSpaceBytes: StateFlow<Long> = _freeSpaceBytes.asStateFlow()

    private val _lastReclaimedBytes = MutableStateFlow<Long?>(null)
    val lastReclaimedBytes: StateFlow<Long?> = _lastReclaimedBytes.asStateFlow()

    private val _directoryPermissionExpired = MutableStateFlow(false)
    val directoryPermissionExpired: StateFlow<Boolean> = _directoryPermissionExpired.asStateFlow()

    init {
        viewModelScope.launch {
            val current = settingsRepository.settings.first()
            if (!current.customTreeUri.isNullOrBlank() && !storageManager.isTreeUriAccessible(current.customTreeUri)) {
                settingsRepository.setCustomDirectory(null, null)
                _directoryPermissionExpired.value = true
            }
        }
    }

    fun refreshFreeSpace() {
        _freeSpaceBytes.value = storageManager.getAvailableBytes()
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(themeMode) }
    }

    fun setMaxConcurrentDownloads(limit: Int) {
        viewModelScope.launch { settingsRepository.setMaxConcurrentDownloads(limit) }
    }

    fun setSegmentCount(count: Int) {
        viewModelScope.launch { settingsRepository.setSegmentCount(count) }
    }

    fun setAutoRetryCount(retries: Int) {
        viewModelScope.launch { settingsRepository.setAutoRetryCount(retries) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWifiOnlyDownloads(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setNotificationsEnabled(enabled) }
    }

    fun setCustomDirectory(treeUri: Uri) {
        viewModelScope.launch {
            val name = storageManager.getDisplayNameForTreeUri(treeUri)
            settingsRepository.setCustomDirectory(treeUri.toString(), name)
        }
    }

    fun resetCustomDirectory() {
        viewModelScope.launch {
            settingsRepository.setCustomDirectory(null, null)
        }
    }

    fun cleanupTempFiles() {
        viewModelScope.launch {
            val reclaimed = downloadEngine.cleanupTempFiles()
            _lastReclaimedBytes.value = reclaimed
            refreshFreeSpace()
        }
    }

    fun consumeCleanupMessage() {
        _lastReclaimedBytes.value = null
    }

    fun consumePermissionExpiredNotice() {
        _directoryPermissionExpired.value = false
    }
}
