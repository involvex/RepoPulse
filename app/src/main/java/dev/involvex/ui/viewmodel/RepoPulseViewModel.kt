package dev.involvex.ui.viewmodel

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.involvex.data.local.AlertEventEntity
import dev.involvex.data.local.AppPreferences
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.PendingWatchEntity
import dev.involvex.data.local.SavedFilterEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.ThemeMode
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.data.local.WorkflowRunEntity
import dev.involvex.data.repository.RepoPulseRepository
import dev.involvex.data.repository.RepoResult
import dev.involvex.data.repository.StarterStack
import dev.involvex.work.NotificationHelper
import dev.involvex.work.SyncScheduler
import dev.involvex.work.SyncWorker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class WatchSourceFilter(val label: String) {
    ALL("All"),
    GITHUB("GitHub"),
    NPM("npm")
}

enum class WatchCiFilter(val label: String) {
    ALL("Any"),
    FAILING("Failing CI"),
    PASSING("Passing"),
    RUNNING("Active"),
    PINNED("Pinned")
}

enum class WatchSortOrder(val label: String) {
    PINNED_UPDATED("Recent"),
    STARS_DOWNLOADS("Popular"),
    NAME("Name")
}

data class WatchlistUiState(
    val items: List<WatchedItemEntity> = emptyList(),
    val filteredItems: List<WatchedItemEntity> = emptyList(),
    val savedFilters: List<SavedFilterEntity> = emptyList(),
    val sourceFilter: WatchSourceFilter = WatchSourceFilter.ALL,
    val ciFilter: WatchCiFilter = WatchCiFilter.ALL,
    val sortOrder: WatchSortOrder = WatchSortOrder.PINNED_UPDATED,
    val query: String = "",
    val isRefreshing: Boolean = false,
    val isAdding: Boolean = false,
    val addError: String? = null,
    val showAddDialog: Boolean = false,
    val isOnline: Boolean = true,
    val preferences: AppPreferences = AppPreferences(),
    val unreadAlerts: Int = 0
)

