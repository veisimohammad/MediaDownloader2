package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.common.Formatters
import com.example.core.common.LocalAppStrings
import com.example.core.designsystem.DownloadItemCard
import com.example.core.designsystem.EmptyQueueCard
import com.example.core.designsystem.JetBrainsMonoFamily
import com.example.core.designsystem.StatusBadge
import com.example.core.designsystem.StatusError
import com.example.core.designsystem.StatusSuccess
import com.example.core.designsystem.StatusWarning
import com.example.domain.model.DownloadItem
import com.example.domain.model.MediaFormatOption
import com.example.domain.model.MediaMetadata

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToSettings: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onOpenMediaTools: () -> Unit,
    onOpenFile: (DownloadItem) -> Unit,
    onShowMessage: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.eventMessage) {
        when (state.eventMessage) {
            HomeEvent.DownloadQueued -> {
                onShowMessage(strings.downloadQueuedMessage)
                viewModel.consumeEvent()
            }
            HomeEvent.WifiOnlyBlocked -> {
                onShowMessage(strings.wifiOnlyBlockedMessage)
                viewModel.consumeEvent()
            }
            HomeEvent.OfflineBlocked -> {
                onShowMessage(strings.offlineBanner)
                viewModel.consumeEvent()
            }
            HomeEvent.SharedUrlLoaded -> {
                onShowMessage(strings.shareUrlLoaded)
                viewModel.consumeEvent()
            }
            null -> Unit
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.appTagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = onNavigateToSettings,
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = strings.navSettings
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Offline indicator
                item(key = "offline_banner") {
                    androidx.compose.animation.AnimatedVisibility(visible = !networkStatus.isConnected) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = StatusWarning.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WifiOff,
                                    contentDescription = strings.offlineBanner,
                                    tint = StatusWarning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = strings.offlineBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // URL Input Hero Card
                item(key = "url_card") {
                    val primary = MaterialTheme.colorScheme.primary
                    val surface = MaterialTheme.colorScheme.surfaceContainerLow
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            primary.copy(alpha = 0.10f),
                                            Color.Transparent
                                        )
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = state.urlInput,
                                    onValueChange = viewModel::onUrlChanged,
                                    label = { Text(strings.urlInputLabel) },
                                    placeholder = {
                                        Text(
                                            strings.urlInputPlaceholder,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily)
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    singleLine = true,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Link,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    trailingIcon = {
                                        if (state.urlInput.isNotEmpty()) {
                                            IconButton(
                                                onClick = viewModel::clearInput,
                                                modifier = Modifier.testTag("clear_url_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Clear,
                                                    contentDescription = strings.clearInput
                                                )
                                            }
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Search
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            keyboard?.hide()
                                            viewModel.checkUrl()
                                        }
                                    ),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("url_input_field")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val clip = clipboardManager.getText()?.text.orEmpty()
                                            if (clip.isBlank()) {
                                                onShowMessage(strings.clipboardEmpty)
                                            } else {
                                                viewModel.onUrlChanged(clip.trim())
                                            }
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .height(50.dp)
                                            .testTag("paste_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentPaste,
                                            contentDescription = strings.pasteFromClipboard,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            keyboard?.hide()
                                            viewModel.checkUrl()
                                        },
                                        enabled = !state.isChecking && state.urlInput.isNotBlank(),
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .testTag("check_url_button")
                                    ) {
                                        if (state.isChecking) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(strings.checkingUrl, maxLines = 1)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Search,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(strings.checkUrl, maxLines = 1)
                                        }
                                    }
                                }

                                // Error notice inside card
                                AnimatedVisibility(visible = state.errorType != null) {
                                    state.errorType?.let { errType ->
                                        Surface(
                                            color = StatusError.copy(alpha = 0.13f),
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("url_error_banner")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ErrorOutline,
                                                    contentDescription = null,
                                                    tint = StatusError,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = strings.errorMessage(errType, state.errorDetail),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = StatusError
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Media Metadata Preview Card
                item(key = "metadata_preview") {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.metadata != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        state.metadata?.let { meta ->
                            MediaPreviewCard(
                                metadata = meta,
                                selectedFormatId = state.selectedFormatId,
                                onSelectFormat = viewModel::selectFormat,
                                onStartDownload = {
                                    onRequestNotificationPermission()
                                    viewModel.startDownload()
                                }
                            )
                        }
                    }
                }

                // Local Media Tools quick card (always real, opens MediaMuxer sheet!)
                item(key = "media_tools_card") {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(onClick = onOpenMediaTools)
                            .testTag("home_media_tools_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MovieCreation,
                                    contentDescription = strings.mediaToolsShortcut,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.mediaToolsShortcut,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = strings.mediaToolsShortcutDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesomeMotion,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Active downloads section header
                item(key = "active_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.activeDownloadsTitle} (${Formatters.localizeDigits("${activeDownloads.size}", strings.language)})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(
                            onClick = onNavigateToDownloads,
                            modifier = Modifier.testTag("see_all_downloads_button")
                        ) {
                            Text(strings.seeAll)
                        }
                    }
                }

                if (activeDownloads.isEmpty()) {
                    item(key = "empty_active") {
                        EmptyQueueCard(
                            title = strings.noActiveDownloadsTitle,
                            subtitle = strings.noActiveDownloadsSubtitle,
                            showArtwork = true
                        )
                    }
                } else {
                    items(activeDownloads.take(4), key = { it.id }) { item ->
                        DownloadItemCard(
                            item = item,
                            onPause = viewModel::pauseDownload,
                            onResume = viewModel::resumeDownload,
                            onCancel = viewModel::cancelDownload,
                            onOpen = onOpenFile
                        )
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun MediaPreviewCard(
    metadata: MediaMetadata,
    selectedFormatId: String?,
    onSelectFormat: (MediaFormatOption) -> Unit,
    onStartDownload: () -> Unit
) {
    val strings = LocalAppStrings.current
    val lang = strings.language
    val selectedFormat = metadata.formats.firstOrNull { it.id == selectedFormatId }
        ?: metadata.formats.firstOrNull()

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!metadata.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = metadata.thumbnailUrl,
                    contentDescription = metadata.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(MaterialTheme.shapes.medium)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = metadata.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${strings.hostLabel}: ${metadata.host}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Badges row
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (metadata.isDirectFile) {
                    StatusBadge(strings.directFileBadge, MaterialTheme.colorScheme.primary)
                }
                if (selectedFormat?.isHls == true) {
                    StatusBadge(strings.hlsStreamBadge, MaterialTheme.colorScheme.secondary)
                } else {
                    StatusBadge(
                        text = if (metadata.acceptRanges) strings.rangeSupportedBadge else strings.rangeNotSupportedBadge,
                        color = if (metadata.acceptRanges) StatusSuccess else StatusWarning
                    )
                }
                val sizeBytes = selectedFormat?.contentLength?.takeIf { it > 0L } ?: metadata.contentLength
                if (sizeBytes > 0L) {
                    StatusBadge(
                        text = "${strings.sizeLabel}: ${Formatters.formatBytes(sizeBytes, lang)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                metadata.durationSeconds?.let { dur ->
                    StatusBadge(
                        text = "${strings.durationLabel}: ${Formatters.formatDuration(dur, lang)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Format / quality selector
            if (metadata.formats.isNotEmpty()) {
                Text(
                    text = "${strings.qualityLabel} / ${strings.formatLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    metadata.formats.forEach { format ->
                        val isSelected = format.id == selectedFormat?.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectFormat(format) },
                            label = {
                                Text(
                                    text = format.label,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("format_chip_${format.id}")
                        )
                    }
                }

                Button(
                    onClick = onStartDownload,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("start_download_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(strings.startDownload)
                }
            }
        }
    }
}
