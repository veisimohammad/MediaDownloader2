package com.example.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.Formatters
import com.example.core.common.LocalAppStrings
import com.example.core.designsystem.JetBrainsMonoFamily
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToAbout: () -> Unit,
    onShowMessage: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val lang = strings.language
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val freeSpace by viewModel.freeSpaceBytes.collectAsStateWithLifecycle()
    val reclaimed by viewModel.lastReclaimedBytes.collectAsStateWithLifecycle()
    val permExpired by viewModel.directoryPermissionExpired.collectAsStateWithLifecycle()

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            viewModel.setCustomDirectory(uri)
        }
    }

    LaunchedEffect(reclaimed) {
        reclaimed?.let { bytes ->
            val formatted = Formatters.formatBytes(bytes, lang)
            onShowMessage("${strings.cleanupDoneMessage} ($formatted)")
            viewModel.consumeCleanupMessage()
        }
    }

    LaunchedEffect(permExpired) {
        if (permExpired) {
            onShowMessage(strings.invalidDirectoryPermission)
            viewModel.consumePermissionExpiredNotice()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(strings.settingsTitle, style = MaterialTheme.typography.titleLarge) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Appearance & Language
                item(key = "section_appearance") {
                    SectionLabel(strings.sectionAppearance)
                    Spacer(Modifier.height(6.dp))
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.Language, null, tint = MaterialTheme.colorScheme.primary)
                                Text(strings.languageTitle, style = MaterialTheme.typography.titleSmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = settings.language == AppLanguage.PERSIAN,
                                    onClick = { viewModel.setLanguage(AppLanguage.PERSIAN) },
                                    label = { Text("فارسی (RTL)") },
                                    modifier = Modifier.testTag("lang_persian_chip")
                                )
                                FilterChip(
                                    selected = settings.language == AppLanguage.ENGLISH,
                                    onClick = { viewModel.setLanguage(AppLanguage.ENGLISH) },
                                    label = { Text("English (LTR)") },
                                    modifier = Modifier.testTag("lang_english_chip")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.DarkMode, null, tint = MaterialTheme.colorScheme.primary)
                                Text(strings.themeTitle, style = MaterialTheme.typography.titleSmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = settings.themeMode == ThemeMode.DARK,
                                    onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                                    label = { Text(strings.themeDark) },
                                    modifier = Modifier.testTag("theme_dark_chip")
                                )
                                FilterChip(
                                    selected = settings.themeMode == ThemeMode.LIGHT,
                                    onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                                    label = { Text(strings.themeLight) },
                                    modifier = Modifier.testTag("theme_light_chip")
                                )
                                FilterChip(
                                    selected = settings.themeMode == ThemeMode.SYSTEM,
                                    onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                                    label = { Text(strings.themeSystem) },
                                    modifier = Modifier.testTag("theme_system_chip")
                                )
                            }
                        }
                    }
                }

                // Downloads & Storage
                item(key = "section_downloads") {
                    SectionLabel(strings.sectionDownloads)
                    Spacer(Modifier.height(6.dp))
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.FolderOpen, null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.storageLocationTitle, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = settings.customDirectoryDisplayName ?: strings.defaultStorageLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${strings.storageFreeLabel}: ${Formatters.formatBytes(freeSpace, lang)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { folderPicker.launch(null) },
                                    modifier = Modifier.testTag("choose_folder_button")
                                ) {
                                    Text(strings.changeFolder)
                                }
                                if (settings.customTreeUri != null) {
                                    TextButton(
                                        onClick = viewModel::resetCustomDirectory,
                                        modifier = Modifier.testTag("reset_folder_button")
                                    ) {
                                        Text(strings.resetFolder)
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            StepperRow(
                                label = strings.maxConcurrentTitle,
                                value = settings.maxConcurrentDownloads,
                                min = 1,
                                max = 5,
                                tagPrefix = "concurrent",
                                onChange = viewModel::setMaxConcurrentDownloads
                            )
                            StepperRow(
                                label = strings.segmentsPerDownloadTitle,
                                value = settings.segmentCount,
                                min = 1,
                                max = 8,
                                tagPrefix = "segments",
                                onChange = viewModel::setSegmentCount
                            )
                            StepperRow(
                                label = strings.autoRetryTitle,
                                value = settings.autoRetryCount,
                                min = 0,
                                max = 5,
                                tagPrefix = "retries",
                                onChange = viewModel::setAutoRetryCount
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Outlined.Wifi, null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(strings.wifiOnlyTitle, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            strings.wifiOnlySubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = settings.wifiOnlyDownloads,
                                    onCheckedChange = viewModel::setWifiOnly,
                                    modifier = Modifier.testTag("wifi_only_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Outlined.Notifications, null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(strings.notificationsTitle, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            strings.notificationsSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = settings.notificationsEnabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled) onRequestNotificationPermission()
                                        viewModel.setNotificationsEnabled(enabled)
                                    },
                                    modifier = Modifier.testTag("notifications_switch")
                                )
                            }
                        }
                    }
                }

                // Maintenance & About
                item(key = "section_maintenance") {
                    SectionLabel(strings.sectionMaintenance)
                    Spacer(Modifier.height(6.dp))
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.cleanupTempFiles() }
                                    .padding(16.dp)
                                    .testTag("cleanup_temp_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Outlined.CleaningServices, null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.cleanupTempTitle, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        strings.cleanupTempSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onNavigateToAbout)
                                    .padding(16.dp)
                                    .testTag("about_app_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.aboutTitle, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        strings.aboutSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun StepperRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    tagPrefix: String,
    onChange: (Int) -> Unit
) {
    val lang = LocalAppStrings.current.language
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { if (value > min) onChange(value - 1) },
                enabled = value > min,
                modifier = Modifier.testTag("${tagPrefix}_decrement")
            ) {
                Icon(Icons.Outlined.Remove, contentDescription = "-", modifier = Modifier.size(20.dp))
            }
            Text(
                text = Formatters.localizeDigits("$value", lang),
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            IconButton(
                onClick = { if (value < max) onChange(value + 1) },
                enabled = value < max,
                modifier = Modifier.testTag("${tagPrefix}_increment")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "+", modifier = Modifier.size(20.dp))
            }
        }
    }
}
