package com.example.ui.downloads

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.Formatters
import com.example.core.common.LocalAppStrings
import com.example.core.designsystem.DownloadItemCard
import com.example.core.designsystem.EmptyQueueCard
import com.example.core.designsystem.StatusError
import com.example.core.designsystem.StatusSuccess
import com.example.domain.model.DownloadItem
import com.example.domain.model.MediaProcessingState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel,
    showToolsSheetInitially: Boolean = false,
    onToolsSheetDismissed: () -> Unit = {},
    onOpenFile: (DownloadItem) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val items by viewModel.filteredDownloads.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val processingState by viewModel.processingState.collectAsStateWithLifecycle()
    var showMediaTools by remember(showToolsSheetInitially) { mutableStateOf(showToolsSheetInitially) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(strings.downloadsTitle, style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showMediaTools = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("open_media_tools_fab")
            ) {
                Icon(
                    imageVector = Icons.Outlined.MovieCreation,
                    contentDescription = strings.mediaToolsTitle
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            // Filter chips bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DownloadFilter.entries.forEach { filter ->
                    val label = when (filter) {
                        DownloadFilter.ALL -> strings.filterAll
                        DownloadFilter.ACTIVE -> strings.filterActive
                        DownloadFilter.PAUSED -> strings.filterPaused
                        DownloadFilter.COMPLETED -> strings.filterCompleted
                        DownloadFilter.FAILED -> strings.filterFailed
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (items.isEmpty()) {
                        item(key = "empty_downloads") {
                            EmptyQueueCard(
                                title = strings.emptyDownloadsTitle,
                                subtitle = strings.emptyDownloadsSubtitle,
                                showArtwork = false
                            )
                        }
                    } else {
                        items(items, key = { it.id }) { item ->
                            DownloadItemCard(
                                item = item,
                                onPause = viewModel::pause,
                                onResume = viewModel::resume,
                                onCancel = viewModel::cancel,
                                onOpen = onOpenFile
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMediaTools) {
        MediaToolsBottomSheet(
            viewModel = viewModel,
            processingState = processingState,
            onDismiss = {
                showMediaTools = false
                onToolsSheetDismissed()
            },
            onShowMessage = onShowMessage
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaToolsBottomSheet(
    viewModel: DownloadsViewModel,
    processingState: MediaProcessingState,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var extractVideoUri by remember { mutableStateOf<Uri?>(null) }
    var mergeVideoUri by remember { mutableStateOf<Uri?>(null) }
    var mergeAudioUri by remember { mutableStateOf<Uri?>(null) }

    val pickExtractVideo = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) extractVideoUri = uri }

    val pickMergeVideo = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) mergeVideoUri = uri }

    val pickMergeAudio = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) mergeAudioUri = uri }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.mediaToolsTitle,
                style = MaterialTheme.typography.titleLarge
            )

            // Active processing indicator
            when (processingState) {
                is MediaProcessingState.Running -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(processingState.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    Formatters.formatPercent(processingState.progress, strings.language),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            LinearProgressIndicator(
                                progress = { processingState.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(
                                onClick = viewModel::cancelProcessing,
                                modifier = Modifier.testTag("cancel_processing_button")
                            ) {
                                Text(strings.processingCancel, color = StatusError)
                            }
                        }
                    }
                }
                is MediaProcessingState.Success -> {
                    Surface(
                        color = StatusSuccess.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = StatusSuccess)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.processingCompleted, style = MaterialTheme.typography.titleSmall, color = StatusSuccess)
                                Text(
                                    processingState.outputName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                is MediaProcessingState.Failed -> {
                    Surface(
                        color = StatusError.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, null, tint = StatusError)
                            Text(
                                strings.errorMessage(processingState.errorType, processingState.message),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusError
                            )
                        }
                    }
                }
                MediaProcessingState.Idle -> Unit
            }

            // Card 1: Extract audio (M4A)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.AudioFile, null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.extractAudioTitle, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        strings.extractAudioDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    extractVideoUri?.let {
                        Text(
                            "${strings.selectedFileLabel}: ${viewModel.getFileName(it)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pickExtractVideo.launch(arrayOf("video/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_extract_video_button")
                        ) {
                            Text(strings.pickVideoFile, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val v = extractVideoUri
                                if (v == null) {
                                    onShowMessage(strings.processingNoFileSelected)
                                } else {
                                    viewModel.extractAudio(v, strings.extractAudioTitle)
                                }
                            },
                            enabled = processingState !is MediaProcessingState.Running,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("start_extract_audio_button")
                        ) {
                            Text(strings.startExtraction, maxLines = 1)
                        }
                    }
                }
            }

            // Card 2: Merge Video + Audio (MP4)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.MergeType, null, tint = MaterialTheme.colorScheme.secondary)
                        Text(strings.mergeTracksTitle, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        strings.mergeTracksDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pickMergeVideo.launch(arrayOf("video/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_merge_video_button")
                        ) {
                            Icon(Icons.Outlined.VideoFile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                mergeVideoUri?.let { viewModel.getFileName(it) } ?: strings.pickVideoFile,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { pickMergeAudio.launch(arrayOf("audio/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_merge_audio_button")
                        ) {
                            Icon(Icons.Outlined.AudioFile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                mergeAudioUri?.let { viewModel.getFileName(it) } ?: strings.pickAudioFile,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val v = mergeVideoUri
                            val a = mergeAudioUri
                            if (v == null || a == null) {
                                onShowMessage(strings.processingNoFileSelected)
                            } else {
                                viewModel.mergeVideoAndAudio(v, a, strings.mergeTracksTitle)
                            }
                        },
                        enabled = processingState !is MediaProcessingState.Running,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_merge_button")
                    ) {
                        Text(strings.startMerge)
                    }
                }
            }
        }
    }
}
