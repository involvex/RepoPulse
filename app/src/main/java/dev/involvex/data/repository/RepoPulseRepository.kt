package dev.involvex.data.repository

import android.content.Context
import dev.involvex.data.local.AlertEventEntity
import dev.involvex.data.local.AlertType
import dev.involvex.data.local.AppPreferences
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.PendingWatchEntity
import dev.involvex.data.local.PreferencesManager
import dev.involvex.data.local.ReleaseNoteEntity
import dev.involvex.data.local.RepoPulseDatabase
import dev.involvex.data.local.SavedFilterEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.ThemeMode
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.data.local.WorkflowRunEntity
import dev.involvex.data.remote.ApiClientFactory
import dev.involvex.data.remote.GitHubReleaseDto
import dev.involvex.data.remote.GitHubRepoDto
import dev.involvex.data.remote.GitHubWorkflowRunDto
import dev.involvex.data.remote.NetworkMonitor
import dev.involvex.data.remote.StarListSummary
import dev.involvex.data.remote.StarListsPagePayload
import dev.involvex.data.remote.StarredRepoNews
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicReference

data class SyncResult(
    val syncedCount: Int,
    val failedCount: Int,
    val newAlerts: List<AlertEventEntity>,
    val rateLimited: Boolean = false,
    val offline: Boolean = false
)

data class StarterStack(
    val id: String,
    val title: String,
    val subtitle: String,
    val githubRepos: List<String>,
    val npmPackages: List<String>
)

sealed interface RepoResult<out T> {
    data class Success<T>(val data: T) : RepoResult<T>
    data class QueuedOffline(val displayName: String) : RepoResult<Nothing>
    data class Error(val message: String, val isRateLimit: Boolean = false, val needsToken: Boolean = false) : RepoResult<Nothing>
}

