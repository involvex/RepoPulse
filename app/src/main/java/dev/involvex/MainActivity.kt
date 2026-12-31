package dev.involvex

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import dev.involvex.data.local.SourceType
import dev.involvex.ui.components.AddItemDialog
import dev.involvex.ui.screens.AlertsScreen
import dev.involvex.ui.screens.CiDashboardScreen
import dev.involvex.ui.screens.DiscoverScreen
import dev.involvex.ui.screens.ItemDetailScreen
import dev.involvex.ui.screens.SettingsScreen
import dev.involvex.ui.screens.StarsScreen
import dev.involvex.ui.screens.WatchlistScreen
import dev.involvex.ui.theme.RepoPulseTheme
import dev.involvex.ui.viewmodel.RepoPulseViewModel
import dev.involvex.ui.viewmodel.RepoPulseViewModelFactory
import dev.involvex.ui.viewmodel.StarsViewMode
import dev.involvex.work.NotificationHelper
import kotlinx.serialization.Serializable

@Serializable
data object WatchlistRoute

@Serializable
data object DiscoverRoute

@Serializable
data object CiRoute

@Serializable
data object StarsRoute

@Serializable
data object SettingsRoute

@Serializable
data object AlertsRoute

@Serializable
data class ItemDetailRoute(val itemId: String)

