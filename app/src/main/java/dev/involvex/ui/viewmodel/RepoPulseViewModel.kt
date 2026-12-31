package dev.involvex.ui.viewmodel

import android.content.Context
import android.net.Uri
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
import dev.involvex.data.repository.DiscoverPageMerge
import dev.involvex.data.repository.PagedDiscoverResult
import dev.involvex.data.repository.RepoPulseRepository
import dev.involvex.data.repository.RepoResult
import dev.involvex.data.repository.StarterStack
import dev.involvex.data.repository.WorkflowJobsUiState
import dev.involvex.work.NotificationHelper
import dev.involvex.work.SyncScheduler
import dev.involvex.work.SyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class WatchSourceFilter(val label: String) {
    ALL("All"),
    GITHUB("GitHub"),
    NPM("npm"),
    TOPIC("Topics")
}

enum class StarsViewMode(val prefValue: String) {
    STARS("stars"),
    LISTS("lists");

    companion object {
        fun fromPref(value: String): StarsViewMode =
            entries.firstOrNull { it.prefValue == value } ?: STARS
    }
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
    val addPrefillSource: SourceType? = null,
    val addPrefillInput: String = "",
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
    private val _addPrefillSource = MutableStateFlow<SourceType?>(null)
    private val _addPrefillInput = MutableStateFlow("")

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
        _addPrefillSource,
        _addPrefillInput,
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
        val prefillSource = arr[10] as SourceType?
        val prefillInput = arr[11] as String
        val online = arr[12] as Boolean
        val prefs = arr[13] as AppPreferences
        val unread = arr[14] as Int