class RepoPulseViewModel(
    private val appContext: Context,
    val repository: RepoPulseRepository
) : ViewModel() {

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    // Watchlist filters
    private val _sourceFilter = MutableStateFlow(WatchSourceFilter.ALL)
    private val _ciFilter = MutableStateFlow(WatchCiFilter.ALL)
    private val _sortOrder = MutableStateFlow(WatchSortOrder.PINNED_UPDATED)
    private val _watchQuery = MutableStateFlow("")
    private val _isRefreshing = MutableStateFlow(false)
    private val _isAdding = MutableStateFlow(false)
    private val _addError = MutableStateFlow<String?>(null)
    private val _showAddDialog = MutableStateFlow(false)

    val starterStacks: List<StarterStack> = repository.starterStacks

    val preferences: StateFlow<AppPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val isOnline: StateFlow<Boolean> = repository.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.isNetworkAvailable())

    val unreadAlertCount: StateFlow<Int> = repository.unreadAlertCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val watchedIds: StateFlow<Set<String>> = repository.watchedIds
        .combine(MutableStateFlow(Unit)) { list, _ -> list.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val alerts: StateFlow<List<AlertEventEntity>> = repository.alerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingWatches: StateFlow<List<PendingWatchEntity>> = repository.pendingWatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cachedTrendingNpm: StateFlow<List<DiscoverCacheEntity>> =
        repository.observeLatestDiscoverBySource(SourceType.NPM, limit = 4)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allRuns: StateFlow<List<WorkflowRunEntity>> = repository.allWorkflowRuns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncWorkStatus: StateFlow<String> = SyncScheduler.observeSyncState(appContext)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Scheduled")

    val watchlistState: StateFlow<WatchlistUiState> = combine(
        repository.watchedItems,
        repository.savedFilters,
        _sourceFilter,
        _ciFilter,
        _sortOrder,
        _watchQuery,
        _isRefreshing,
        _isAdding,
        _addError,
        _showAddDialog,
        isOnline,
        preferences,
        unreadAlertCount
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val items = arr[0] as List<WatchedItemEntity>
        @Suppress("UNCHECKED_CAST")
        val saved = arr[1] as List<SavedFilterEntity>
        val src = arr[2] as WatchSourceFilter
        val ci = arr[3] as WatchCiFilter
        val sort = arr[4] as WatchSortOrder
        val q = arr[5] as String
        val refreshing = arr[6] as Boolean
        val adding = arr[7] as Boolean
        val err = arr[8] as String?
        val showAdd = arr[9] as Boolean
        val online = arr[10] as Boolean
        val prefs = arr[11] as AppPreferences
        val unread = arr[12] as Int

        val filtered = items.filter { item ->
            val srcMatch = when (src) {
                WatchSourceFilter.ALL -> true
                WatchSourceFilter.GITHUB -> item.sourceType == SourceType.GITHUB.name
                WatchSourceFilter.NPM -> item.sourceType == SourceType.NPM.name
            }
            val ciMatch = when (ci) {
                WatchCiFilter.ALL -> true
                WatchCiFilter.FAILING -> item.ciStatus == CiStatus.FAILING.name
                WatchCiFilter.PASSING -> item.ciStatus == CiStatus.PASSING.name
                WatchCiFilter.RUNNING -> item.ciStatus == CiStatus.RUNNING.name || item.ciStatus == CiStatus.QUEUED.name
                WatchCiFilter.PINNED -> item.isPinned
            }
            val queryMatch = q.isBlank() ||
                item.fullName.contains(q, ignoreCase = true) ||
                item.description.contains(q, ignoreCase = true) ||
                item.languageOrKeywords.contains(q, ignoreCase = true)
            srcMatch && ciMatch && queryMatch
        }.let { list ->
            when (sort) {
                WatchSortOrder.PINNED_UPDATED -> list.sortedWith(
                    compareByDescending<WatchedItemEntity> { it.isPinned }
                        .thenByDescending { it.ciStatus == CiStatus.FAILING.name }
                        .thenByDescending { it.lastSyncedAt }
                )
                WatchSortOrder.STARS_DOWNLOADS -> list.sortedWith(
                    compareByDescending<WatchedItemEntity> { it.isPinned }
                        .thenByDescending { it.starsOrDownloads }
                )
                WatchSortOrder.NAME -> list.sortedWith(
                    compareByDescending<WatchedItemEntity> { it.isPinned }
                        .thenBy { it.fullName.lowercase() }
                )
            }
        }

        WatchlistUiState(
            items = items,
            filteredItems = filtered,
            savedFilters = saved,
            sourceFilter = src,
            ciFilter = ci,
            sortOrder = sort,
            query = q,
            isRefreshing = refreshing,
            isAdding = adding,
            addError = err,
            showAddDialog = showAdd,
            isOnline = online,
            preferences = prefs,
            unreadAlerts = unread
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WatchlistUiState())

    // Discover state
    private val _discoverSource = MutableStateFlow(SourceType.GITHUB)
    val discoverSource: StateFlow<SourceType> = _discoverSource.asStateFlow()

    private val _discoverLanguage = MutableStateFlow("All")
    val discoverLanguage: StateFlow<String> = _discoverLanguage.asStateFlow()

    private val _discoverDaysBack = MutableStateFlow(7)
    val discoverDaysBack: StateFlow<Int> = _discoverDaysBack.asStateFlow()

    private val _discoverQuery = MutableStateFlow("")
    val discoverQuery: StateFlow<String> = _discoverQuery.asStateFlow()

    private val _discoverItems = MutableStateFlow<List<DiscoverCacheEntity>>(emptyList())
    val discoverItems: StateFlow<List<DiscoverCacheEntity>> = _discoverItems.asStateFlow()

    private val _discoverLoading = MutableStateFlow(false)
    val discoverLoading: StateFlow<Boolean> = _discoverLoading.asStateFlow()

    private val _discoverMinStars = MutableStateFlow(0)
    val discoverMinStars: StateFlow<Int> = _discoverMinStars.asStateFlow()

    private val _discoverMinDownloads = MutableStateFlow(0L)
    val discoverMinDownloads: StateFlow<Long> = _discoverMinDownloads.asStateFlow()

    private val _discoverTag = MutableStateFlow("All")
    val discoverTag: StateFlow<String> = _discoverTag.asStateFlow()

    private val _discoverSort = MutableStateFlow("stars")
    val discoverSort: StateFlow<String> = _discoverSort.asStateFlow()

    private val _discoverError = MutableStateFlow<String?>(null)
    val discoverError: StateFlow<String?> = _discoverError.asStateFlow()

    // CI Dashboard filter state
    private val _ciDashboardFilter = MutableStateFlow("ALL") // ALL, FAILING, PASSING, RUNNING, QUEUED
    val ciDashboardFilter: StateFlow<String> = _ciDashboardFilter.asStateFlow()

    private val _rerunningRunId = MutableStateFlow<Long?>(null)
    val rerunningRunId: StateFlow<Long?> = _rerunningRunId.asStateFlow()

    // Settings state
    private val _tokenVerifying = MutableStateFlow(false)
    val tokenVerifying: StateFlow<Boolean> = _tokenVerifying.asStateFlow()

    private val _tokenFeedback = MutableStateFlow<String?>(null)
    val tokenFeedback: StateFlow<String?> = _tokenFeedback.asStateFlow()

    private val _cacheSizeLabel = MutableStateFlow("0 KB")
    val cacheSizeLabel: StateFlow<String> = _cacheSizeLabel.asStateFlow()

    private val _exportJson = MutableStateFlow<String?>(null)
    val exportJson: StateFlow<String?> = _exportJson.asStateFlow()

    init {
        refreshCacheSize()
        loadDiscover()
        viewModelScope.launch {
            if (repository.isNetworkAvailable()) {
                repository.refreshTrendingNpmCache()
                SyncWorker.updateAllWidgets(appContext)
            }
        }
    }

    // Watchlist Actions
    fun setSourceFilter(filter: WatchSourceFilter) { _sourceFilter.value = filter }
    fun setCiFilter(filter: WatchCiFilter) { _ciFilter.value = filter }
    fun setSortOrder(order: WatchSortOrder) { _sortOrder.value = order }
    fun setWatchQuery(query: String) { _watchQuery.value = query }

    fun applySavedFilter(filter: SavedFilterEntity) {
        _sourceFilter.value = runCatching { WatchSourceFilter.valueOf(filter.sourceFilter) }
            .getOrDefault(WatchSourceFilter.ALL)
        _ciFilter.value = runCatching { WatchCiFilter.valueOf(filter.ciFilter) }
            .getOrDefault(WatchCiFilter.ALL)
        _sortOrder.value = runCatching { WatchSortOrder.valueOf(filter.sortOrder) }
            .getOrDefault(WatchSortOrder.PINNED_UPDATED)
        _watchQuery.value = filter.query
    }

    fun saveCurrentFilter(label: String) {
        viewModelScope.launch {
            repository.saveFilter(
                label = label,
                sourceFilter = _sourceFilter.value.name,
                ciFilter = _ciFilter.value.name,
                sortOrder = _sortOrder.value.name,
                query = _watchQuery.value
            )
            _snackbar.emit("Saved filter \"$label\"")
        }
    }

    fun deleteSavedFilter(id: Long) {
        viewModelScope.launch { repository.deleteFilter(id) }
    }

    fun openAddDialog() {
        _addError.value = null
        _showAddDialog.value = true
    }

    fun dismissAddDialog() {
        _showAddDialog.value = false
        _addError.value = null
    }

    fun addItem(source: SourceType, input: String) {
        viewModelScope.launch {
            _isAdding.value = true
            _addError.value = null
            val result = when (source) {
                SourceType.GITHUB -> repository.addGitHubRepo(input)
                SourceType.NPM -> repository.addNpmPackage(input)
            }
            _isAdding.value = false
            when (result) {
                is RepoResult.Success -> {
                    _showAddDialog.value = false
                    _snackbar.emit("Watching ${result.data.fullName}")
                    updateWidgets()
                }
                is RepoResult.QueuedOffline -> {
                    _showAddDialog.value = false
                    _snackbar.emit("Queued ${result.displayName} — will sync when online")
                }
                is RepoResult.Error -> _addError.value = result.message
            }
        }
    }

    fun removePendingWatch(id: String) {
        viewModelScope.launch {
            repository.removePendingWatch(id)
            _snackbar.emit("Removed from offline queue")
        }
    }

    fun addStarterStack(stack: StarterStack) {
        viewModelScope.launch {
            _isRefreshing.value = true
            val res = repository.addStarterStack(stack)
            _isRefreshing.value = false
            val msg = when {
                res.offline -> "Offline — reconnect to load starter stack."
                res.rateLimited -> "Loaded ${res.syncedCount} items (GitHub rate limit reached)."
                res.syncedCount > 0 -> "Added ${res.syncedCount} items from ${stack.title}."
                else -> "Could not load starter stack. Check connection."
            }
            _snackbar.emit(msg)
            updateWidgets()
        }
    }

    fun toggleWatchFromDiscover(item: DiscoverCacheEntity) {
        viewModelScope.launch {
            if (watchedIds.value.contains(item.id)) {
                repository.removeWatchedItem(item.id)
                _snackbar.emit("Removed ${item.fullName}")
            } else {
                val res = if (item.sourceType == SourceType.GITHUB.name) {
                    repository.addGitHubRepo(item.fullName)
                } else {
                    repository.addNpmPackage(item.fullName)
                }
                when (res) {
                    is RepoResult.Success -> _snackbar.emit("Watching ${item.fullName}")
                    is RepoResult.QueuedOffline -> _snackbar.emit("Queued ${res.displayName} for sync when online")
                    is RepoResult.Error -> _snackbar.emit(res.message)
                }
            }
            updateWidgets()
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isRefreshing.value = true
            val res = repository.syncAllWatched(emitAlerts = true)
            _isRefreshing.value = false
            when {
                res.offline -> _snackbar.emit("Offline — showing cached snapshots.")
                res.rateLimited -> _snackbar.emit("Synced ${res.syncedCount}. Rate limit reached.")
                res.failedCount > 0 -> _snackbar.emit("Synced ${res.syncedCount} (${res.failedCount} failed).")
                else -> _snackbar.emit("Synced ${res.syncedCount} item${if (res.syncedCount == 1) "" else "s"}.")
            }
            if (res.newAlerts.isNotEmpty()) {
                val p = repository.preferences.first()
                NotificationHelper.postAlerts(
                    appContext,
                    res.newAlerts,
                    p.notifyCiFailures,
                    p.notifyCiRecoveries,
                    p.notifyNewReleases
                )
            }
            updateWidgets()
            refreshCacheSize()
        }
    }

    fun refreshSingleItem(itemId: String) {
        viewModelScope.launch {
            _isRefreshing.value = true
            val res = repository.syncSingleItem(itemId, emitAlerts = true)
            _isRefreshing.value = false
            if (res is RepoResult.Error) {
                _snackbar.emit(res.message)
            } else {
                _snackbar.emit("Updated successfully.")
                updateWidgets()
            }
        }
    }

    fun togglePinned(item: WatchedItemEntity) {
        viewModelScope.launch {
            repository.togglePinned(item)
            updateWidgets()
        }
    }

    fun toggleNotifications(item: WatchedItemEntity) {
        viewModelScope.launch { repository.toggleNotifications(item) }
    }

    fun removeItem(id: String) {
        viewModelScope.launch {
            repository.removeWatchedItem(id)
            _snackbar.emit("Removed from watchlist")
            updateWidgets()
        }
    }

    // Discover actions
    fun setDiscoverSource(source: SourceType) {
        _discoverSource.value = source
        loadDiscover()
    }

    fun setDiscoverLanguage(lang: String) {
        _discoverLanguage.value = lang
        loadDiscover()
    }

    fun setDiscoverDaysBack(days: Int) {
        _discoverDaysBack.value = days
        loadDiscover()
    }

    fun setDiscoverMinStars(minStars: Int) {
        _discoverMinStars.value = minStars
        loadDiscover()
    }

    fun setDiscoverMinDownloads(minDownloads: Long) {
        _discoverMinDownloads.value = minDownloads
        loadDiscover()
    }

    fun setDiscoverTag(tag: String) {
        _discoverTag.value = tag
        loadDiscover()
    }

    fun setDiscoverSort(sort: String) {
        _discoverSort.value = sort
        loadDiscover()
    }

    fun resetDiscoverFilters() {
        _discoverLanguage.value = "All"
        _discoverDaysBack.value = 7
        _discoverMinStars.value = 0
        _discoverMinDownloads.value = 0L
        _discoverTag.value = "All"
        _discoverSort.value = "stars"
        _discoverQuery.value = ""
        loadDiscover()
    }

    fun setDiscoverQuery(query: String) {
        _discoverQuery.value = query
    }

    fun loadDiscover() {
        viewModelScope.launch {
            _discoverLoading.value = true
            _discoverError.value = null
            val res = if (_discoverSource.value == SourceType.GITHUB) {
                repository.discoverGitHub(
                    language = _discoverLanguage.value,
                    daysBack = _discoverDaysBack.value,
                    minStars = _discoverMinStars.value,
                    tag = _discoverTag.value,
                    query = _discoverQuery.value,
                    sort = _discoverSort.value
                )
            } else {
                repository.discoverNpm(
                    query = _discoverQuery.value,
                    minDownloads = _discoverMinDownloads.value,
                    tag = _discoverTag.value,
                    sort = _discoverSort.value
                )
            }
            _discoverLoading.value = false
            when (res) {
                is RepoResult.Success -> {
                    _discoverItems.value = res.data
                    if (_discoverSource.value == SourceType.NPM) updateWidgets()
                }
                is RepoResult.QueuedOffline -> Unit
                is RepoResult.Error -> _discoverError.value = res.message
            }
        }
    }

    // CI Dashboard actions
    fun setCiDashboardFilter(filter: String) {
        _ciDashboardFilter.value = filter
    }

    fun rerunWorkflow(run: WorkflowRunEntity, onNeedsToken: () -> Unit) {
        viewModelScope.launch {
            _rerunningRunId.value = run.runId
            val res = repository.rerunWorkflow(run.repoFullName, run.runId)
            _rerunningRunId.value = null
            when (res) {
                is RepoResult.Success -> _snackbar.emit("Re-run queued for ${run.workflowName}")
                is RepoResult.QueuedOffline -> _snackbar.emit("Queued offline for ${res.displayName}")
                is RepoResult.Error -> {
                    _snackbar.emit(res.message)
                    if (res.needsToken) onNeedsToken()
                }
            }
        }
    }

    // Alerts actions
    fun markAlertRead(id: Long) { viewModelScope.launch { repository.markAlertRead(id) } }
    fun markAllAlertsRead() { viewModelScope.launch { repository.markAllAlertsRead() } }
    fun clearAlerts() { viewModelScope.launch { repository.clearAlerts() } }

    // Settings actions
    fun verifyAndSaveToken(rawToken: String) {
        viewModelScope.launch {
            _tokenVerifying.value = true
            _tokenFeedback.value = null
            val res = repository.verifyAndSaveToken(rawToken)
            _tokenVerifying.value = false
            _tokenFeedback.value = when (res) {
                is RepoResult.Success -> "Verified and encrypted for @${res.data}"
                is RepoResult.QueuedOffline -> "Queued offline — connect to verify token."
                is RepoResult.Error -> res.message
            }
        }
    }

    fun clearToken() {
        viewModelScope.launch {
            repository.clearToken()
            _tokenFeedback.value = "Token cleared from device."
        }
    }

    fun setPollInterval(minutes: Int) {
        viewModelScope.launch {
            repository.setPollInterval(minutes)
            SyncScheduler.schedulePeriodic(appContext, minutes)
            _snackbar.emit(if (minutes <= 0) "Background checks disabled" else "Checking every ${formatInterval(minutes)}")
        }
    }

    fun triggerBackgroundSyncNow() {
        SyncScheduler.enqueueOneTime(appContext)
        viewModelScope.launch {
            _snackbar.emit("Release & CI check queued with WorkManager")
        }
    }

    fun setNotifyCiFailures(enabled: Boolean) { viewModelScope.launch { repository.setNotifyCiFailures(enabled) } }
    fun setNotifyCiRecoveries(enabled: Boolean) { viewModelScope.launch { repository.setNotifyCiRecoveries(enabled) } }
    fun setNotifyNewReleases(enabled: Boolean) { viewModelScope.launch { repository.setNotifyNewReleases(enabled) } }
    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { repository.setThemeMode(mode) } }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearCache()
            refreshCacheSize()
            _snackbar.emit("Offline cache cleared")
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch { _cacheSizeLabel.value = repository.getCacheSizeLabel() }
    }

    fun generateExportJson() {
        viewModelScope.launch { _exportJson.value = repository.exportWatchlistJson() }
    }

    fun dismissExportJson() { _exportJson.value = null }

    fun importWatchlistJson(json: String) {
        viewModelScope.launch {
            when (val res = repository.importWatchlistJson(json)) {
                is RepoResult.Success -> {
                    _snackbar.emit("Imported ${res.data} items.")
                    updateWidgets()
                }
                is RepoResult.QueuedOffline -> _snackbar.emit("Queued ${res.displayName} for sync when online")
                is RepoResult.Error -> _snackbar.emit(res.message)
            }
        }
    }

    private fun updateWidgets() {
        viewModelScope.launch {
            SyncWorker.updateAllWidgets(appContext)
        }
    }

    private fun formatInterval(minutes: Int): String = when {
        minutes >= 60 -> "${minutes / 60} hr"
        else -> "$minutes min"
    }
}

class RepoPulseViewModelFactory(
    private val appContext: Context,
    private val repository: RepoPulseRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RepoPulseViewModel::class.java)) {
            return RepoPulseViewModel(appContext, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
