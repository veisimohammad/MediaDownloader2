package com.example.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.common.Formatters
import com.example.core.common.LocalAppStrings
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.MediaCategory

fun categoryIcon(category: MediaCategory): ImageVector = when (category) {
    MediaCategory.VIDEO -> Icons.Outlined.VideoFile
    MediaCategory.AUDIO -> Icons.Outlined.AudioFile
    MediaCategory.IMAGE -> Icons.Outlined.Image
    MediaCategory.DOCUMENT -> Icons.Outlined.Description
    MediaCategory.ARCHIVE -> Icons.Outlined.Archive
    MediaCategory.OTHER -> Icons.Outlined.InsertDriveFile
}

@Composable
fun statusColor(status: DownloadStatus): Color = when (status) {
    DownloadStatus.COMPLETED -> StatusSuccess
    DownloadStatus.DOWNLOADING, DownloadStatus.MERGING, DownloadStatus.ANALYZING -> MaterialTheme.colorScheme.primary
    DownloadStatus.PAUSED, DownloadStatus.QUEUED -> StatusWarning
    DownloadStatus.FAILED -> StatusError
    DownloadStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun StatusBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun DownloadItemCard(
    item: DownloadItem,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onOpen: (DownloadItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val lang = strings.language
    val animatedProgress by animateFloatAsState(
        targetValue = item.progressFraction,
        animationSpec = spring(stiffness = 300f),
        label = "download_progress"
    )
    val accent = statusColor(item.status)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("download_item_card_${item.id.take(8)}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!item.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.thumbnailUrl,
                            contentDescription = item.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp)
                        )
                    } else {
                        Icon(
                            imageVector = when (item.status) {
                                DownloadStatus.COMPLETED -> Icons.Outlined.DownloadDone
                                DownloadStatus.FAILED -> Icons.Outlined.ErrorOutline
                                else -> categoryIcon(item.category)
                            },
                            contentDescription = strings.statusLabel(item.status),
                            tint = accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            text = strings.statusLabel(item.status),
                            color = accent
                        )
                        if (item.isSegmented && item.segmentCount > 1) {
                            StatusBadge(
                                text = "${Formatters.localizeDigits("${item.segmentCount}", lang)} ${strings.segmentsLabel}",
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (item.status == DownloadStatus.DOWNLOADING ||
                item.status == DownloadStatus.MERGING ||
                item.status == DownloadStatus.ANALYZING ||
                item.status == DownloadStatus.PAUSED
            ) {
                if (item.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            // Metrics row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sizeInfo = if (item.totalBytes > 0L) {
                    "${Formatters.formatBytes(item.downloadedBytes, lang)} / ${Formatters.formatBytes(item.totalBytes, lang)}"
                } else {
                    Formatters.formatBytes(item.downloadedBytes, lang)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sizeInfo,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.status == DownloadStatus.DOWNLOADING) {
                        val speed = Formatters.formatSpeed(item.speedBytesPerSec, lang)
                        val eta = Formatters.formatEta(item.etaSeconds, lang)
                        val pct = Formatters.formatPercent(item.progressFraction, lang)
                        Text(
                            text = if (item.totalBytes > 0L) "$pct • $speed • $eta" else speed,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (item.status == DownloadStatus.FAILED && item.errorType != null) {
                        Text(
                            text = strings.errorMessage(item.errorType, item.errorDetail),
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusError,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(4.dp))

                // Action controls — each IconButton keeps minimum 48.dp touch target!
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (item.status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.ANALYZING, DownloadStatus.MERGING -> {
                            IconButton(
                                onClick = { onPause(item.id) },
                                modifier = Modifier.testTag("pause_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Pause,
                                    contentDescription = strings.pause,
                                    tint = StatusWarning,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = { onCancel(item.id) },
                                modifier = Modifier.testTag("cancel_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = strings.cancel,
                                    tint = StatusError,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        DownloadStatus.PAUSED -> {
                            IconButton(
                                onClick = { onResume(item.id) },
                                modifier = Modifier.testTag("resume_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = strings.resume,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            IconButton(
                                onClick = { onCancel(item.id) },
                                modifier = Modifier.testTag("cancel_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = strings.cancel,
                                    tint = StatusError,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                            IconButton(
                                onClick = { onResume(item.id) },
                                modifier = Modifier.testTag("retry_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = strings.retry,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            IconButton(
                                onClick = { onOpen(item) },
                                modifier = Modifier.testTag("open_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = strings.openFile,
                                    tint = StatusSuccess,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyQueueCard(
    title: String,
    subtitle: String,
    showArtwork: Boolean = true,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_queue_1798717427867)
    } else {
        null
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showArtwork) {
                AsyncImage(
                    model = R.drawable.img_empty_queue_1798717427867,
                    contentDescription = title,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                )
                Spacer(Modifier.height(14.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.InsertDriveFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