        val filtered = items.filter { item ->
            val srcMatch = when (src) {
                WatchSourceFilter.ALL -> true
                WatchSourceFilter.GITHUB -> item.sourceType == SourceType.GITHUB.name
                WatchSourceFilter.NPM -> item.sourceType == SourceType.NPM.name
                WatchSourceFilter.TOPIC -> item.sourceType == SourceType.TOPIC.name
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
            addPrefillSource = prefillSource,
            addPrefillInput = prefillInput,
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

    private val _discoverPage = MutableStateFlow(1)
    private val _discoverHasMore = MutableStateFlow(false)
    val discoverHasMore: StateFlow<Boolean> = _discoverHasMore.asStateFlow()

    private val _discoverLoadingMore = MutableStateFlow(false)
    val discoverLoadingMore: StateFlow<Boolean> = _discoverLoadingMore.asStateFlow()
    private var discoverLoadGeneration = 0

    // CI Dashboard filter state
    private val _ciDashboardFilter = MutableStateFlow("ALL") // ALL, FAILING, PASSING, RUNNING, QUEUED
    val ciDashboardFilter: StateFlow<String> = _ciDashboardFilter.asStateFlow()

    private val _rerunningRunId = MutableStateFlow<Long?>(null)
    val rerunningRunId: StateFlow<Long?> = _rerunningRunId.asStateFlow()

    private val _runJobs = MutableStateFlow<WorkflowJobsUiState>(WorkflowJobsUiState.Idle)
    val runJobs: StateFlow<WorkflowJobsUiState> = _runJobs.asStateFlow()

    // Settings state
    private val _tokenVerifying = MutableStateFlow(false)
    val tokenVerifying: StateFlow<Boolean> = _tokenVerifying.asStateFlow()

    private val _tokenFeedback = MutableStateFlow<String?>(null)
    val tokenFeedback: StateFlow<String?> = _tokenFeedback.asStateFlow()

    private val _cacheSizeLabel = MutableStateFlow("0 KB")
    val cacheSizeLabel: StateFlow<String> = _cacheSizeLabel.asStateFlow()

    private val _exportJson = MutableStateFlow<String?>(null)
    val exportJson: StateFlow<String?> = _exportJson.asStateFlow()

    private val _starsItems = MutableStateFlow<List<DiscoverCacheEntity>>(emptyList())
    val starsItems: StateFlow<List<DiscoverCacheEntity>> = _starsItems.asStateFlow()

    private val _starLists = MutableStateFlow<List<dev.involvex.data.remote.StarListSummary>>(emptyList())
    val starLists: StateFlow<List<dev.involvex.data.remote.StarListSummary>> = _starLists.asStateFlow()

    private val _starsLoading = MutableStateFlow(false)
    val starsLoading: StateFlow<Boolean> = _starsLoading.asStateFlow()

    private val _starsError = MutableStateFlow<String?>(null)
    val starsError: StateFlow<String?> = _starsError.asStateFlow()

    private val _starsHasMore = MutableStateFlow(false)
    val starsHasMore: StateFlow<Boolean> = _starsHasMore.asStateFlow()

    private val _starsLoadingMore = MutableStateFlow(false)
    val starsLoadingMore: StateFlow<Boolean> = _starsLoadingMore.asStateFlow()

    private var starsEndCursor: String? = null
    private var starsRestPage: Int = 1
    private var starsUsedGraphQl: Boolean = false
    private var starListEndCursor: String? = null
    private var starsLoadGeneration = 0

    private val _topicFeed = MutableStateFlow<List<DiscoverCacheEntity>>(emptyList())
    val topicFeed: StateFlow<List<DiscoverCacheEntity>> = _topicFeed.asStateFlow()

    init {
        refreshCacheSize()
        loadDiscover()
        viewModelScope.launch {
            if (repository.isNetworkAvailable()) {
                repository.refreshTrendingNpmCache()
                SyncWorker.updateAllWidgets(appContext)
            }
        }
        viewModelScope.launch {
            preferences
                .map { Triple(it.showCiTab, it.githubUsername, it.hasToken) }
                .distinctUntilChanged()
                .collect { (showCiTab, _, _) ->
                    if (!showCiTab) {
                        loadStars(forceNetwork = true)
                    }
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

    fun openAddDialog(prefillSource: SourceType? = null, prefillInput: String = "") {
        _addError.value = null
        _addPrefillSource.value = prefillSource
        _addPrefillInput.value = prefillInput
        _showAddDialog.value = true
    }

    fun dismissAddDialog() {
        _showAddDialog.value = false
        _addError.value = null
        _addPrefillSource.value = null
        _addPrefillInput.value = ""
    }

    fun addItem(source: SourceType, input: String) {
        viewModelScope.launch {
            _isAdding.value = true
            _addError.value = null
            val result = when (source) {
                SourceType.GITHUB -> repository.addGitHubRepo(input)
                SourceType.NPM -> repository.addNpmPackage(input)
                SourceType.TOPIC -> repository.addGitHubTopic(input)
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
                val res = when (runCatching { SourceType.valueOf(item.sourceType) }.getOrDefault(SourceType.GITHUB)) {
                    SourceType.GITHUB -> repository.addGitHubRepo(item.fullName)
                    SourceType.NPM -> repository.addNpmPackage(item.fullName)
                    SourceType.TOPIC -> repository.addGitHubTopic(item.fullName)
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
                if (itemId.startsWith("topic:")) {
                    loadTopicFeed(itemId.removePrefix("topic:"))
                }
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
        val generation = ++discoverLoadGeneration
        viewModelScope.launch {
            _discoverLoading.value = true
            _discoverLoadingMore.value = false
            _discoverError.value = null
            _discoverPage.value = 1
            _discoverHasMore.value = false
            val res = when (_discoverSource.value) {
                SourceType.GITHUB, SourceType.TOPIC -> repository.discoverGitHub(
                    language = _discoverLanguage.value,
                    daysBack = _discoverDaysBack.value,
                    minStars = _discoverMinStars.value,
                    tag = _discoverTag.value,
                    query = _discoverQuery.value,
                    sort = _discoverSort.value
                )
                SourceType.NPM -> repository.discoverNpm(
                    query = _discoverQuery.value,
                    minDownloads = _discoverMinDownloads.value,
                    tag = _discoverTag.value,
                    sort = _discoverSort.value
                )
            }
            if (generation != discoverLoadGeneration) return@launch
            _discoverLoading.value = false
            when (res) {
                is RepoResult.Success -> {
                    _discoverItems.value = res.data.items
                    _discoverHasMore.value = res.data.hasMore
                    _discoverPage.value = res.data.page
                    if (_discoverSource.value == SourceType.NPM) updateWidgets()
                }
                is RepoResult.QueuedOffline -> Unit
                is RepoResult.Error -> _discoverError.value = res.message
            }
        }
    }

    fun loadMoreDiscover() {
        if (_discoverLoading.value || _discoverLoadingMore.value || !_discoverHasMore.value) return
        val generation = discoverLoadGeneration
        viewModelScope.launch {
            _discoverLoadingMore.value = true
            _discoverError.value = null
            val nextPage = _discoverPage.value + 1
            val res = when (_discoverSource.value) {
                SourceType.GITHUB, SourceType.TOPIC -> repository.discoverGitHub(
                    language = _discoverLanguage.value,
                    daysBack = _discoverDaysBack.value,
                    minStars = _discoverMinStars.value,
                    tag = _discoverTag.value,
                    query = _discoverQuery.value,
                    sort = _discoverSort.value,
                    page = nextPage,
                    append = true
                )
                SourceType.NPM -> repository.discoverNpm(
                    query = _discoverQuery.value,
                    minDownloads = _discoverMinDownloads.value,
                    tag = _discoverTag.value,
                    sort = _discoverSort.value,
                    page = nextPage,
                    append = true
                )
            }
            if (generation != discoverLoadGeneration) return@launch
            _discoverLoadingMore.value = false
            when (res) {
                is RepoResult.Success -> {
                    _discoverItems.value = DiscoverPageMerge.merge(_discoverItems.value, res.data.items)
                    _discoverHasMore.value = res.data.hasMore
                    _discoverPage.value = nextPage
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

    fun loadWorkflowJobs(run: WorkflowRunEntity) {
        viewModelScope.launch {
            _runJobs.value = WorkflowJobsUiState.Loading(run.runId)
            when (val res = repository.getWorkflowRunJobs(run.repoFullName, run.runId)) {
                is RepoResult.Success -> _runJobs.value = WorkflowJobsUiState.Ready(run.runId, res.data)
                is RepoResult.QueuedOffline -> _runJobs.value = WorkflowJobsUiState.Failed(
                    run.runId,
                    "Queued offline for ${res.displayName}"
                )
                is RepoResult.Error -> _runJobs.value = WorkflowJobsUiState.Failed(run.runId, res.message)
            }
        }
    }

    fun clearWorkflowJobs() {
        _runJobs.value = WorkflowJobsUiState.Idle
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
    fun setShowCiTab(enabled: Boolean) { viewModelScope.launch { repository.setShowCiTab(enabled) } }
    fun setGithubUsername(username: String) { viewModelScope.launch { repository.setGithubUsername(username) } }

    fun watchDiscoverTopic(tag: String) {
        viewModelScope.launch {
            when (val res = repository.addGitHubTopic(tag)) {
                is RepoResult.Success -> {
                    _snackbar.emit("Watching #${res.data.fullName}")
                    updateWidgets()
                }
                is RepoResult.QueuedOffline -> _snackbar.emit("Queued ${res.displayName} — will sync when online")
                is RepoResult.Error -> _snackbar.emit(res.message)
            }
        }
    }

    fun loadTopicFeed(slug: String) {
        viewModelScope.launch {
            _topicFeed.value = repository.getDiscoverCacheRecent(
                dev.involvex.data.repository.TopicSlugParser.cacheKey(slug)
            )
        }
    }

    fun openCachedRepo(item: DiscoverCacheEntity, onReady: (String) -> Unit) {
        viewModelScope.launch {
            repository.seedDiscoverItem(item)
            onReady("gh:${item.fullName}")
        }
    }

    fun setStarsViewMode(mode: StarsViewMode) {
        viewModelScope.launch {
            repository.setStarsViewMode(mode.prefValue)
            loadStars(forceNetwork = true)
        }
    }

    fun selectStarList(listId: String) {
        viewModelScope.launch {
            repository.setSelectedStarListId(listId)
            loadStars(forceNetwork = true)
        }
    }

    fun loadStars(forceNetwork: Boolean = true) {
        val generation = ++starsLoadGeneration
        viewModelScope.launch {
            _starsLoading.value = true
            _starsLoadingMore.value = false
            _starsError.value = null
            _starsHasMore.value = false
            starsEndCursor = null
            starsRestPage = 1
            starsUsedGraphQl = false
            starListEndCursor = null
            val prefs = repository.preferences.first()
            val mode = StarsViewMode.fromPref(prefs.starsViewMode)
            if (!forceNetwork) {
                _starLists.value = repository.loadStarLists()
            }
            var listFeed = false
            val result = if (mode == StarsViewMode.LISTS) {
                val listsResult = repository.refreshStarredNews()
                _starLists.value = repository.loadStarLists()
                val selected = prefs.selectedStarListId.ifBlank { _starLists.value.firstOrNull()?.id.orEmpty() }
                if (selected.isBlank()) {
                    listsResult
                } else {
                    if (prefs.selectedStarListId.isBlank()) {
                        repository.setSelectedStarListId(selected)
                    }
                    listFeed = true
                    repository.refreshStarListItems(selected)
                }
            } else {
                repository.refreshStarredNews().also {
                    _starLists.value = repository.loadStarLists()
                }
            }
            if (generation != starsLoadGeneration) return@launch
            _starsLoading.value = false
            when (result) {
                is RepoResult.Success -> applyStarsPage(result.data, listFeed = listFeed, replace = true)
                is RepoResult.QueuedOffline -> Unit
                is RepoResult.Error -> {
                    _starsError.value = result.message
                    if (_starsItems.value.isEmpty()) {
                        _starsItems.value = emptyList()
                    }
                }
            }
        }
    }

    fun loadMoreStars() {
        if (_starsLoading.value || _starsLoadingMore.value || !_starsHasMore.value) return
        val generation = starsLoadGeneration
        viewModelScope.launch {
            _starsLoadingMore.value = true
            _starsError.value = null
            val prefs = repository.preferences.first()
            val mode = StarsViewMode.fromPref(prefs.starsViewMode)
            val selected = prefs.selectedStarListId.ifBlank { _starLists.value.firstOrNull()?.id.orEmpty() }
            val listFeed = mode == StarsViewMode.LISTS && selected.isNotBlank()
            val result = if (listFeed) {
                repository.refreshStarListItems(selected, after = starListEndCursor, append = true)
            } else {
                repository.refreshStarredNews(
                    after = starsEndCursor,
                    restPage = starsRestPage + 1,
                    append = true,
                    useGraphQl = starsUsedGraphQl
                )
            }
            if (generation != starsLoadGeneration) return@launch
            _starsLoadingMore.value = false
            when (result) {
                is RepoResult.Success -> applyStarsPage(result.data, listFeed = listFeed, replace = false)
                is RepoResult.QueuedOffline -> Unit
                is RepoResult.Error -> _starsError.value = result.message
            }
        }
    }

    private fun applyStarsPage(page: PagedDiscoverResult, listFeed: Boolean, replace: Boolean) {
        _starsItems.value = if (replace) {
            page.items
        } else {
            DiscoverPageMerge.merge(_starsItems.value, page.items) { it.fullName }
        }
        _starsHasMore.value = page.hasMore
        if (listFeed) {
            starListEndCursor = page.endCursor
        } else {
            starsEndCursor = page.endCursor
            starsRestPage = page.restPage
            starsUsedGraphQl = page.usedGraphQl
        }
    }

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
            applyImportResult(repository.importWatchlistJson(json))
        }
    }

    fun saveBackupToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = repository.exportWatchlistJson()
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to write backup file.")
                }
                _snackbar.emit("Backup saved.")
            } catch (_: Exception) {
                _snackbar.emit("Could not save backup file.")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val json = try {
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
            } catch (_: Exception) {
                null
            }
            if (json.isNullOrBlank()) {
                _snackbar.emit("Could not read backup file.")
                return@launch
            }
            applyImportResult(repository.importWatchlistJson(json))
        }
    }

    private suspend fun applyImportResult(res: RepoResult<Int>) {
        when (res) {
            is RepoResult.Success -> {
                _snackbar.emit("Imported ${res.data} items.")
                updateWidgets()
            }
            is RepoResult.QueuedOffline -> _snackbar.emit("Queued ${res.displayName} for sync when online")
            is RepoResult.Error -> _snackbar.emit(res.message)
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