class RepoPulseRepository(
    private val context: Context,
    private val database: RepoPulseDatabase,
    private val preferencesManager: PreferencesManager,
    private val apiFactory: ApiClientFactory,
    private val networkMonitor: NetworkMonitor,
    private val cachedTokenRef: AtomicReference<String?>
) {
    companion object {
        const val DAILY_TRENDING_NPM_KEY = "NPM:daily-trending"
        const val STARS_LISTS_KEY_PREFIX = "STARS:lists:"
        fun starsCacheKey(login: String) = "STARS:$login"
        fun starListCacheKey(listId: String) = "STARS:list:$listId"
        fun starsListsMetaKey(login: String) = "$STARS_LISTS_KEY_PREFIX$login"
    }

    private val watchedDao = database.watchedItemDao()
    private val runDao = database.workflowRunDao()
    private val alertDao = database.alertEventDao()
    private val filterDao = database.savedFilterDao()
    private val discoverDao = database.discoverCacheDao()
    private val pendingDao = database.pendingWatchDao()
    private val releaseNoteDao = database.releaseNoteDao()
    private val starsCacheLoginRef = AtomicReference("me")

    val watchedItems: Flow<List<WatchedItemEntity>> = watchedDao.observeAll()
    val pendingWatches: Flow<List<PendingWatchEntity>> = pendingDao.observeAll()
    val watchedIds: Flow<List<String>> = watchedDao.observeWatchedIds()
    val allWorkflowRuns: Flow<List<WorkflowRunEntity>> = runDao.observeAllRuns()
    val alerts: Flow<List<AlertEventEntity>> = alertDao.observeAll()
    val unreadAlertCount: Flow<Int> = alertDao.observeUnreadCount()
    val savedFilters: Flow<List<SavedFilterEntity>> = filterDao.observeAll()
    val preferences: Flow<AppPreferences> = preferencesManager.preferences
    val isOnline: Flow<Boolean> = networkMonitor.isOnline

    fun observeItem(id: String): Flow<WatchedItemEntity?> = watchedDao.observeById(id)
    fun observeDiscoverItem(id: String): Flow<DiscoverCacheEntity?> = discoverDao.observeById(id)
    fun observeRunsForItem(itemId: String): Flow<List<WorkflowRunEntity>> =
        runDao.observeRunsForItem(itemId)

    fun observeReleaseNotesForItem(itemId: String): Flow<List<ReleaseNoteEntity>> =
        releaseNoteDao.observeNotesForItem(itemId)

    fun observeDiscoverCache(cacheKey: String): Flow<List<DiscoverCacheEntity>> =
        discoverDao.observeByCacheKey(cacheKey)

    fun observeDiscoverCacheRecent(cacheKey: String): Flow<List<DiscoverCacheEntity>> =
        discoverDao.observeByCacheKeyRecent(cacheKey)

    suspend fun getDiscoverCacheRecent(cacheKey: String): List<DiscoverCacheEntity> =
        withContext(Dispatchers.IO) { discoverDao.getByCacheKeyRecent(cacheKey) }

    fun observeLatestDiscoverBySource(sourceType: SourceType, limit: Int = 10): Flow<List<DiscoverCacheEntity>> =
        discoverDao.observeLatestBySource(sourceType.name, limit)

    fun isNetworkAvailable(): Boolean = networkMonitor.isCurrentlyOnline()

    val starterStacks: List<StarterStack> = listOf(
        StarterStack(
            id = "android_kotlin",
            title = "Android & Kotlin",
            subtitle = "Compose, Coroutines, OkHttp, and Retrofit",
            githubRepos = listOf("Kotlin/kotlinx.coroutines", "square/okhttp", "square/retrofit"),
            npmPackages = emptyList()
        ),
        StarterStack(
            id = "web_ts",
            title = "TypeScript & Web",
            subtitle = "React, Vite, Next.js, and TanStack Query",
            githubRepos = listOf("vitejs/vite", "facebook/react"),
            npmPackages = listOf("typescript", "zod", "@tanstack/react-query")
        ),
        StarterStack(
            id = "devops_cli",
            title = "DevOps & Tooling",
            subtitle = "GitHub CLI, Act, and esbuild",
            githubRepos = listOf("cli/cli", "nektos/act"),
            npmPackages = listOf("esbuild", "vitest")
        )
    )

    suspend fun addStarterStack(stack: StarterStack): SyncResult = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyOnline()) {
            return@withContext SyncResult(0, stack.githubRepos.size + stack.npmPackages.size, emptyList(), offline = true)
        }
        var ok = 0
        var fail = 0
        var rateLimited = false
        coroutineScope {
            val ghJobs = stack.githubRepos.map { repo ->
                async { addGitHubRepo(repo) }
            }
            val npmJobs = stack.npmPackages.map { pkg ->
                async { addNpmPackage(pkg) }
            }
            (ghJobs + npmJobs).awaitAll().forEach { res ->
                when (res) {
                    is RepoResult.Success -> ok++
                    is RepoResult.QueuedOffline -> Unit
                    is RepoResult.Error -> {
                        fail++
                        if (res.isRateLimit) rateLimited = true
                    }
                }
            }
        }
        if (ok > 0) preferencesManager.setLastGlobalSyncAt(System.currentTimeMillis())
        SyncResult(ok, fail, emptyList(), rateLimited = rateLimited)
    }

    suspend fun addGitHubRepo(rawInput: String): RepoResult<WatchedItemEntity> = withContext(Dispatchers.IO) {
        val cleaned = SharedWatchParser.stripGitHubInput(rawInput)
        val parts = cleaned.split("/")
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return@withContext RepoResult.Error("Enter a valid GitHub slug like owner/repo.")
        }
        val owner = parts[0]
        val repo = parts[1]
        val fullName = "$owner/$repo"
        if (!networkMonitor.isCurrentlyOnline()) {
            pendingDao.upsert(
                PendingWatchEntity(
                    id = "gh:$fullName",
                    sourceType = SourceType.GITHUB.name,
                    rawInput = fullName,
                    displayName = fullName,
                    queuedAt = System.currentTimeMillis()
                )
            )
            return@withContext RepoResult.QueuedOffline(fullName)
        }
        val result = fetchAndSaveGitHubRepo(owner, repo, existing = watchedDao.getById("gh:$fullName"), emitAlerts = false)
        if (result is RepoResult.Success) {
            pendingDao.deleteById("gh:$fullName")
        }
        result
    }

    suspend fun addNpmPackage(rawInput: String): RepoResult<WatchedItemEntity> = withContext(Dispatchers.IO) {
        val pkgName = SharedWatchParser.stripNpmInput(rawInput)
        if (pkgName.isBlank() || pkgName.contains(" ")) {
            return@withContext RepoResult.Error("Enter a valid npm package name (e.g., vite or @types/node).")
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            pendingDao.upsert(
                PendingWatchEntity(
                    id = "npm:$pkgName",
                    sourceType = SourceType.NPM.name,
                    rawInput = pkgName,
                    displayName = pkgName,
                    queuedAt = System.currentTimeMillis()
                )
            )
            return@withContext RepoResult.QueuedOffline(pkgName)
        }
        val result = fetchAndSaveNpmPackage(pkgName, existing = watchedDao.getById("npm:$pkgName"), emitAlerts = false)
        if (result is RepoResult.Success) {
            pendingDao.deleteById("npm:$pkgName")
        }
        result
    }

    suspend fun addGitHubTopic(rawInput: String): RepoResult<WatchedItemEntity> = withContext(Dispatchers.IO) {
        val slug = TopicSlugParser.parse(rawInput)
            ?: return@withContext RepoResult.Error("Enter a GitHub topic like compose or https://github.com/topics/android.")
        val id = TopicSlugParser.watchId(slug)
        if (!networkMonitor.isCurrentlyOnline()) {
            pendingDao.upsert(
                PendingWatchEntity(
                    id = id,
                    sourceType = SourceType.TOPIC.name,
                    rawInput = slug,
                    displayName = "#$slug",
                    queuedAt = System.currentTimeMillis()
                )
            )
            return@withContext RepoResult.QueuedOffline("#$slug")
        }
        val result = fetchAndSaveGitHubTopic(slug, existing = watchedDao.getById(id), emitAlerts = false)
        if (result is RepoResult.Success) {
            pendingDao.deleteById(id)
        }
        result
    }

    suspend fun removePendingWatch(id: String) = withContext(Dispatchers.IO) {
        pendingDao.deleteById(id)
    }

    suspend fun syncPendingQueue(): Int = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyOnline()) return@withContext 0
        val pending = pendingDao.getAll()
        if (pending.isEmpty()) return@withContext 0
        var resolved = 0
        pending.forEach { entry ->
            val res = when (sourceTypeOf(entry.sourceType)) {
                SourceType.NPM -> addNpmPackage(entry.rawInput)
                SourceType.TOPIC -> addGitHubTopic(entry.rawInput)
                SourceType.GITHUB -> addGitHubRepo(entry.rawInput)
            }
            if (res is RepoResult.Success) {
                pendingDao.deleteById(entry.id)
                resolved++
            }
        }
        resolved
    }

    suspend fun removeWatchedItem(id: String) = withContext(Dispatchers.IO) {
        runDao.deleteForItem(id)
        releaseNoteDao.deleteForItem(id)
        watchedDao.deleteById(id)
    }

    suspend fun togglePinned(item: WatchedItemEntity) = withContext(Dispatchers.IO) {
        watchedDao.setPinned(item.id, !item.isPinned)
    }

    suspend fun toggleNotifications(item: WatchedItemEntity) = withContext(Dispatchers.IO) {
        watchedDao.setNotificationsEnabled(item.id, !item.notificationsEnabled)
    }

    suspend fun markAlertRead(id: Long) = withContext(Dispatchers.IO) {
        alertDao.markRead(id)
    }

    suspend fun markAllAlertsRead() = withContext(Dispatchers.IO) {
        alertDao.markAllRead()
    }

    suspend fun clearAlerts() = withContext(Dispatchers.IO) {
        alertDao.clearAll()
    }

    suspend fun saveFilter(
        label: String,
        sourceFilter: String,
        ciFilter: String,
        sortOrder: String,
        query: String
    ) = withContext(Dispatchers.IO) {
        if (label.isBlank()) return@withContext
        filterDao.insert(
            SavedFilterEntity(
                label = label.trim(),
                sourceFilter = sourceFilter,
                ciFilter = ciFilter,
                sortOrder = sortOrder,
                query = query.trim()
            )
        )
    }

    suspend fun deleteFilter(id: Long) = withContext(Dispatchers.IO) {
        filterDao.deleteById(id)
    }

    suspend fun syncSingleItem(itemId: String, emitAlerts: Boolean = true): RepoResult<WatchedItemEntity> =
        withContext(Dispatchers.IO) {
            val existing = watchedDao.getById(itemId)
                ?: return@withContext RepoResult.Error("Item not found in watchlist.")
            if (!networkMonitor.isCurrentlyOnline()) {
                return@withContext RepoResult.Error("Offline — showing cached data.")
            }
            when (sourceTypeOf(existing.sourceType)) {
                SourceType.GITHUB -> {
                    val parts = existing.fullName.split("/")
                    if (parts.size != 2) return@withContext RepoResult.Error("Invalid repository slug.")
                    fetchAndSaveGitHubRepo(parts[0], parts[1], existing = existing, emitAlerts = emitAlerts)
                }
                SourceType.NPM -> fetchAndSaveNpmPackage(existing.fullName, existing = existing, emitAlerts = emitAlerts)
                SourceType.TOPIC -> fetchAndSaveGitHubTopic(existing.fullName, existing = existing, emitAlerts = emitAlerts)
            }
        }

    suspend fun syncAllWatched(emitAlerts: Boolean = true): SyncResult = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyOnline()) {
            return@withContext SyncResult(0, 0, emptyList(), offline = true)
        }
        syncPendingQueue()
        val items = watchedDao.getAll()
        if (items.isEmpty()) {
            preferencesManager.setLastGlobalSyncAt(System.currentTimeMillis())
            return@withContext SyncResult(0, 0, emptyList())
        }
        var ok = 0
        var fail = 0
        var rateLimited = false
        val collectedAlerts = mutableListOf<AlertEventEntity>()

        coroutineScope {
            val deferreds = items.map { item ->
                async {
                    when (sourceTypeOf(item.sourceType)) {
                        SourceType.GITHUB -> {
                            val parts = item.fullName.split("/")
                            if (parts.size == 2) {
                                fetchAndSaveGitHubRepoWithAlerts(parts[0], parts[1], item, emitAlerts)
                            } else {
                                Triple(RepoResult.Error("Invalid repo name"), emptyList<AlertEventEntity>(), false)
                            }
                        }
                        SourceType.NPM -> fetchAndSaveNpmPackageWithAlerts(item.fullName, item, emitAlerts)
                        SourceType.TOPIC -> fetchAndSaveGitHubTopicWithAlerts(item.fullName, item, emitAlerts)
                    }
                }
            }
            deferreds.awaitAll().forEach { (res, alerts, isRate) ->
                if (res is RepoResult.Success) {
                    ok++
                    collectedAlerts.addAll(alerts)
                } else {
                    fail++
                    if (isRate) rateLimited = true
                }
            }
        }
        if (ok > 0) {
            preferencesManager.setLastGlobalSyncAt(System.currentTimeMillis())
        }
        SyncResult(ok, fail, collectedAlerts, rateLimited = rateLimited)
    }

    private suspend fun fetchAndSaveGitHubRepo(
        owner: String,
        repo: String,
        existing: WatchedItemEntity?,
        emitAlerts: Boolean
    ): RepoResult<WatchedItemEntity> =
        fetchAndSaveGitHubRepoWithAlerts(owner, repo, existing, emitAlerts).first

    private suspend fun fetchAndSaveGitHubRepoWithAlerts(
        owner: String,
        repo: String,
        existing: WatchedItemEntity?,
        emitAlerts: Boolean
    ): Triple<RepoResult<WatchedItemEntity>, List<AlertEventEntity>, Boolean> {
        return try {
            val repoResp = apiFactory.gitHubApi.getRepository(owner, repo)
            if (!repoResp.isSuccessful) {
                val code = repoResp.code()
                val isRate = code == 429 || (code == 403 && repoResp.headers()["x-ratelimit-remaining"] == "0")
                val msg = when {
                    isRate -> "GitHub rate limit reached. Add a token in Settings for 5,000 req/hr."
                    code == 404 -> "Repository $owner/$repo not found (or private without a token)."
                    code == 401 -> "GitHub token is invalid or expired."
                    else -> "GitHub error ($code) fetching $owner/$repo."
                }
                return Triple(RepoResult.Error(msg, isRateLimit = isRate), emptyList(), isRate)
            }
            val dto = repoResp.body() ?: return Triple(
                RepoResult.Error("Empty response from GitHub."),
                emptyList(),
                false
            )
            val id = "gh:${dto.fullName}"
            val releaseCache = cacheGitHubReleaseNotes(owner, repo, id)
            val cachedNotes = releaseCache.notes
            val latestCached = cachedNotes.firstOrNull()
            val releaseDto = if (latestCached == null) releaseCache.latestRelease else null
            val latestVersion = latestCached?.version?.takeIf { it.isNotBlank() }
                ?: releaseDto?.tagName?.takeIf { it.isNotBlank() }
                ?: existing?.latestVersion.orEmpty().ifBlank { dto.defaultBranch }
            val releaseSummary = latestCached?.let { ReleaseNoteMapper.summary(it.bodyMarkdown, it.title) }
                ?.takeIf { it.isNotBlank() }
                ?: releaseDto?.let { ReleaseNoteMapper.summary(it.body, it.name) }?.takeIf { it.isNotBlank() }
                ?: existing?.latestReleaseSummary.orEmpty()

            val runsResp = runCatching { apiFactory.gitHubApi.getWorkflowRuns(owner, repo, perPage = 10) }.getOrNull()
            val runDtos = if (runsResp?.isSuccessful == true) runsResp.body()?.workflowRuns.orEmpty() else emptyList()
            val mappedRuns = runDtos.map { mapWorkflowRun(it, id, dto.fullName) }
            val ciStatus = deriveCiStatus(mappedRuns, existing?.ciStatus)

            val now = System.currentTimeMillis()
            val entity = WatchedItemEntity(
                id = id,
                sourceType = SourceType.GITHUB.name,
                fullName = dto.fullName,
                description = dto.description.orEmpty().ifBlank { "No description provided." },
                ownerOrScope = dto.owner.login,
                languageOrKeywords = dto.language.orEmpty().ifBlank { "Code" },
                starsOrDownloads = dto.stargazersCount,
                weeklyDownloadTrendJson = existing?.weeklyDownloadTrendJson ?: "[]",
                latestVersion = latestVersion,
                latestReleaseSummary = releaseSummary,
                ciStatus = ciStatus.name,
                openIssuesCount = dto.openIssuesCount,
                defaultBranch = dto.defaultBranch,
                isPinned = existing?.isPinned ?: false,
                notificationsEnabled = existing?.notificationsEnabled ?: true,
                lastSyncedAt = now,
                htmlUrl = dto.htmlUrl.ifBlank { "https://github.com/${dto.fullName}" }
            )

            watchedDao.upsert(entity)
            if (mappedRuns.isNotEmpty()) {
                runDao.upsertAll(mappedRuns)
            }

            val createdAlerts = mutableListOf<AlertEventEntity>()
            if (emitAlerts && existing != null && existing.notificationsEnabled) {
                if (existing.ciStatus != ciStatus.name) {
                    if (ciStatus == CiStatus.FAILING) {
                        createdAlerts.add(
                            AlertEventEntity(
                                watchedItemId = entity.id,
                                itemTitle = entity.fullName,
                                alertType = AlertType.CI_FAILURE.name,
                                message = "GitHub Actions workflow failed on ${mappedRuns.firstOrNull()?.branch ?: entity.defaultBranch}.",
                                createdAt = now
                            )
                        )
                    } else if (existing.ciStatus == CiStatus.FAILING.name && ciStatus == CiStatus.PASSING) {
                        createdAlerts.add(
                            AlertEventEntity(
                                watchedItemId = entity.id,
                                itemTitle = entity.fullName,
                                alertType = AlertType.CI_RECOVERY.name,
                                message = "CI pipeline recovered and is passing again.",
                                createdAt = now
                            )
                        )
                    }
                }
                if ((latestCached != null || releaseDto != null) && existing.latestVersion.isNotBlank() &&
                    existing.latestVersion != latestVersion && latestVersion != dto.defaultBranch
                ) {
                    val releaseTitle = (latestCached?.title ?: releaseDto?.name)?.trim()
                        ?.takeIf { it.isNotBlank() && it != latestVersion }
                    val firstNoteLine = (latestCached?.bodyMarkdown ?: releaseDto?.body)?.lineSequence()
                        ?.map { it.trim() }
                        ?.firstOrNull { it.isNotBlank() }
                        ?.take(140)
                    val detailSuffix = when {
                        releaseTitle != null -> " — $releaseTitle"
                        firstNoteLine != null -> " — $firstNoteLine"
                        else -> ""
                    }
                    createdAlerts.add(
                        AlertEventEntity(
                            watchedItemId = entity.id,
                            itemTitle = entity.fullName,
                            alertType = AlertType.NEW_RELEASE.name,
                            message = "New release $latestVersion published$detailSuffix",
                            createdAt = now
                        )
                    )
                }
                if (createdAlerts.isNotEmpty()) {
                    alertDao.insertAll(createdAlerts)
                }
            }
            Triple(RepoResult.Success(entity), createdAlerts, false)
        } catch (e: Exception) {
            Triple(RepoResult.Error("Network error: ${e.localizedMessage ?: "Unable to reach GitHub"}"), emptyList(), false)
        }
    }

    private data class GitHubReleaseCache(
        val notes: List<ReleaseNoteEntity>,
        val latestRelease: GitHubReleaseDto?
    )

    private suspend fun cacheGitHubReleaseNotes(
        owner: String,
        repo: String,
        itemId: String
    ): GitHubReleaseCache {
        val cached = releaseNoteDao.getNotesForItem(itemId)
        val latestResp = runCatching {
            apiFactory.gitHubApi.getLatestRelease(owner, repo)
        }.getOrNull()
        val latestRelease = if (latestResp?.isSuccessful == true) latestResp.body() else null
        val latestTag = latestRelease?.tagName?.trim()?.takeIf { it.isNotBlank() }

        if (!ReleaseNotesCachePolicy.shouldFetchHistory(cached.firstOrNull()?.version, latestTag)) {
            return GitHubReleaseCache(cached, latestRelease)
        }

        val releasesResp = runCatching {
            apiFactory.gitHubApi.getReleases(owner, repo, perPage = 10)
        }.getOrNull()
        if (releasesResp?.isSuccessful == true) {
            val now = System.currentTimeMillis()
            val notes = releasesResp.body().orEmpty().mapNotNull { dto ->
                ReleaseNoteMapper.fromGitHub(dto, itemId, owner, repo, now)
            }
            if (notes.isNotEmpty()) {
                releaseNoteDao.upsertAll(notes)
            }
            val stored = releaseNoteDao.getNotesForItem(itemId)
            return GitHubReleaseCache(stored.ifEmpty { notes }, latestRelease)
        }
        return GitHubReleaseCache(cached, latestRelease)
    }

    private fun mapWorkflowRun(dto: GitHubWorkflowRunDto, itemId: String, fullName: String): WorkflowRunEntity {
        val startedMs = TimeFormatting.parseIsoToEpochMs(dto.runStartedAt ?: dto.createdAt)
        val updatedMs = TimeFormatting.parseIsoToEpochMs(dto.updatedAt ?: dto.createdAt)
        val durationSec = if (startedMs > 0L && updatedMs >= startedMs) {
            (updatedMs - startedMs) / 1000L
        } else 0L
        return WorkflowRunEntity(
            runId = dto.id,
            watchedItemId = itemId,
            repoFullName = fullName,
            workflowName = dto.name?.takeIf { it.isNotBlank() } ?: "Workflow",
            displayTitle = dto.displayTitle?.takeIf { it.isNotBlank() } ?: dto.name ?: "Run #${dto.id}",
            branch = dto.headBranch?.takeIf { it.isNotBlank() } ?: "main",
            commitSha = dto.headSha?.take(7) ?: "—",
            status = dto.status ?: "completed",
            conclusion = dto.conclusion,
            durationSeconds = durationSec,
            actorLogin = dto.actor?.login ?: "github",
            event = dto.event ?: "push",
            runUrl = dto.htmlUrl ?: "https://github.com/$fullName/actions/runs/${dto.id}",
            updatedAt = dto.updatedAt ?: "",
            updatedEpochMs = if (updatedMs > 0L) updatedMs else System.currentTimeMillis()
        )
    }

    private fun deriveCiStatus(runs: List<WorkflowRunEntity>, fallback: String?): CiStatus {
        val latest = runs.firstOrNull() ?: return fallback?.let {
            runCatching { CiStatus.valueOf(it) }.getOrDefault(CiStatus.UNKNOWN)
        } ?: CiStatus.UNKNOWN

        return when {
            latest.status == "in_progress" -> CiStatus.RUNNING
            latest.status == "queued" || latest.status == "waiting" -> CiStatus.QUEUED
            latest.conclusion == "success" -> CiStatus.PASSING
            latest.conclusion == "failure" || latest.conclusion == "timed_out" -> CiStatus.FAILING
            else -> CiStatus.UNKNOWN
        }
    }

    private suspend fun fetchAndSaveNpmPackage(
        pkgName: String,
        existing: WatchedItemEntity?,
        emitAlerts: Boolean
    ): RepoResult<WatchedItemEntity> =
        fetchAndSaveNpmPackageWithAlerts(pkgName, existing, emitAlerts).first

    private suspend fun fetchAndSaveNpmPackageWithAlerts(
        pkgName: String,
        existing: WatchedItemEntity?,
        emitAlerts: Boolean
    ): Triple<RepoResult<WatchedItemEntity>, List<AlertEventEntity>, Boolean> {
        return try {
            val encoded = URLEncoder.encode(pkgName, "UTF-8").replace("+", "%20")
            val pkgResp = apiFactory.npmRegistryApi.getPackage(encoded)
            if (!pkgResp.isSuccessful) {
                val msg = if (pkgResp.code() == 404) {
                    "npm package '$pkgName' was not found."
                } else {
                    "npm registry error (${pkgResp.code()}) for '$pkgName'."
                }
                return Triple(RepoResult.Error(msg), emptyList(), false)
            }
            val dto = pkgResp.body() ?: return Triple(
                RepoResult.Error("Empty response from npm registry."),
                emptyList(),
                false
            )
            val rangeResp = runCatching { apiFactory.npmDownloadsApi.getLastWeekRange(encoded) }.getOrNull()
            val dailyList = if (rangeResp?.isSuccessful == true) {
                rangeResp.body()?.downloads?.map { it.downloads }.orEmpty()
            } else emptyList()
            val weeklyTotal = if (dailyList.isNotEmpty()) {
                dailyList.sum()
            } else {
                val pointResp = runCatching { apiFactory.npmDownloadsApi.getLastWeekDownloads(encoded) }.getOrNull()
                if (pointResp?.isSuccessful == true) pointResp.body()?.downloads ?: 0L else existing?.starsOrDownloads ?: 0L
            }

            val latestVersion = dto.distTags?.latest ?: existing?.latestVersion ?: "0.0.0"
            val scope = if (pkgName.startsWith("@") && pkgName.contains("/")) {
                pkgName.substringBefore("/")
            } else "npm"
            val now = System.currentTimeMillis()
            val entity = WatchedItemEntity(
                id = "npm:${dto.name.ifBlank { pkgName }}",
                sourceType = SourceType.NPM.name,
                fullName = dto.name.ifBlank { pkgName },
                description = dto.description.orEmpty().ifBlank { "No description provided." },
                ownerOrScope = scope,
                languageOrKeywords = dto.keywords?.take(3)?.joinToString(", ").orEmpty().ifBlank { "JavaScript" },
                starsOrDownloads = weeklyTotal,
                weeklyDownloadTrendJson = if (dailyList.isNotEmpty()) TimeFormatting.encodeTrend(dailyList) else existing?.weeklyDownloadTrendJson ?: "[]",
                latestVersion = latestVersion,
                latestReleaseSummary = "Latest dist-tag v$latestVersion · ${TimeFormatting.formatCompactCount(weeklyTotal)} downloads/wk",
                ciStatus = CiStatus.UNKNOWN.name,
                openIssuesCount = 0,
                defaultBranch = "latest",
                isPinned = existing?.isPinned ?: false,
                notificationsEnabled = existing?.notificationsEnabled ?: true,
                lastSyncedAt = now,
                htmlUrl = "https://www.npmjs.com/package/${dto.name.ifBlank { pkgName }}"
            )
            watchedDao.upsert(entity)

            val createdAlerts = mutableListOf<AlertEventEntity>()
            if (emitAlerts && existing != null && existing.notificationsEnabled &&
                existing.latestVersion.isNotBlank() && existing.latestVersion != latestVersion
            ) {
                val alert = AlertEventEntity(
                    watchedItemId = entity.id,
                    itemTitle = entity.fullName,
                    alertType = AlertType.NEW_RELEASE.name,
                    message = "Published npm version v$latestVersion.",
                    createdAt = now
                )
                createdAlerts.add(alert)
                alertDao.insert(alert)
            }
            Triple(RepoResult.Success(entity), createdAlerts, false)
        } catch (e: Exception) {
            Triple(RepoResult.Error("Network error: ${e.localizedMessage ?: "Unable to reach npm"}"), emptyList(), false)
        }
    }

    suspend fun discoverGitHub(
        language: String = "All",
        daysBack: Int = 7,
        minStars: Int = 0,
        tag: String = "All",
        query: String = "",
        sort: String = "stars",
        page: Int = 1,
        append: Boolean = false
    ): RepoResult<PagedDiscoverResult> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().lowercase()
        val cleanTag = tag.trim().lowercase()
        val cleanLang = language.trim().lowercase()
        val cacheKey = "GITHUB:$cleanLang:$daysBack:$minStars:$cleanTag:$cleanQuery:$sort"
        val safePage = page.coerceAtLeast(1)

        if (!networkMonitor.isCurrentlyOnline()) {
            if (append) {
                return@withContext RepoResult.Error("Offline — connect to load more repositories.")
            }
            val exactCached = discoverDao.getByCacheKey(cacheKey)
            if (exactCached.isNotEmpty()) {
                return@withContext RepoResult.Success(PagedDiscoverResult(exactCached, hasMore = false))
            }

            val searched = discoverDao.searchCache(
                sourceType = SourceType.GITHUB.name,
                q = cleanQuery,
                minStars = minStars.toLong(),
                limit = 30
            ).filter { item ->
                val langMatch = language == "All" || item.languageOrKeywords.equals(language, ignoreCase = true)
                val tagMatch = tag == "All" || tag.isBlank() ||
                    item.description.contains(tag, ignoreCase = true) ||
                    item.fullName.contains(tag, ignoreCase = true) ||
                    item.languageOrKeywords.contains(tag, ignoreCase = true)
                langMatch && tagMatch
            }

            val fallback = if (searched.isNotEmpty()) searched else discoverDao.getLatestBySource(SourceType.GITHUB.name, 30)
            return@withContext if (fallback.isNotEmpty()) {
                RepoResult.Success(PagedDiscoverResult(fallback, hasMore = false))
            } else {
                RepoResult.Error("Offline — no matching repositories found in local cache.")
            }
        }

        try {
            val terms = buildList {
                if (query.isNotBlank()) add(query.trim())
                if (language != "All" && language.isNotBlank()) add("language:${language.lowercase()}")
                if (tag != "All" && tag.isNotBlank()) add("topic:${tag.lowercase().trim()}")
                if (minStars > 0) {
                    add("stars:>=$minStars")
                } else if (query.isBlank() && (tag == "All" || tag.isBlank())) {
                    add("stars:>100")
                }
                if (daysBack > 0) {
                    val since = TimeFormatting.formatDateDaysAgo(daysBack)
                    add("pushed:>=$since")
                }
            }

            val finalQuery = if (terms.isEmpty()) "stars:>500" else terms.joinToString(" ")
            val gitHubSort = if (sort == "updated") "updated" else "stars"
            val pageSize = DiscoverPageMerge.GITHUB_SEARCH_PAGE_SIZE
            val resp = apiFactory.gitHubApi.searchRepositories(
                query = finalQuery,
                sort = gitHubSort,
                order = "desc",
                perPage = pageSize,
                page = safePage
            )

            if (!resp.isSuccessful) {
                val code = resp.code()
                val isRate = code == 429 || (code == 403 && resp.headers()["x-ratelimit-remaining"] == "0")
                if (append) {
                    return@withContext RepoResult.Error(
                        if (isRate) "GitHub search rate limit reached. Add a personal token in Settings for 5,000 req/hr."
                        else "GitHub search error ($code).",
                        isRateLimit = isRate
                    )
                }
                val cached = discoverDao.getByCacheKey(cacheKey)
                    .ifEmpty { discoverDao.searchCache(SourceType.GITHUB.name, cleanQuery, minStars.toLong()) }
                    .ifEmpty { discoverDao.getLatestBySource(SourceType.GITHUB.name, 20) }

                return@withContext if (cached.isNotEmpty() && !isRate) {
                    RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
                } else {
                    RepoResult.Error(
                        if (isRate) "GitHub search rate limit reached. Add a personal token in Settings for 5,000 req/hr."
                        else "GitHub search error ($code).",
                        isRateLimit = isRate
                    )
                }
            }

            val now = System.currentTimeMillis()
            val body = resp.body()
            val rawItems = body?.items.orEmpty()
            val entities = rawItems.map { dto ->
                DiscoverCacheEntity(
                    id = "gh:${dto.fullName}",
                    sourceType = SourceType.GITHUB.name,
                    fullName = dto.fullName,
                    description = dto.description.orEmpty().ifBlank { "No description." },
                    ownerOrScope = dto.owner.login,
                    languageOrKeywords = dto.language.orEmpty().ifBlank { "Code" },
                    starsOrDownloads = dto.stargazersCount,
                    latestVersion = dto.defaultBranch,
                    htmlUrl = dto.htmlUrl.ifBlank { "https://github.com/${dto.fullName}" },
                    cacheKey = cacheKey,
                    cachedAt = now
                )
            }

            persistDiscoverPage(cacheKey, entities, append)
            val hasMore = DiscoverPageMerge.hasMoreOffsetPage(
                page = safePage,
                pageSize = pageSize,
                returnedCount = rawItems.size,
                totalCount = body?.totalCount,
                maxAccessible = DiscoverPageMerge.GITHUB_SEARCH_MAX_RESULTS
            )
            RepoResult.Success(
                PagedDiscoverResult(
                    items = entities,
                    hasMore = hasMore,
                    page = safePage
                )
            )
        } catch (e: Exception) {
            if (append) {
                return@withContext RepoResult.Error("Unable to load more repositories: ${e.localizedMessage ?: "Network error"}")
            }
            val cached = discoverDao.getByCacheKey(cacheKey)
                .ifEmpty { discoverDao.searchCache(SourceType.GITHUB.name, cleanQuery, minStars.toLong()) }
                .ifEmpty { discoverDao.getLatestBySource(SourceType.GITHUB.name, 20) }
            if (cached.isNotEmpty()) RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
            else RepoResult.Error("Unable to load repositories: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun refreshTrendingNpmCache(): RepoResult<List<DiscoverCacheEntity>> {
        return when (
            val result = discoverNpmInternal(
                searchText = "typescript vite react zod",
                cacheKey = DAILY_TRENDING_NPM_KEY,
                size = 12,
                minDownloads = 0L
            )
        ) {
            is RepoResult.Success -> RepoResult.Success(result.data.items)
            is RepoResult.QueuedOffline -> result
            is RepoResult.Error -> result
        }
    }

    suspend fun discoverNpm(
        query: String = "",
        minDownloads: Long = 0L,
        tag: String = "All",
        sort: String = "downloads",
        page: Int = 1,
        append: Boolean = false
    ): RepoResult<PagedDiscoverResult> {
        val cleanQuery = query.trim()
        val cleanTag = if (tag != "All" && tag.isNotBlank()) tag.trim().lowercase() else ""
        val searchTokens = buildList {
            if (cleanQuery.isNotBlank()) add(cleanQuery)
            if (cleanTag.isNotBlank()) add("keywords:$cleanTag")
        }.joinToString(" ").ifBlank {
            if (cleanTag.isNotBlank()) cleanTag else "typescript"
        }

        val cacheKey = "NPM:$minDownloads:$cleanTag:${cleanQuery.lowercase()}:$sort"
        val size = DiscoverPageMerge.NPM_SEARCH_PAGE_SIZE
        val safePage = page.coerceAtLeast(1)
        return discoverNpmInternal(
            searchText = searchTokens,
            cacheKey = cacheKey,
            size = size,
            minDownloads = minDownloads,
            from = (safePage - 1) * size,
            page = safePage,
            append = append
        )
    }

    private suspend fun discoverNpmInternal(
        searchText: String,
        cacheKey: String,
        size: Int,
        minDownloads: Long = 0L,
        from: Int = 0,
        page: Int = 1,
        append: Boolean = false
    ): RepoResult<PagedDiscoverResult> = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyOnline()) {
            if (append) {
                return@withContext RepoResult.Error("Offline — connect to load more packages.")
            }
            val exactCached = discoverDao.getByCacheKey(cacheKey)
            if (exactCached.isNotEmpty()) {
                return@withContext RepoResult.Success(PagedDiscoverResult(exactCached, hasMore = false))
            }

            val searched = discoverDao.searchCache(
                sourceType = SourceType.NPM.name,
                q = searchText.removePrefix("keywords:").trim(),
                minStars = minDownloads,
                limit = 30
            )
            val fallback = if (searched.isNotEmpty()) searched else discoverDao.getLatestBySource(SourceType.NPM.name, size)
            return@withContext if (fallback.isNotEmpty()) {
                RepoResult.Success(PagedDiscoverResult(fallback, hasMore = false))
            } else {
                RepoResult.Error("Offline — no matching npm packages in local cache.")
            }
        }

        try {
            val resp = apiFactory.npmRegistryApi.searchPackages(text = searchText, size = size, from = from)
            if (!resp.isSuccessful) {
                if (append) {
                    return@withContext RepoResult.Error("npm search error (${resp.code()}).")
                }
                val cached = discoverDao.getByCacheKey(cacheKey)
                    .ifEmpty { discoverDao.getLatestBySource(SourceType.NPM.name, size) }
                return@withContext if (cached.isNotEmpty()) {
                    RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
                } else {
                    RepoResult.Error("npm search error (${resp.code()}).")
                }
            }

            val now = System.currentTimeMillis()
            val rawObjects = resp.body()?.objects.orEmpty()
            val pkgs = rawObjects.map { it.pkg }.filter { it.name.isNotBlank() }
            val entities = coroutineScope {
                pkgs.map { pkg ->
                    async {
                        val enc = URLEncoder.encode(pkg.name, "UTF-8").replace("+", "%20")
                        val dl = runCatching {
                            val r = apiFactory.npmDownloadsApi.getLastWeekDownloads(enc)
                            if (r.isSuccessful) r.body()?.downloads ?: 0L else 0L
                        }.getOrDefault(0L)

                        val keywordsText = pkg.keywords?.take(4)?.joinToString(", ").orEmpty().ifBlank { "JavaScript" }
                        DiscoverCacheEntity(
                            id = "npm:${pkg.name}",
                            sourceType = SourceType.NPM.name,
                            fullName = pkg.name,
                            description = pkg.description.orEmpty().ifBlank { "No description provided." },
                            ownerOrScope = pkg.scope ?: (if (pkg.name.startsWith("@")) pkg.name.substringBefore("/") else "npm"),
                            languageOrKeywords = keywordsText,
                            starsOrDownloads = dl,
                            latestVersion = pkg.version.ifBlank { "latest" },
                            htmlUrl = pkg.links?.npm ?: "https://www.npmjs.com/package/${pkg.name}",
                            cacheKey = cacheKey,
                            cachedAt = now
                        )
                    }
                }.awaitAll()
            }.filter { it.starsOrDownloads >= minDownloads }
                .sortedByDescending { it.starsOrDownloads }

            persistDiscoverPage(cacheKey, entities, append)
            RepoResult.Success(
                PagedDiscoverResult(
                    items = entities,
                    hasMore = DiscoverPageMerge.hasMoreOffsetPage(
                        page = page,
                        pageSize = size,
                        returnedCount = rawObjects.size
                    ),
                    page = page
                )
            )
        } catch (e: Exception) {
            if (append) {
                return@withContext RepoResult.Error("Unable to load more packages: ${e.localizedMessage ?: "Network error"}")
            }
            val cached = discoverDao.getByCacheKey(cacheKey)
                .ifEmpty { discoverDao.getLatestBySource(SourceType.NPM.name, size) }
            if (cached.isNotEmpty()) RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
            else RepoResult.Error("Unable to search npm: ${e.localizedMessage ?: "Network error"}")
        }
    }

    private suspend fun persistDiscoverPage(
        cacheKey: String,
        entities: List<DiscoverCacheEntity>,
        append: Boolean
    ) {
        if (!append) {
            discoverDao.deleteByCacheKey(cacheKey)
        }
        if (entities.isNotEmpty()) {
            discoverDao.upsertAll(entities)
        }
    }

    suspend fun getWorkflowRunJobs(repoFullName: String, runId: Long): RepoResult<WorkflowJobsSummary> =
        withContext(Dispatchers.IO) {
            if (!networkMonitor.isCurrentlyOnline()) {
                return@withContext RepoResult.Error("You are offline.")
            }
            val parts = repoFullName.split("/")
            if (parts.size != 2) return@withContext RepoResult.Error("Invalid repository slug.")
            try {
                val resp = apiFactory.gitHubApi.getWorkflowRunJobs(parts[0], parts[1], runId)
                if (!resp.isSuccessful) {
                    val code = resp.code()
                    val isRate = code == 429 || (code == 403 && resp.headers()["x-ratelimit-remaining"] == "0")
                    return@withContext RepoResult.Error(
                        when {
                            isRate -> "GitHub rate limit reached. Add a personal token in Settings for 5,000 req/hr."
                            code == 404 -> "Workflow jobs are unavailable for this run."
                            else -> "Unable to load workflow jobs ($code)."
                        },
                        isRateLimit = isRate
                    )
                }
                RepoResult.Success(WorkflowJobsMapper.fromResponse(resp.body()))
            } catch (e: Exception) {
                RepoResult.Error("Unable to load workflow jobs: ${e.localizedMessage ?: "Network error"}")
            }
        }

    suspend fun rerunWorkflow(repoFullName: String, runId: Long): RepoResult<Unit> = withContext(Dispatchers.IO) {
        val token = cachedTokenRef.get() ?: preferencesManager.getDecryptedToken()
        if (token.isNullOrBlank()) {
            return@withContext RepoResult.Error(
                "Add a GitHub Personal Access Token with Actions write access in Settings to re-run workflows.",
                needsToken = true
            )
        }
        cachedTokenRef.set(token)
        if (!networkMonitor.isCurrentlyOnline()) {
            return@withContext RepoResult.Error("You are offline.")
        }
        val parts = repoFullName.split("/")
        if (parts.size != 2) return@withContext RepoResult.Error("Invalid repository slug.")
        try {
            val resp = apiFactory.gitHubApi.rerunWorkflow(parts[0], parts[1], runId)
            when {
                resp.isSuccessful -> {
                    watchedDao.updateCiStatus("gh:$repoFullName", CiStatus.QUEUED.name)
                    RepoResult.Success(Unit)
                }
                resp.code() == 401 -> RepoResult.Error("GitHub token is invalid or expired.", needsToken = true)
                resp.code() == 403 -> RepoResult.Error("Token lacks 'Actions: write' permission for $repoFullName.", needsToken = true)
                else -> RepoResult.Error("Failed to re-run workflow (${resp.code()}).")
            }
        } catch (e: Exception) {
            RepoResult.Error("Network error: ${e.localizedMessage ?: "Request failed"}")
        }
    }

    suspend fun verifyAndSaveToken(rawToken: String): RepoResult<String> = withContext(Dispatchers.IO) {
        val trimmed = rawToken.trim()
        if (trimmed.isBlank()) return@withContext RepoResult.Error("Paste a GitHub Personal Access Token first.")
        if (!networkMonitor.isCurrentlyOnline()) return@withContext RepoResult.Error("Connect to the internet to verify token.")
        try {
            val resp = apiFactory.gitHubApi.getCurrentUser(authOverride = "Bearer $trimmed")
            if (!resp.isSuccessful) {
                return@withContext RepoResult.Error("Token verification failed (${resp.code()}). Check scopes and expiry.")
            }
            val username = resp.body()?.login?.takeIf { it.isNotBlank() } ?: "authenticated"
            preferencesManager.saveToken(trimmed, username)
            cachedTokenRef.set(trimmed)
            val rem = resp.headers()["x-ratelimit-remaining"]?.toIntOrNull() ?: 5000
            val lim = resp.headers()["x-ratelimit-limit"]?.toIntOrNull() ?: 5000
            val rst = resp.headers()["x-ratelimit-reset"]?.toLongOrNull() ?: 0L
            preferencesManager.updateRateLimit(rem, lim, rst)
            RepoResult.Success(username)
        } catch (e: Exception) {
            RepoResult.Error("Unable to verify token: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun clearToken() = withContext(Dispatchers.IO) {
        preferencesManager.clearToken()
        cachedTokenRef.set(null)
    }

    suspend fun setPollInterval(minutes: Int) = preferencesManager.setPollIntervalMinutes(minutes)
    suspend fun setNotifyCiFailures(enabled: Boolean) = preferencesManager.setNotifyCiFailures(enabled)
    suspend fun setNotifyCiRecoveries(enabled: Boolean) = preferencesManager.setNotifyCiRecoveries(enabled)
    suspend fun setNotifyNewReleases(enabled: Boolean) = preferencesManager.setNotifyNewReleases(enabled)
    suspend fun setThemeMode(mode: ThemeMode) = preferencesManager.setThemeMode(mode)
    suspend fun setShowCiTab(enabled: Boolean) = preferencesManager.setShowCiTab(enabled)
    suspend fun setGithubUsername(username: String) = preferencesManager.setGithubUsername(username)
    suspend fun setStarsViewMode(mode: String) = preferencesManager.setStarsViewMode(mode)
    suspend fun setSelectedStarListId(listId: String) = preferencesManager.setSelectedStarListId(listId)

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        discoverDao.clearAll()
        runDao.clearAll()
        releaseNoteDao.clearAll()
    }

    suspend fun getCacheSizeLabel(): String = withContext(Dispatchers.IO) {
        val dbFile: File = context.getDatabasePath("repopulse.db")
        val bytes = if (dbFile.exists()) dbFile.length() else 0L
        when {
            bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
            bytes >= 1024L -> "${bytes / 1024L} KB"
            else -> "$bytes B"
        }
    }

    suspend fun exportWatchlistJson(): String = withContext(Dispatchers.IO) {
        WatchlistBackup.encode(
            items = watchedDao.getAll(),
            savedFilters = filterDao.getAll(),
            preferences = preferencesManager.preferences.first(),
            exportedAtEpochMs = System.currentTimeMillis()
        )
    }

    suspend fun importWatchlistJson(json: String): RepoResult<Int> = withContext(Dispatchers.IO) {
        val parsed = try {
            WatchlistBackup.parse(json)
        } catch (e: UnsupportedBackupVersionException) {
            return@withContext RepoResult.Error(e.message ?: "Unsupported backup version.")
        } catch (_: Exception) {
            return@withContext RepoResult.Error("Invalid watchlist JSON format.")
        }
        var added = 0
        parsed.items.forEach { item ->
            if (item.fullName.isBlank()) return@forEach
            val res = when (WatchlistImportRouter.sourceOf(item.sourceType)) {
                SourceType.NPM -> addNpmPackage(item.fullName)
                SourceType.TOPIC -> addGitHubTopic(item.fullName)
                SourceType.GITHUB -> addGitHubRepo(item.fullName)
            }
            if (res is RepoResult.Success) {
                watchedDao.setPinned(res.data.id, item.isPinned)
                watchedDao.setNotificationsEnabled(res.data.id, item.notificationsEnabled)
                added++
            }
        }
        if (parsed.version >= WatchlistBackup.CURRENT_VERSION) {
            restoreSavedFilters(parsed.savedFilters)
            parsed.preferences?.let { restorePreferences(it) }
        }
        RepoResult.Success(added)
    }

    private suspend fun restoreSavedFilters(filters: List<BackupSavedFilter>) {
        if (filters.isEmpty()) return
        val existing = filterDao.getAll().toMutableList()
        filters.forEach { filter ->
            if (existing.none { filter.matches(it) }) {
                val entity = SavedFilterEntity(
                    label = filter.label,
                    sourceFilter = filter.sourceFilter,
                    ciFilter = filter.ciFilter,
                    sortOrder = filter.sortOrder,
                    query = filter.query
                )
                filterDao.insert(entity)
                existing.add(entity)
            }
        }
    }

    private suspend fun restorePreferences(prefs: BackupPreferences) {
        prefs.pollIntervalMinutes?.let { preferencesManager.setPollIntervalMinutes(it) }
        prefs.notifyCiFailures?.let { preferencesManager.setNotifyCiFailures(it) }
        prefs.notifyCiRecoveries?.let { preferencesManager.setNotifyCiRecoveries(it) }
        prefs.notifyNewReleases?.let { preferencesManager.setNotifyNewReleases(it) }
        prefs.themeMode?.let { preferencesManager.setThemeMode(it) }
        prefs.showCiTab?.let { preferencesManager.setShowCiTab(it) }
        prefs.githubUsername?.let { preferencesManager.setGithubUsername(it) }
        prefs.starsViewMode?.takeIf { it.isNotBlank() }?.let { preferencesManager.setStarsViewMode(it) }
        prefs.selectedStarListId?.let { preferencesManager.setSelectedStarListId(it) }
    }

    suspend fun seedDiscoverItem(item: DiscoverCacheEntity) = withContext(Dispatchers.IO) {
        val repoId = githubRepoId(item.fullName)
        discoverDao.upsertAll(
            listOf(
                item.copy(
                    id = repoId,
                    sourceType = SourceType.GITHUB.name,
                    cacheKey = item.cacheKey.ifBlank { "SEED:${item.fullName}" }
                )
            )
        )
    }

    suspend fun refreshStarredNews(
        after: String? = null,
        restPage: Int = 1,
        append: Boolean = false,
        useGraphQl: Boolean = true
    ): RepoResult<PagedDiscoverResult> = withContext(Dispatchers.IO) {
        val prefs = preferencesManager.preferences.first()
        val hasToken = !cachedTokenRef.get().isNullOrBlank() || prefs.hasToken
        val login = prefs.githubUsername.ifBlank { prefs.tokenUsername }
        if (!hasToken && login.isBlank()) {
            return@withContext RepoResult.Error(
                "Add a GitHub username or token in Settings to load starred repositories.",
                needsToken = true
            )
        }
        val cacheLogin = login.ifBlank { "me" }
        if (!append) {
            starsCacheLoginRef.set(cacheLogin)
        }
        val cacheKey = starsCacheKey(if (append) starsCacheLoginRef.get().ifBlank { cacheLogin } else cacheLogin)

        if (!networkMonitor.isCurrentlyOnline()) {
            if (append) {
                return@withContext RepoResult.Error("Offline — connect to load more starred repositories.")
            }
            val cached = discoverDao.getByCacheKeyRecent(cacheKey)
            return@withContext if (cached.isNotEmpty()) {
                RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
            } else {
                RepoResult.Error("Offline — no starred repositories in local cache.")
            }
        }

        if (append && useGraphQl) {
            val starredPage = runCatching {
                if (hasToken) apiFactory.gitHubGraphQl.fetchViewerStarred(after)
                else apiFactory.gitHubGraphQl.fetchUserStarred(login, after)
            }.getOrNull()
            if (starredPage != null) {
                val entities = persistStarredNews(cacheKey, starredPage.starred, replace = false)
                return@withContext RepoResult.Success(
                    PagedDiscoverResult(
                        items = entities,
                        hasMore = starredPage.page.hasNextPage,
                        endCursor = starredPage.page.endCursor,
                        restPage = restPage,
                        usedGraphQl = true
                    )
                )
            }
            return@withContext RepoResult.Error("Unable to load more starred repositories.")
        }

        if (!append) {
            val graphQlPayload = runCatching {
                if (hasToken) apiFactory.gitHubGraphQl.fetchViewerStarsAndLists()
                else apiFactory.gitHubGraphQl.fetchUserStarsAndLists(login)
            }.getOrNull()

            if (graphQlPayload != null) {
                val resolvedLogin = graphQlPayload.login.ifBlank { cacheLogin }
                starsCacheLoginRef.set(resolvedLogin)
                val lists = collectStarLists(hasToken, login, graphQlPayload.lists, graphQlPayload.listsPage.hasNextPage, graphQlPayload.listsPage.endCursor)
                persistStarLists(resolvedLogin, lists)
                if (graphQlPayload.starred.isNotEmpty() || lists.isNotEmpty()) {
                    val entities = persistStarredNews(starsCacheKey(resolvedLogin), graphQlPayload.starred, replace = true)
                    return@withContext RepoResult.Success(
                        PagedDiscoverResult(
                            items = entities,
                            hasMore = graphQlPayload.starredPage.hasNextPage,
                            endCursor = graphQlPayload.starredPage.endCursor,
                            restPage = 1,
                            usedGraphQl = true
                        )
                    )
                }
            }
        }

        try {
            val page = restPage.coerceAtLeast(1)
            val resp = if (hasToken) {
                apiFactory.gitHubApi.getStarredRepositories(page = page)
            } else {
                apiFactory.gitHubApi.getUserStarredRepositories(login, page = page)
            }
            if (!resp.isSuccessful) {
                if (append) {
                    val code = resp.code()
                    val isRate = code == 429 || (code == 403 && resp.headers()["x-ratelimit-remaining"] == "0")
                    return@withContext RepoResult.Error(
                        if (isRate) "GitHub rate limit reached. Add a token in Settings for 5,000 req/hr."
                        else "Unable to load more starred repositories ($code).",
                        isRateLimit = isRate,
                        needsToken = code == 401
                    )
                }
                val cached = discoverDao.getByCacheKeyRecent(cacheKey)
                val code = resp.code()
                val isRate = code == 429 || (code == 403 && resp.headers()["x-ratelimit-remaining"] == "0")
                return@withContext if (cached.isNotEmpty() && !isRate) {
                    RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
                } else {
                    RepoResult.Error(
                        if (isRate) "GitHub rate limit reached. Add a token in Settings for 5,000 req/hr."
                        else "Unable to load starred repositories ($code).",
                        isRateLimit = isRate,
                        needsToken = code == 401
                    )
                }
            }
            val body = resp.body().orEmpty()
            val news = body.map { it.toStarredNews() }
            val entities = persistStarredNews(cacheKey, news, replace = !append)
            RepoResult.Success(
                PagedDiscoverResult(
                    items = entities,
                    hasMore = body.size >= DiscoverPageMerge.STARS_REST_PAGE_SIZE,
                    restPage = page,
                    usedGraphQl = false
                )
            )
        } catch (e: Exception) {
            if (append) {
                return@withContext RepoResult.Error("Unable to load more starred repositories: ${e.localizedMessage ?: "Network error"}")
            }
            val cached = discoverDao.getByCacheKeyRecent(cacheKey)
            if (cached.isNotEmpty()) RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
            else RepoResult.Error("Unable to load starred repositories: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun loadStarLists(): List<StarListSummary> = withContext(Dispatchers.IO) {
        val prefs = preferencesManager.preferences.first()
        val login = prefs.githubUsername.ifBlank { prefs.tokenUsername }.ifBlank { starsCacheLoginRef.get() }.ifBlank { "me" }
        discoverDao.getByCacheKey(starsListsMetaKey(login)).map { row ->
            StarListSummary(
                id = row.fullName,
                name = row.description,
                slug = row.languageOrKeywords,
                itemCount = row.starsOrDownloads.toInt()
            )
        }
    }

    suspend fun refreshStarListItems(
        listId: String,
        after: String? = null,
        append: Boolean = false
    ): RepoResult<PagedDiscoverResult> = withContext(Dispatchers.IO) {
        if (listId.isBlank()) return@withContext RepoResult.Error("Select a star list first.")
        val cacheKey = starListCacheKey(listId)
        if (!networkMonitor.isCurrentlyOnline()) {
            if (append) {
                return@withContext RepoResult.Error("Offline — connect to load more repositories from this list.")
            }
            val cached = discoverDao.getByCacheKeyRecent(cacheKey)
            return@withContext if (cached.isNotEmpty()) {
                RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
            } else {
                RepoResult.Error("Offline — no cached repositories for this list.")
            }
        }
        val payload = runCatching { apiFactory.gitHubGraphQl.fetchListItems(listId, after) }.getOrNull()
        if (payload == null) {
            if (append) {
                return@withContext RepoResult.Error("Unable to load more repositories from this list.")
            }
            val cached = discoverDao.getByCacheKeyRecent(cacheKey)
            return@withContext if (cached.isNotEmpty()) {
                RepoResult.Success(PagedDiscoverResult(cached, hasMore = false))
            } else {
                RepoResult.Error("Unable to load this star list. GraphQL access may require a token.")
            }
        }
        val sorted = payload.items.sortedByDescending { TimeFormatting.parseIsoToEpochMs(it.pushedAt) }
        val entities = persistStarredNews(cacheKey, sorted, replace = !append)
        RepoResult.Success(
            PagedDiscoverResult(
                items = entities,
                hasMore = payload.page.hasNextPage,
                endCursor = payload.page.endCursor,
                usedGraphQl = true
            )
        )
    }

    private fun collectStarLists(
        hasToken: Boolean,
        login: String,
        firstPage: List<StarListSummary>,
        hasNextPage: Boolean,
        endCursor: String?
    ): List<StarListSummary> {
        val lists = firstPage.toMutableList()
        var cursor = endCursor
        var more = hasNextPage
        var pages = 1
        while (more && !cursor.isNullOrBlank() && pages < 10) {
            val next: StarListsPagePayload = runCatching {
                if (hasToken) apiFactory.gitHubGraphQl.fetchViewerLists(cursor)
                else apiFactory.gitHubGraphQl.fetchUserLists(login, cursor)
            }.getOrNull() ?: break
            lists += next.lists
            more = next.page.hasNextPage
            cursor = next.page.endCursor
            pages++
        }
        return lists.distinctBy { it.id }
    }

    private suspend fun fetchAndSaveGitHubTopic(
        slug: String,
        existing: WatchedItemEntity?,
        emitAlerts: Boolean
    ): RepoResult<WatchedItemEntity> =
        fetchAndSaveGitHubTopicWithAlerts(slug, existing, emitAlerts).first

    private suspend fun fetchAndSaveGitHubTopicWithAlerts(
        slug: String,
        existing: WatchedItemEntity?,
        emitAlerts: Boolean
    ): Triple<RepoResult<WatchedItemEntity>, List<AlertEventEntity>, Boolean> {
        return try {
            val cacheKey = TopicSlugParser.cacheKey(slug)
            val previousIds = discoverDao.getByCacheKeyRecent(cacheKey).map { githubRepoId(it.fullName) }.toSet()
            val resp = apiFactory.gitHubApi.searchRepositories(
                query = "topic:$slug",
                sort = "updated",
                order = "desc",
                perPage = 30
            )
            if (!resp.isSuccessful) {
                val code = resp.code()
                val isRate = code == 429 || (code == 403 && resp.headers()["x-ratelimit-remaining"] == "0")
                val msg = when {
                    isRate -> "GitHub search rate limit reached. Add a personal token in Settings for 5,000 req/hr."
                    else -> "GitHub topic search error ($code) for #$slug."
                }
                return Triple(RepoResult.Error(msg, isRateLimit = isRate), emptyList(), isRate)
            }
            val body = resp.body()
            val now = System.currentTimeMillis()
            val feed = body?.items.orEmpty().map { dto ->
                val pushedMs = TimeFormatting.parseIsoToEpochMs(dto.pushedAt ?: dto.updatedAt)
                DiscoverCacheEntity(
                    id = "topic:$slug:gh:${dto.fullName}",
                    sourceType = SourceType.GITHUB.name,
                    fullName = dto.fullName,
                    description = dto.description.orEmpty().ifBlank { "No description." },
                    ownerOrScope = dto.owner.login,
                    languageOrKeywords = dto.language.orEmpty().ifBlank { "Code" },
                    starsOrDownloads = dto.stargazersCount,
                    latestVersion = dto.defaultBranch,
                    htmlUrl = dto.htmlUrl.ifBlank { "https://github.com/${dto.fullName}" },
                    cacheKey = cacheKey,
                    cachedAt = if (pushedMs > 0L) pushedMs else now,
                    pushedAt = dto.pushedAt ?: dto.updatedAt.orEmpty()
                )
            }
            discoverDao.deleteByCacheKey(cacheKey)
            discoverDao.upsertAll(feed)

            val newest = feed.firstOrNull()
            val entity = WatchedItemEntity(
                id = TopicSlugParser.watchId(slug),
                sourceType = SourceType.TOPIC.name,
                fullName = slug,
                description = "GitHub topic #$slug · ${body?.totalCount ?: feed.size} repositories",
                ownerOrScope = "topic",
                languageOrKeywords = slug,
                starsOrDownloads = (body?.totalCount ?: feed.size).toLong(),
                weeklyDownloadTrendJson = existing?.weeklyDownloadTrendJson ?: "[]",
                latestVersion = newest?.fullName ?: existing?.latestVersion.orEmpty().ifBlank { slug },
                latestReleaseSummary = newest?.let { "Recently updated: ${it.fullName}" }
                    ?: existing?.latestReleaseSummary.orEmpty(),
                ciStatus = CiStatus.UNKNOWN.name,
                openIssuesCount = 0,
                defaultBranch = "topic",
                isPinned = existing?.isPinned ?: false,
                notificationsEnabled = existing?.notificationsEnabled ?: true,
                lastSyncedAt = now,
                htmlUrl = TopicSlugParser.htmlUrl(slug)
            )
            watchedDao.upsert(entity)

            val createdAlerts = mutableListOf<AlertEventEntity>()
            if (emitAlerts && existing != null && existing.notificationsEnabled && previousIds.isNotEmpty()) {
                val newcomers = feed.filter { githubRepoId(it.fullName) !in previousIds }.take(5)
                newcomers.forEach { repo ->
                    createdAlerts.add(
                        AlertEventEntity(
                            watchedItemId = entity.id,
                            itemTitle = "#$slug",
                            alertType = AlertType.TOPIC_UPDATE.name,
                            message = "${repo.fullName} is newly active in #$slug.",
                            createdAt = now
                        )
                    )
                }
                if (createdAlerts.isNotEmpty()) {
                    alertDao.insertAll(createdAlerts)
                }
            }
            Triple(RepoResult.Success(entity), createdAlerts, false)
        } catch (e: Exception) {
            Triple(RepoResult.Error("Network error: ${e.localizedMessage ?: "Unable to reach GitHub"}"), emptyList(), false)
        }
    }

    private suspend fun persistStarLists(login: String, lists: List<StarListSummary>) {
        val cacheKey = starsListsMetaKey(login)
        val now = System.currentTimeMillis()
        val rows = lists.map { list ->
            DiscoverCacheEntity(
                id = "starlist:${list.id}",
                sourceType = SourceType.GITHUB.name,
                fullName = list.id,
                description = list.name,
                ownerOrScope = login,
                languageOrKeywords = list.slug,
                starsOrDownloads = list.itemCount.toLong(),
                latestVersion = list.slug,
                htmlUrl = "https://github.com/stars/$login/lists/${list.slug.ifBlank { list.id }}",
                cacheKey = cacheKey,
                cachedAt = now
            )
        }
        discoverDao.deleteByCacheKey(cacheKey)
        if (rows.isNotEmpty()) discoverDao.upsertAll(rows)
    }

    private suspend fun persistStarredNews(
        cacheKey: String,
        news: List<StarredRepoNews>,
        replace: Boolean = true
    ): List<DiscoverCacheEntity> {
        val entities = news.map { item ->
            val pushedMs = TimeFormatting.parseIsoToEpochMs(item.pushedAt)
            DiscoverCacheEntity(
                id = "$cacheKey:gh:${item.fullName}",
                sourceType = SourceType.GITHUB.name,
                fullName = item.fullName,
                description = item.description,
                ownerOrScope = item.owner,
                languageOrKeywords = item.language,
                starsOrDownloads = item.stars,
                latestVersion = item.latestReleaseTag.ifBlank { "—" },
                htmlUrl = item.htmlUrl,
                cacheKey = cacheKey,
                cachedAt = if (pushedMs > 0L) pushedMs else System.currentTimeMillis(),
                pushedAt = item.pushedAt,
                latestReleaseTag = item.latestReleaseTag,
                latestReleasePublishedAt = item.latestReleasePublishedAt
            )
        }
        if (replace) {
            discoverDao.deleteByCacheKey(cacheKey)
        }
        if (entities.isNotEmpty()) discoverDao.upsertAll(entities)
        return entities
    }

    private fun GitHubRepoDto.toStarredNews(): StarredRepoNews = StarredRepoNews(
        fullName = fullName,
        description = description.orEmpty().ifBlank { "No description." },
        owner = owner.login,
        language = language.orEmpty().ifBlank { "Code" },
        stars = stargazersCount,
        htmlUrl = htmlUrl.ifBlank { "https://github.com/$fullName" },
        pushedAt = pushedAt ?: updatedAt.orEmpty(),
        latestReleaseTag = "",
        latestReleasePublishedAt = ""
    )

    private fun githubRepoId(fullName: String): String = "gh:$fullName"

    private fun sourceTypeOf(raw: String): SourceType =
        runCatching { SourceType.valueOf(raw) }.getOrDefault(SourceType.GITHUB)
}
