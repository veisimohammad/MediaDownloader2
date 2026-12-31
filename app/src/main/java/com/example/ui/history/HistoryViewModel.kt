package com.example.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.storage.StorageManager
import com.example.domain.model.DownloadItem
import com.example.domain.repository.DownloadRepository
import com.example.downloadengine.DownloadEngine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryRecord(
    val item: DownloadItem,
    val fileExists: Boolean
)

class HistoryViewModel(
    private val downloadRepository: DownloadRepository,
    private val downloadEngine: DownloadEngine,
    private val storageManager: StorageManager
) : ViewModel() {

    val historyRecords: StateFlow<List<HistoryRecord>> = downloadRepository.observeCompletedDownloads()
        .map { list ->
            list.map { item ->
                HistoryRecord(
                    item = item,
                    fileExists = storageManager.doesDownloadFileExist(item)
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun deleteRecord(id: String, deleteActualFile: Boolean) {
        viewModelScope.launch {
            downloadEngine.deleteRecord(id, deleteFile = deleteActualFile)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            downloadRepository.clearHistory()
        }
    }
}
