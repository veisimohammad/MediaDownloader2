package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.common.AppStrings
import com.example.core.common.Formatters
import com.example.core.common.LocalAppStrings
import com.example.core.designsystem.MediaDownloaderTheme
import com.example.di.AppContainer
import com.example.domain.model.AppSettings
import com.example.domain.model.DownloadItem
import com.example.ui.downloads.DownloadsScreen
import com.example.ui.downloads.DownloadsViewModel
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.settings.AboutScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val DOWNLOADS = "downloads"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

private data class NavTab(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val label: (AppStrings) -> String,
    val tag: String
)

private val bottomTabs = listOf(
    NavTab(Routes.HOME, Icons.Filled.Home, Icons.Outlined.Home, { it.navHome }, "nav_home"),
    NavTab(Routes.DOWNLOADS, Icons.Filled.Download, Icons.Outlined.Download, { it.navDownloads }, "nav_downloads"),
    NavTab(Routes.HISTORY, Icons.Filled.History, Icons.Outlined.History, { it.navHistory }, "nav_history"),
    NavTab(Routes.SETTINGS, Icons.Filled.Settings, Icons.Outlined.Settings, { it.navSettings }, "nav_settings")
)

@Composable
fun MediaDownloaderRoot(
    container: AppContainer,
    sharedText: String? = null,
    onSharedTextConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())

    val strings = remember(settings.language) { AppStrings.forLanguage(settings.language) }
    val layoutDirection = if (settings.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val homeViewModel: HomeViewModel = viewModel(
        factory = simpleFactory {
            HomeViewModel(
                extractorEngine = container.mediaExtractorEngine,
                downloadEngine = container.downloadEngine,
                settingsRepository = container.settingsRepository,
                networkMonitor = container.networkMonitor
            )
        }
    )
    val downloadsViewModel: DownloadsViewModel = viewModel(
        factory = simpleFactory {
            DownloadsViewModel(
                downloadEngine = container.downloadEngine,
                nativeMediaProcessor = container.nativeMediaProcessor,
                settingsRepository = container.settingsRepository,
                storageManager = container.storageManager
            )
        }
    )
    val historyViewModel: HistoryViewModel = viewModel(
        factory = simpleFactory {
            HistoryViewModel(
                downloadRepository = container.downloadRepository,
                downloadEngine = container.downloadEngine,
                storageManager = container.storageManager
            )
        }
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = simpleFactory {
            SettingsViewModel(
                settingsRepository = container.settingsRepository,
                downloadEngine = container.downloadEngine,
                storageManager = container.storageManager
            )
        }
    )

    val activeDownloads by homeViewModel.activeDownloads.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME
    var openMediaToolsOnDownloads by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar(strings.notificationPermissionNeeded)
            }
        }
    }

    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val showMessage: (String) -> Unit = { message ->
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val openDownloadedFile: (DownloadItem) -> Unit = { item ->
        val intent = container.storageManager.buildOpenFileIntent(item)
        if (intent == null) {
            showMessage(strings.openFileFailed)
        } else {
            runCatching { context.startActivity(intent) }
                .onFailure { showMessage(strings.openFileFailed) }
        }
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            homeViewModel.applySharedUrl(sharedText)
            navigateTab(Routes.HOME)
            onSharedTextConsumed()
        }
    }

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalLayoutDirection provides layoutDirection
    ) {
        MediaDownloaderTheme(themeMode = settings.themeMode) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp
                val showNavChrome = currentRoute != Routes.ABOUT

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail && showNavChrome) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            ) {
                                bottomTabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    val label = tab.label(strings)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTab(tab.route) },
                                        icon = {
                                            NavIconWithBadge(
                                                icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = label,
                                                badgeCount = if (tab.route == Routes.DOWNLOADS) activeDownloads.size else 0
                                            )
                                        },
                                        label = { Text(label, maxLines = 1) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail && showNavChrome) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                bottomTabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    val label = tab.label(strings)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTab(tab.route) },
                                        icon = {
                                            NavIconWithBadge(
                                                icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = label,
                                                badgeCount = if (tab.route == Routes.DOWNLOADS) activeDownloads.size else 0
                                            )
                                        },
                                        label = { Text(label, maxLines = 1) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            NavHost(
                                navController = navController,
                                startDestination = Routes.HOME
                            ) {
                                composable(Routes.HOME) {
                                    HomeScreen(
                                        viewModel = homeViewModel,
                                        onNavigateToSettings = { navigateTab(Routes.SETTINGS) },
                                        onNavigateToDownloads = { navigateTab(Routes.DOWNLOADS) },
                                        onOpenMediaTools = {
                                            openMediaToolsOnDownloads = true
                                            navigateTab(Routes.DOWNLOADS)
                                        },
                                        onOpenFile = openDownloadedFile,
                                        onShowMessage = showMessage,
                                        onRequestNotificationPermission = requestNotificationPermission
                                    )
                                }
                                composable(Routes.DOWNLOADS) {
                                    DownloadsScreen(
                                        viewModel = downloadsViewModel,
                                        showToolsSheetInitially = openMediaToolsOnDownloads,
                                        onToolsSheetDismissed = { openMediaToolsOnDownloads = false },
                                        onOpenFile = openDownloadedFile,
                                        onShowMessage = showMessage
                                    )
                                }
                                composable(Routes.HISTORY) {
                                    HistoryScreen(
                                        viewModel = historyViewModel,
                                        onOpenFile = openDownloadedFile
                                    )
                                }
                                composable(Routes.SETTINGS) {
                                    SettingsScreen(
                                        viewModel = settingsViewModel,
                                        onNavigateToAbout = { navController.navigate(Routes.ABOUT) },
                                        onShowMessage = showMessage,
                                        onRequestNotificationPermission = requestNotificationPermission
                                    )
                                }
                                composable(Routes.ABOUT) {
                                    AboutScreen(
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIconWithBadge(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int
) {
    val lang = LocalAppStrings.current.language
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(Formatters.localizeDigits("$badgeCount", lang))
                }
            }
        ) {
            Icon(icon, contentDescription = contentDescription)
        }
    } else {
        Icon(icon, contentDescription = contentDescription)
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T : ViewModel> simpleFactory(creator: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM {
            return creator() as VM
        }
    }