private data class TopDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    private var pendingLaunchAction by mutableStateOf<LaunchAction?>(null)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingLaunchAction = LaunchIntentParser.parse(intent)

        val app = application as RepoPulseApp

        setContent {
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            val vm: RepoPulseViewModel = viewModel(
                factory = RepoPulseViewModelFactory(app.applicationContext, app.repository)
            )
            val prefs by vm.preferences.collectAsStateWithLifecycle()

            RepoPulseTheme(themeMode = prefs.themeMode) {
                RepoPulseShell(
                    viewModel = vm,
                    useRail = widthSizeClass != WindowWidthSizeClass.Compact,
                    launchAction = pendingLaunchAction,
                    onLaunchConsumed = { pendingLaunchAction = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingLaunchAction = LaunchIntentParser.parse(intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepoPulseShell(
    viewModel: RepoPulseViewModel,
    useRail: Boolean,
    launchAction: LaunchAction?,
    onLaunchConsumed: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }

    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val unreadAlerts by viewModel.unreadAlertCount.collectAsStateWithLifecycle()
    val allRuns by viewModel.allRuns.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val pendingWatches by viewModel.pendingWatches.collectAsStateWithLifecycle()
    val cachedTrendingNpm by viewModel.cachedTrendingNpm.collectAsStateWithLifecycle()
    val syncWorkStatus by viewModel.syncWorkStatus.collectAsStateWithLifecycle()
    val watchedIds by viewModel.watchedIds.collectAsStateWithLifecycle()

    val discoverSource by viewModel.discoverSource.collectAsStateWithLifecycle()
    val discoverLanguage by viewModel.discoverLanguage.collectAsStateWithLifecycle()
    val discoverDaysBack by viewModel.discoverDaysBack.collectAsStateWithLifecycle()
    val discoverMinStars by viewModel.discoverMinStars.collectAsStateWithLifecycle()
    val discoverMinDownloads by viewModel.discoverMinDownloads.collectAsStateWithLifecycle()
    val discoverTag by viewModel.discoverTag.collectAsStateWithLifecycle()
    val discoverSort by viewModel.discoverSort.collectAsStateWithLifecycle()
    val discoverQuery by viewModel.discoverQuery.collectAsStateWithLifecycle()
    val discoverItems by viewModel.discoverItems.collectAsStateWithLifecycle()
    val discoverLoading by viewModel.discoverLoading.collectAsStateWithLifecycle()
    val discoverLoadingMore by viewModel.discoverLoadingMore.collectAsStateWithLifecycle()
    val discoverHasMore by viewModel.discoverHasMore.collectAsStateWithLifecycle()
    val discoverError by viewModel.discoverError.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    val ciFilter by viewModel.ciDashboardFilter.collectAsStateWithLifecycle()
    val rerunningRunId by viewModel.rerunningRunId.collectAsStateWithLifecycle()
    val runJobs by viewModel.runJobs.collectAsStateWithLifecycle()
    val starsItems by viewModel.starsItems.collectAsStateWithLifecycle()
    val starLists by viewModel.starLists.collectAsStateWithLifecycle()
    val starsLoading by viewModel.starsLoading.collectAsStateWithLifecycle()
    val starsLoadingMore by viewModel.starsLoadingMore.collectAsStateWithLifecycle()
    val starsHasMore by viewModel.starsHasMore.collectAsStateWithLifecycle()
    val starsError by viewModel.starsError.collectAsStateWithLifecycle()
    val topicFeed by viewModel.topicFeed.collectAsStateWithLifecycle()

    val tokenVerifying by viewModel.tokenVerifying.collectAsStateWithLifecycle()
    val tokenFeedback by viewModel.tokenFeedback.collectAsStateWithLifecycle()
    val cacheSizeLabel by viewModel.cacheSizeLabel.collectAsStateWithLifecycle()
    val exportJson by viewModel.exportJson.collectAsStateWithLifecycle()

    var hasNotifPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    LaunchedEffect(Unit) {
        viewModel.snackbar.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(launchAction) {
        when (val action = launchAction) {
            is LaunchAction.DeepLink -> {
                navController.navigate(ItemDetailRoute(action.itemId))
                onLaunchConsumed()
            }
            is LaunchAction.ShareWatch -> {
                navController.navigate(WatchlistRoute) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                viewModel.openAddDialog(action.draft.source, action.draft.input)
                onLaunchConsumed()
            }
            LaunchAction.SyncAll -> {
                viewModel.refreshAll()
                onLaunchConsumed()
            }
            LaunchAction.OpenDiscover -> {
                navController.navigate(DiscoverRoute) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                viewModel.loadDiscover()
                onLaunchConsumed()
            }
            null -> Unit
        }
    }

    val destinations = remember(prefs.showCiTab) {
        buildList {
            add(
                TopDestination(
                    route = WatchlistRoute,
                    labelRes = R.string.nav_watchlist,
                    selectedIcon = Icons.Rounded.Bookmarks,
                    unselectedIcon = Icons.Outlined.Bookmarks,
                    testTag = "nav_watchlist"
                )
            )
            add(
                TopDestination(
                    route = DiscoverRoute,
                    labelRes = R.string.nav_discover,
                    selectedIcon = Icons.Rounded.Explore,
                    unselectedIcon = Icons.Outlined.Explore,
                    testTag = "nav_discover"
                )
            )
            if (prefs.showCiTab) {
                add(
                    TopDestination(
                        route = CiRoute,
                        labelRes = R.string.nav_ci,
                        selectedIcon = Icons.Rounded.TrackChanges,
                        unselectedIcon = Icons.Outlined.TrackChanges,
                        testTag = "nav_ci"
                    )
                )
            } else {
                add(
                    TopDestination(
                        route = StarsRoute,
                        labelRes = R.string.nav_stars,
                        selectedIcon = Icons.Rounded.Star,
                        unselectedIcon = Icons.Outlined.StarOutline,
                        testTag = "nav_stars"
                    )
                )
            }
            add(
                TopDestination(
                    route = SettingsRoute,
                    labelRes = R.string.nav_settings,
                    selectedIcon = Icons.Rounded.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    testTag = "nav_settings"
                )
            )
        }
    }

    val isWatchlist = currentDest?.hasRoute<WatchlistRoute>() == true
    val isDiscover = currentDest?.hasRoute<DiscoverRoute>() == true
    val isCi = currentDest?.hasRoute<CiRoute>() == true
    val isStars = currentDest?.hasRoute<StarsRoute>() == true
    val isSettings = currentDest?.hasRoute<SettingsRoute>() == true
    val isAlerts = currentDest?.hasRoute<AlertsRoute>() == true
    val isItemDetail = currentDest?.hasRoute<ItemDetailRoute>() == true

    val isTopLevel = currentDest?.let {
        it.hasRoute<WatchlistRoute>() ||
            it.hasRoute<DiscoverRoute>() ||
            it.hasRoute<CiRoute>() ||
            it.hasRoute<StarsRoute>() ||
            it.hasRoute<SettingsRoute>()
    } ?: true

    LaunchedEffect(prefs.showCiTab, isCi, isStars) {
        if (!prefs.showCiTab && isCi) {
            navController.navigate(StarsRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
            }
        } else if (prefs.showCiTab && isStars) {
            navController.navigate(CiRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
            }
        }
    }

    val screenTitle = when {
        isWatchlist -> stringResource(R.string.app_name)
        isDiscover -> stringResource(R.string.nav_discover)
        isCi -> stringResource(R.string.title_ci_dashboard)
        isStars -> stringResource(R.string.nav_stars)
        isSettings -> stringResource(R.string.nav_settings)
        isAlerts -> stringResource(R.string.action_alerts)
        isItemDetail -> stringResource(R.string.title_repository_view)
        else -> stringResource(R.string.title_details)
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Text(
                        text = screenTitle,
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                navigationIcon = {
                    if (!isTopLevel) {
                        IconButton(
                            onClick = { navController.popBackStack() },
                            modifier = Modifier.testTag("top_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    }
                },
                actions = {
                    if (isWatchlist || isCi || isStars) {
                        IconButton(
                            onClick = {
                                if (isStars) viewModel.loadStars(forceNetwork = true)
                                else viewModel.refreshAll()
                            },
                            modifier = Modifier.testTag("top_refresh_button")
                        ) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.action_refresh)
                            )
                        }
                    }
                    if (isTopLevel) {
                        IconButton(
                            onClick = { navController.navigate(AlertsRoute) },
                            modifier = Modifier.testTag("top_alerts_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadAlerts > 0) {
                                        Badge {
                                            Text(if (unreadAlerts > 99) "99+" else unreadAlerts.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Outlined.Notifications,
                                    contentDescription = stringResource(R.string.action_alerts)
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (isWatchlist) {
                FloatingActionButton(
                    onClick = { viewModel.openAddDialog() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_item")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.fab_add))
                }
            }
        },
        bottomBar = {
            if (!useRail && isTopLevel) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    destinations.forEach { dest ->
                        val selected = when (dest.route) {
                            is WatchlistRoute -> isWatchlist
                            is DiscoverRoute -> isDiscover
                            is CiRoute -> isCi
                            is StarsRoute -> isStars
                            is SettingsRoute -> isSettings
                            else -> false
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopLevel(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            modifier = Modifier.testTag(dest.testTag)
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
            if (useRail && isTopLevel) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    destinations.forEach { dest ->
                        val selected = when (dest.route) {
                            is WatchlistRoute -> isWatchlist
                            is DiscoverRoute -> isDiscover
                            is CiRoute -> isCi
                            is StarsRoute -> isStars
                            is SettingsRoute -> isSettings
                            else -> false
                        }
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                NavHost(
                    navController = navController,
                    startDestination = WatchlistRoute,
                    modifier = Modifier.widthIn(max = 840.dp)
                ) {
                    composable<WatchlistRoute> {
                        WatchlistScreen(
                            state = watchlistState,
                            pendingWatches = pendingWatches,
                            starterStacks = viewModel.starterStacks,
                            onRefresh = { viewModel.refreshAll() },
                            onQueryChange = { viewModel.setWatchQuery(it) },
                            onSourceFilterChange = { viewModel.setSourceFilter(it) },
                            onCiFilterChange = { viewModel.setCiFilter(it) },
                            onSortChange = { viewModel.setSortOrder(it) },
                            onApplySavedFilter = { viewModel.applySavedFilter(it) },
                            onSaveFilter = { viewModel.saveCurrentFilter(it) },
                            onDeleteSavedFilter = { viewModel.deleteSavedFilter(it) },
                            onAddClick = { viewModel.openAddDialog() },
                            onStarterStackClick = { stack -> viewModel.addStarterStack(stack) },
                            onItemClick = { id -> navController.navigate(ItemDetailRoute(id)) },
                            onTogglePin = { viewModel.togglePinned(it) },
                            onToggleMute = { viewModel.toggleNotifications(it) },
                            onRemovePending = { viewModel.removePendingWatch(it) },
                            onOpenSettings = { navigateTopLevel(SettingsRoute) }
                        )
                    }

                    composable<DiscoverRoute> {
                        DiscoverScreen(
                            source = discoverSource,
                            language = discoverLanguage,
                            daysBack = discoverDaysBack,
                            minStars = discoverMinStars,
                            minDownloads = discoverMinDownloads,
                            tag = discoverTag,
                            sort = discoverSort,
                            query = discoverQuery,
                            items = discoverItems,
                            watchedIds = watchedIds,
                            isLoading = discoverLoading,
                            isLoadingMore = discoverLoadingMore,
                            hasMore = discoverHasMore,
                            errorMessage = discoverError,
                            isOnline = isOnline,
                            onSourceChange = { viewModel.setDiscoverSource(it) },
                            onLanguageChange = { viewModel.setDiscoverLanguage(it) },
                            onDaysBackChange = { viewModel.setDiscoverDaysBack(it) },
                            onMinStarsChange = { viewModel.setDiscoverMinStars(it) },
                            onMinDownloadsChange = { viewModel.setDiscoverMinDownloads(it) },
                            onTagChange = { viewModel.setDiscoverTag(it) },
                            onSortChange = { viewModel.setDiscoverSort(it) },
                            onResetFilters = { viewModel.resetDiscoverFilters() },
                            onQueryChange = { viewModel.setDiscoverQuery(it) },
                            onSearch = { viewModel.loadDiscover() },
                            onLoadMore = { viewModel.loadMoreDiscover() },
                            onToggleWatch = { viewModel.toggleWatchFromDiscover(it) },
                            onWatchTopic = { viewModel.watchDiscoverTopic(it) },
                            onItemClick = { discoverItem ->
                                navController.navigate(ItemDetailRoute(discoverItem.id))
                            },
                            onOpenExternal = { url ->
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                        )
                    }

                    composable<StarsRoute> {
                        StarsScreen(
                            items = starsItems,
                            lists = starLists,
                            viewMode = StarsViewMode.fromPref(prefs.starsViewMode),
                            selectedListId = prefs.selectedStarListId,
                            watchedIds = watchedIds,
                            isLoading = starsLoading,
                            isLoadingMore = starsLoadingMore,
                            hasMore = starsHasMore,
                            errorMessage = starsError,
                            hasIdentity = prefs.hasToken || prefs.githubUsername.isNotBlank(),
                            onViewModeChange = { viewModel.setStarsViewMode(it) },
                            onSelectList = { viewModel.selectStarList(it) },
                            onRefresh = { viewModel.loadStars(forceNetwork = true) },
                            onLoadMore = { viewModel.loadMoreStars() },
                            onOpenSettings = { navigateTopLevel(SettingsRoute) },
                            onItemClick = { item ->
                                viewModel.openCachedRepo(item) { id ->
                                    navController.navigate(ItemDetailRoute(id))
                                }
                            },
                            onToggleWatch = { item ->
                                viewModel.toggleWatchFromDiscover(item.copy(id = "gh:${item.fullName}"))
                            }
                        )
                    }

                    composable<CiRoute> {
                        CiDashboardScreen(
                            runs = allRuns,
                            activeFilter = ciFilter,
                            hasToken = prefs.hasToken,
                            isRefreshing = watchlistState.isRefreshing,
                            rerunningRunId = rerunningRunId,
                            onFilterChange = { viewModel.setCiDashboardFilter(it) },
                            onRefresh = { viewModel.refreshAll() },
                            onRerunWorkflow = { run ->
                                viewModel.rerunWorkflow(run) { navigateTopLevel(SettingsRoute) }
                            },
                            onOpenSettings = { navigateTopLevel(SettingsRoute) },
                            onNavigateToItem = { id -> navController.navigate(ItemDetailRoute(id)) },
                            jobsState = runJobs,
                            onLoadJobs = { viewModel.loadWorkflowJobs(it) },
                            onClearJobs = { viewModel.clearWorkflowJobs() }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            preferences = prefs,
                            watchedItems = watchlistState.items,
                            trendingNpm = cachedTrendingNpm,
                            recentAlerts = alerts,
                            hasNotificationPermission = hasNotifPermission,
                            syncWorkStatus = syncWorkStatus,
                            isVerifyingToken = tokenVerifying,
                            tokenFeedback = tokenFeedback,
                            cacheSizeLabel = cacheSizeLabel,
                            exportJson = exportJson,
                            onSaveToken = { viewModel.verifyAndSaveToken(it) },
                            onClearToken = { viewModel.clearToken() },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onPollIntervalChange = { viewModel.setPollInterval(it) },
                            onRunSyncNow = { viewModel.triggerBackgroundSyncNow() },
                            onNotifyCiFailuresChange = { viewModel.setNotifyCiFailures(it) },
                            onNotifyCiRecoveriesChange = { viewModel.setNotifyCiRecoveries(it) },
                            onNotifyNewReleasesChange = { viewModel.setNotifyNewReleases(it) },
                            onShowCiTabChange = { viewModel.setShowCiTab(it) },
                            onGithubUsernameSave = { viewModel.setGithubUsername(it) },
                            onThemeModeChange = { viewModel.setThemeMode(it) },
                            onClearCache = { viewModel.clearCache() },
                            onExportWatchlist = { viewModel.generateExportJson() },
                            onDismissExport = { viewModel.dismissExportJson() },
                            onImportWatchlist = { viewModel.importWatchlistJson(it) },
                            onSaveBackupUri = { viewModel.saveBackupToUri(it) },
                            onImportBackupUri = { viewModel.importBackupFromUri(it) }
                        )
                    }

                    composable<AlertsRoute> {
                        AlertsScreen(
                            alerts = alerts,
                            onMarkRead = { viewModel.markAlertRead(it) },
                            onMarkAllRead = { viewModel.markAllAlertsRead() },
                            onClearAll = { viewModel.clearAlerts() },
                            onOpenItem = { id -> navController.navigate(ItemDetailRoute(id)) }
                        )
                    }

                    composable<ItemDetailRoute> { entry ->
                        val args = entry.toRoute<ItemDetailRoute>()
                        val item by viewModel.repository.observeItem(args.itemId)
                            .collectAsStateWithLifecycle(initialValue = null)
                        val discoverItem by viewModel.repository.observeDiscoverItem(args.itemId)
                            .collectAsStateWithLifecycle(initialValue = null)
                        val runs by viewModel.repository.observeRunsForItem(args.itemId)
                            .collectAsStateWithLifecycle(initialValue = emptyList())
                        val releaseNotes by viewModel.repository.observeReleaseNotesForItem(args.itemId)
                            .collectAsStateWithLifecycle(initialValue = emptyList())
                        val topicSlug = item?.takeIf { it.sourceType == "TOPIC" }?.fullName
                        LaunchedEffect(topicSlug, item?.lastSyncedAt) {
                            if (!topicSlug.isNullOrBlank()) viewModel.loadTopicFeed(topicSlug)
                        }

                        ItemDetailScreen(
                            item = item,
                            discoverItem = discoverItem,
                            runs = runs,
                            hasToken = prefs.hasToken,
                            isRefreshing = watchlistState.isRefreshing,
                            rerunningRunId = rerunningRunId,
                            onRefresh = {
                                viewModel.refreshSingleItem(args.itemId)
                                if (!topicSlug.isNullOrBlank()) viewModel.loadTopicFeed(topicSlug)
                            },
                            onToggleWatch = {
                                discoverItem?.let { viewModel.toggleWatchFromDiscover(it) }
                            },
                            topicFeed = topicFeed,
                            watchedIds = watchedIds,
                            releaseNotes = releaseNotes,
                            onOpenFeedRepo = { feedItem ->
                                viewModel.openCachedRepo(feedItem) { id ->
                                    navController.navigate(ItemDetailRoute(id))
                                }
                            },
                            onToggleFeedWatch = { feedItem ->
                                viewModel.toggleWatchFromDiscover(feedItem.copy(id = "gh:${feedItem.fullName}"))
                            },
                            onTogglePin = { viewModel.togglePinned(it) },
                            onToggleMute = { viewModel.toggleNotifications(it) },
                            onRemove = { id ->
                                viewModel.removeItem(id)
                                navController.popBackStack()
                            },
                            onRerunWorkflow = { run ->
                                viewModel.rerunWorkflow(run) { navigateTopLevel(SettingsRoute) }
                            },
                            onOpenSettings = { navigateTopLevel(SettingsRoute) },
                            jobsState = runJobs,
                            onLoadJobs = { viewModel.loadWorkflowJobs(it) },
                            onClearJobs = { viewModel.clearWorkflowJobs() }
                        )
                    }
                }
            }
        }
    }

    if (watchlistState.showAddDialog) {
        AddItemDialog(
            isSubmitting = watchlistState.isAdding,
            errorMessage = watchlistState.addError,
            onDismiss = { viewModel.dismissAddDialog() },
            onSubmit = { src, input -> viewModel.addItem(src, input) },
            initialSource = watchlistState.addPrefillSource ?: SourceType.GITHUB,
            initialInput = watchlistState.addPrefillInput
        )
    }
}
