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
import dev.involvex.data.remote.GitHubWorkflowRunDto
import dev.involvex.data.remote.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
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
    }

    private val watchedDao = database.watchedItemDao()
    private val runDao = database.workflowRunDao()
    private val alertDao = database.alertEventDao()
    private val filterDao = database.savedFilterDao()
    private val discoverDao = database.discoverCacheDao()
    private val pendingDao = database.pendingWatchDao()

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

    fun observeDiscoverCache(cacheKey: String): Flow<List<DiscoverCacheEntity>> =
        discoverDao.observeByCacheKey(cacheKey)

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
        val cleaned = rawInput.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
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
        val pkgName = rawInput.trim()
            .removePrefix("https://www.npmjs.com/package/")
            .removePrefix("https://npmjs.com/package/")
            .trim('/')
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

    suspend fun removePendingWatch(id: String) = withContext(Dispatchers.IO) {
        pendingDao.deleteById(id)
    }

    suspend fun syncPendingQueue(): Int = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyOnline()) return@withContext 0
        val pending = pendingDao.getAll()
        if (pending.isEmpty()) return@withContext 0
        var resolved = 0
        pending.forEach { entry ->
            val res = if (entry.sourceType == SourceType.NPM.name) {
                addNpmPackage(entry.rawInput)
            } else {
                addGitHubRepo(entry.rawInput)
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
            if (existing.sourceType == SourceType.GITHUB.name) {
                val parts = existing.fullName.split("/")
                if (parts.size != 2) return@withContext RepoResult.Error("Invalid repository slug.")
                fetchAndSaveGitHubRepo(parts[0], parts[1], existing = existing, emitAlerts = emitAlerts)
            } else {
                fetchAndSaveNpmPackage(existing.fullName, existing = existing, emitAlerts = emitAlerts)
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
                    if (item.sourceType == SourceType.GITHUB.name) {
                        val parts = item.fullName.split("/")
                        if (parts.size == 2) {
                            fetchAndSaveGitHubRepoWithAlerts(parts[0], parts[1], item, emitAlerts)
                        } else {
                            Triple(RepoResult.Error("Invalid repo name"), emptyList<AlertEventEntity>(), false)
                        }
                    } else {
                        fetchAndSaveNpmPackageWithAlerts(item.fullName, item, emitAlerts)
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
            val releaseResp = runCatching { apiFactory.gitHubApi.getLatestRelease(owner, repo) }.getOrNull()
            val releaseDto = if (releaseResp?.isSuccessful == true) releaseResp.body() else null
            val latestVersion = releaseDto?.tagName?.takeIf { it.isNotBlank() }
                ?: existing?.latestVersion.orEmpty().ifBlank { dto.defaultBranch }
            val releaseSummary = releaseDto?.body?.lineSequence()
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.take(4)
                ?.joinToString("\n")
                ?.take(360)
                ?: releaseDto?.name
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
                if (releaseDto != null && existing.latestVersion.isNotBlank() &&
                    existing.latestVersion != latestVersion && latestVersion != dto.defaultBranch
                ) {
                    val releaseTitle = releaseDto.name?.trim()?.takeIf { it.isNotBlank() && it != latestVersion }
                    val firstNoteLine = releaseDto.body?.lineSequence()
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
        sort: String = "stars"
    ): RepoResult<List<DiscoverCacheEntity>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().lowercase()
        val cleanTag = tag.trim().lowercase()
        val cleanLang = language.trim().lowercase()
        val cacheKey = "GITHUB:$cleanLang:$daysBack:$minStars:$cleanTag:$cleanQuery:$sort"

        if (!networkMonitor.isCurrentlyOnline()) {
            val exactCached = discoverDao.getByCacheKey(cacheKey)
            if (exactCached.isNotEmpty()) return@withContext RepoResult.Success(exactCached)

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
            return@withContext if (fallback.isNotEmpty()) RepoResult.Success(fallback)
            else RepoResult.Error("Offline — no matching repositories found in local cache.")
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
            val resp = apiFactory.gitHubApi.searchRepositories(
                query = finalQuery,
                sort = gitHubSort,
                order = "desc",
                perPage = 30
            )

            if (!resp.isSuccessful) {
                val code = resp.code()
                val isRate = code == 429 || (code == 403 && resp.headers()["x-ratelimit-remaining"] == "0")
                val cached = discoverDao.getByCacheKey(cacheKey)
                    .ifEmpty { discoverDao.searchCache(SourceType.GITHUB.name, cleanQuery, minStars.toLong()) }
                    .ifEmpty { discoverDao.getLatestBySource(SourceType.GITHUB.name, 20) }

                return@withContext if (cached.isNotEmpty() && !isRate) {
                    RepoResult.Success(cached)
                } else {
                    RepoResult.Error(
                        if (isRate) "GitHub search rate limit reached. Add a personal token in Settings for 5,000 req/hr."
                        else "GitHub search error ($code).",
                        isRateLimit = isRate
                    )
                }
            }

            val now = System.currentTimeMillis()
            val entities = resp.body()?.items.orEmpty().map { dto ->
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

            discoverDao.deleteByCacheKey(cacheKey)
            discoverDao.upsertAll(entities)
            RepoResult.Success(entities)
        } catch (e: Exception) {
            val cached = discoverDao.getByCacheKey(cacheKey)
                .ifEmpty { discoverDao.searchCache(SourceType.GITHUB.name, cleanQuery, minStars.toLong()) }
                .ifEmpty { discoverDao.getLatestBySource(SourceType.GITHUB.name, 20) }
            if (cached.isNotEmpty()) RepoResult.Success(cached)
            else RepoResult.Error("Unable to load repositories: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun refreshTrendingNpmCache(): RepoResult<List<DiscoverCacheEntity>> =
        discoverNpmInternal(searchText = "typescript vite react zod", cacheKey = DAILY_TRENDING_NPM_KEY, size = 12, minDownloads = 0L)

    suspend fun discoverNpm(
        query: String = "",
        minDownloads: Long = 0L,
        tag: String = "All",
        sort: String = "downloads"
    ): RepoResult<List<DiscoverCacheEntity>> {
        val cleanQuery = query.trim()
        val cleanTag = if (tag != "All" && tag.isNotBlank()) tag.trim().lowercase() else ""
        val searchTokens = buildList {
            if (cleanQuery.isNotBlank()) add(cleanQuery)
            if (cleanTag.isNotBlank()) add("keywords:$cleanTag")
        }.joinToString(" ").ifBlank {
            if (cleanTag.isNotBlank()) cleanTag else "typescript"
        }

        val cacheKey = "NPM:$minDownloads:$cleanTag:${cleanQuery.lowercase()}:$sort"
        return discoverNpmInternal(
            searchText = searchTokens,
            cacheKey = cacheKey,
            size = 24,
            minDownloads = minDownloads
        )
    }

    private suspend fun discoverNpmInternal(
        searchText: String,
        cacheKey: String,
        size: Int,
        minDownloads: Long = 0L
    ): RepoResult<List<DiscoverCacheEntity>> = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyOnline()) {
            val exactCached = discoverDao.getByCacheKey(cacheKey)
            if (exactCached.isNotEmpty()) return@withContext RepoResult.Success(exactCached)

            val searched = discoverDao.searchCache(
                sourceType = SourceType.NPM.name,
                q = searchText.removePrefix("keywords:").trim(),
                minStars = minDownloads,
                limit = 30
            )
            val fallback = if (searched.isNotEmpty()) searched else discoverDao.getLatestBySource(SourceType.NPM.name, size)
            return@withContext if (fallback.isNotEmpty()) RepoResult.Success(fallback)
            else RepoResult.Error("Offline — no matching npm packages in local cache.")
        }

        try {
            val resp = apiFactory.npmRegistryApi.searchPackages(text = searchText, size = size)
            if (!resp.isSuccessful) {
                val cached = discoverDao.getByCacheKey(cacheKey)
                    .ifEmpty { discoverDao.getLatestBySource(SourceType.NPM.name, size) }
                return@withContext if (cached.isNotEmpty()) RepoResult.Success(cached)
                else RepoResult.Error("npm search error (${resp.code()}).")
            }

            val now = System.currentTimeMillis()
            val pkgs = resp.body()?.objects.orEmpty().map { it.pkg }.filter { it.name.isNotBlank() }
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

            discoverDao.deleteByCacheKey(cacheKey)
            discoverDao.upsertAll(entities)
            RepoResult.Success(entities)
        } catch (e: Exception) {
            val cached = discoverDao.getByCacheKey(cacheKey)
                .ifEmpty { discoverDao.getLatestBySource(SourceType.NPM.name, size) }
            if (cached.isNotEmpty()) RepoResult.Success(cached)
            else RepoResult.Error("Unable to search npm: ${e.localizedMessage ?: "Network error"}")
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

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        discoverDao.clearAll()
        runDao.clearAll()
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
        val items = watchedDao.getAll()
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("sourceType", item.sourceType)
                    .put("fullName", item.fullName)
                    .put("isPinned", item.isPinned)
                    .put("notificationsEnabled", item.notificationsEnabled)
            )
        }
        JSONObject().put("version", 1).put("items", arr).toString(2)
    }

    suspend fun importWatchlistJson(json: String): RepoResult<Int> = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(json)
            val arr = root.getJSONArray("items")
            var added = 0
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val source = obj.optString("sourceType")
                val name = obj.optString("fullName")
                if (name.isBlank()) continue
                val res = if (source == SourceType.NPM.name) {
                    addNpmPackage(name)
                } else {
                    addGitHubRepo(name)
                }
                if (res is RepoResult.Success) {
                    watchedDao.setPinned(res.data.id, obj.optBoolean("isPinned", false))
                    watchedDao.setNotificationsEnabled(res.data.id, obj.optBoolean("notificationsEnabled", true))
                    added++
                }
            }
            RepoResult.Success(added)
        } catch (e: Exception) {
            RepoResult.Error("Invalid watchlist JSON format.")
        }
    }
}
