package dev.involvex

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.involvex.data.local.PreferencesManager
import dev.involvex.data.local.RepoPulseDatabase
import dev.involvex.data.local.SavedFilterEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.ThemeMode
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.data.local.dataStore
import dev.involvex.data.remote.ApiClientFactory
import dev.involvex.data.remote.NetworkMonitor
import dev.involvex.data.repository.RepoPulseRepository
import dev.involvex.data.repository.RepoResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BackupRoundTripTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var database: RepoPulseDatabase
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var repository: RepoPulseRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        markNetworkOnline(context)
        runBlocking { context.dataStore.edit { it.clear() } }

        server = MockWebServer()
        server.dispatcher = backupDispatcher()
        server.start()

        database = Room.inMemoryDatabaseBuilder(context, RepoPulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferencesManager = PreferencesManager(context)

        val baseUrl = server.url("/").toString()
        val apiFactory = ApiClientFactory(
            tokenProvider = { null },
            onRateLimitUpdated = { _, _, _ -> },
            gitHubBaseUrl = baseUrl,
            npmRegistryBaseUrl = baseUrl,
            npmDownloadsBaseUrl = baseUrl,
            gitHubGraphQlUrl = server.url("/graphql").toString()
        )
        repository = RepoPulseRepository(
            context = context,
            database = database,
            preferencesManager = preferencesManager,
            apiFactory = apiFactory,
            networkMonitor = NetworkMonitor(context),
            cachedTokenRef = AtomicReference(null)
        )
    }

    @After
    fun tearDown() {
        database.close()
        server.shutdown()
        runBlocking { context.dataStore.edit { it.clear() } }
    }

    @Test
    fun v2BackupRoundTripRestoresItemsFiltersAndPreferences() = runBlocking {
        seedBackupState()
        val exported = repository.exportWatchlistJson()
        val root = JSONObject(exported)
        assertEquals(2, root.getInt("version"))
        assertEquals("RepoPulse", root.getString("app"))
        assertTrue(root.has("exportedAtEpochMs"))
        assertEquals(3, root.getJSONArray("items").length())
        assertEquals(1, root.getJSONArray("savedFilters").length())

        clearWatchlistAndFilters()
        preferencesManager.setPollIntervalMinutes(30)
        preferencesManager.setNotifyCiFailures(true)
        preferencesManager.setNotifyCiRecoveries(true)
        preferencesManager.setNotifyNewReleases(true)
        preferencesManager.setThemeMode(ThemeMode.OLED_DARK)
        preferencesManager.setShowCiTab(true)
        preferencesManager.setGithubUsername("")
        preferencesManager.setStarsViewMode("stars")
        preferencesManager.setSelectedStarListId("")

        val result = repository.importWatchlistJson(exported)
        assertTrue("import failed: $result", result is RepoResult.Success)
        assertEquals(3, (result as RepoResult.Success).data)

        val github = database.watchedItemDao().getById("gh:square/okhttp")!!
        assertEquals(SourceType.GITHUB.name, github.sourceType)
        assertTrue(github.isPinned)
        assertFalse(github.notificationsEnabled)

        val npm = database.watchedItemDao().getById("npm:vite")!!
        assertEquals("vite", npm.fullName)
        assertFalse(npm.isPinned)
        assertTrue(npm.notificationsEnabled)

        val topic = database.watchedItemDao().getById("topic:compose")!!
        assertEquals("compose", topic.fullName)
        assertTrue(topic.isPinned)

        val filters = database.savedFilterDao().getAll()
        assertEquals(1, filters.size)
        assertEquals("Failing GitHub", filters.single().label)
        assertEquals("GITHUB", filters.single().sourceFilter)
        assertEquals("FAILING", filters.single().ciFilter)

        val prefs = preferencesManager.preferences.first()
        assertEquals(15, prefs.pollIntervalMinutes)
        assertFalse(prefs.notifyCiFailures)
        assertFalse(prefs.notifyCiRecoveries)
        assertFalse(prefs.notifyNewReleases)
        assertEquals(ThemeMode.SYSTEM, prefs.themeMode)
        assertFalse(prefs.showCiTab)
        assertEquals("octocat", prefs.githubUsername)
        assertEquals("lists", prefs.starsViewMode)
        assertEquals("list-1", prefs.selectedStarListId)
    }

    @Test
    fun exportedBackupNeverIncludesTokenSecrets() = runBlocking {
        context.dataStore.edit { prefs ->
            prefs[stringPreferencesKey("token_cipher")] = "restored-cipher"
            prefs[stringPreferencesKey("token_iv")] = "restored-iv"
            prefs[stringPreferencesKey("token_username")] = "octocat"
        }
        database.watchedItemDao().upsert(
            seedItem("gh:square/okhttp", SourceType.GITHUB, "square/okhttp")
        )

        val exported = repository.exportWatchlistJson()
        assertFalse(exported.contains("restored-cipher"))
        assertFalse(exported.contains("restored-iv"))
        assertFalse(exported.contains("token_cipher"))
        assertFalse(exported.contains("token_iv"))
        assertFalse(exported.contains("token_username"))
        assertFalse(exported.contains("tokenUsername"))
        assertFalse(exported.contains("hasToken"))
        val prefsJson = JSONObject(exported).getJSONObject("preferences")
        assertFalse(prefsJson.has("token_cipher"))
        assertFalse(prefsJson.has("tokenUsername"))
        assertFalse(prefsJson.has("hasToken"))
    }

    @Test
    fun v1WatchlistJsonStillImportsItemsWithoutFiltersOrPrefs() = runBlocking {
        preferencesManager.setGithubUsername("keep-me")
        database.savedFilterDao().insert(
            SavedFilterEntity(
                label = "Existing",
                sourceFilter = "ALL",
                ciFilter = "ALL",
                sortOrder = "NAME",
                query = ""
            )
        )
        val v1 = """
            {
              "version": 1,
              "items": [
                {
                  "sourceType": "GITHUB",
                  "fullName": "square/okhttp",
                  "isPinned": true,
                  "notificationsEnabled": false
                }
              ]
            }
        """.trimIndent()

        val result = repository.importWatchlistJson(v1)
        assertTrue("v1 import failed: $result", result is RepoResult.Success)
        assertEquals(1, (result as RepoResult.Success).data)

        val stored = database.watchedItemDao().getById("gh:square/okhttp")!!
        assertTrue(stored.isPinned)
        assertFalse(stored.notificationsEnabled)
        assertEquals(1, database.savedFilterDao().getAll().size)
        assertEquals("keep-me", preferencesManager.preferences.first().githubUsername)
    }

    @Test
    fun unsupportedVersionMalformedJsonAndMissingItemsLeaveDatabaseUnchanged() = runBlocking {
        seedBackupState()
        val beforeItems = database.watchedItemDao().getAll().map { it.id }.toSet()
        val beforeFilters = database.savedFilterDao().getAll().map { it.label }
        val beforeUser = preferencesManager.preferences.first().githubUsername

        val version3 = repository.importWatchlistJson(
            """{"version":3,"items":[{"sourceType":"GITHUB","fullName":"other/repo"}]}"""
        )
        val malformed = repository.importWatchlistJson("{not-json")
        val missingItems = repository.importWatchlistJson("""{"version":2,"savedFilters":[]}""")

        assertTrue(version3 is RepoResult.Error)
        assertTrue(malformed is RepoResult.Error)
        assertTrue(missingItems is RepoResult.Error)
        assertEquals(beforeItems, database.watchedItemDao().getAll().map { it.id }.toSet())
        assertEquals(beforeFilters, database.savedFilterDao().getAll().map { it.label })
        assertEquals(beforeUser, preferencesManager.preferences.first().githubUsername)
    }

    @Test
    fun reimportingV2BackupDoesNotDuplicateSavedFilters() = runBlocking {
        seedBackupState()
        val exported = repository.exportWatchlistJson()

        val first = repository.importWatchlistJson(exported)
        val second = repository.importWatchlistJson(exported)
        assertTrue(first is RepoResult.Success)
        assertTrue(second is RepoResult.Success)
        assertEquals(1, database.savedFilterDao().getAll().size)
        assertEquals(3, database.watchedItemDao().count())
    }

    private suspend fun seedBackupState() {
        database.watchedItemDao().upsert(
            seedItem("gh:square/okhttp", SourceType.GITHUB, "square/okhttp", pinned = true, notifications = false)
        )
        database.watchedItemDao().upsert(
            seedItem("npm:vite", SourceType.NPM, "vite", pinned = false, notifications = true)
        )
        database.watchedItemDao().upsert(
            seedItem("topic:compose", SourceType.TOPIC, "compose", pinned = true, notifications = true)
        )
        database.savedFilterDao().insert(
            SavedFilterEntity(
                label = "Failing GitHub",
                sourceFilter = "GITHUB",
                ciFilter = "FAILING",
                sortOrder = "NAME",
                query = "okhttp"
            )
        )
        preferencesManager.setPollIntervalMinutes(15)
        preferencesManager.setNotifyCiFailures(false)
        preferencesManager.setNotifyCiRecoveries(false)
        preferencesManager.setNotifyNewReleases(false)
        preferencesManager.setThemeMode(ThemeMode.SYSTEM)
        preferencesManager.setShowCiTab(false)
        preferencesManager.setGithubUsername("octocat")
        preferencesManager.setStarsViewMode("lists")
        preferencesManager.setSelectedStarListId("list-1")
    }

    private suspend fun clearWatchlistAndFilters() {
        database.watchedItemDao().getAll().forEach { item ->
            repository.removeWatchedItem(item.id)
        }
        database.savedFilterDao().getAll().forEach { filter ->
            database.savedFilterDao().deleteById(filter.id)
        }
    }

    private fun seedItem(
        id: String,
        source: SourceType,
        fullName: String,
        pinned: Boolean = false,
        notifications: Boolean = true
    ) = WatchedItemEntity(
        id = id,
        sourceType = source.name,
        fullName = fullName,
        description = "seed",
        ownerOrScope = fullName.substringBefore("/"),
        languageOrKeywords = "seed",
        starsOrDownloads = 1,
        weeklyDownloadTrendJson = "[]",
        latestVersion = "1.0.0",
        latestReleaseSummary = "seed",
        ciStatus = "UNKNOWN",
        openIssuesCount = 0,
        defaultBranch = "main",
        isPinned = pinned,
        notificationsEnabled = notifications,
        lastSyncedAt = 1L,
        htmlUrl = "https://example.test/$fullName"
    )

    private fun backupDispatcher() = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.path.orEmpty()
            return when {
                path.startsWith("/repos/square/okhttp/releases/latest") -> json(
                    """{"tag_name":"v1.0.0","name":"OkHttp 1.0","body":"Notes","published_at":"2026-12-02T00:00:00Z","html_url":"https://github.com/square/okhttp/releases/tag/v1.0.0"}"""
                )
                path.startsWith("/repos/square/okhttp/releases") -> json(
                    """[{"tag_name":"v1.0.0","name":"OkHttp 1.0","body":"Notes","published_at":"2026-12-02T00:00:00Z","html_url":"https://github.com/square/okhttp/releases/tag/v1.0.0"}]"""
                )
                path.startsWith("/repos/square/okhttp/actions/runs") -> json(
                    """{"total_count":0,"workflow_runs":[]}"""
                )
                path.startsWith("/repos/square/okhttp") -> json(
                    """
                    {
                      "id": 1,
                      "name": "okhttp",
                      "full_name": "square/okhttp",
                      "description": "An HTTP client",
                      "owner": { "login": "square" },
                      "language": "Kotlin",
                      "stargazers_count": 45000,
                      "open_issues_count": 12,
                      "default_branch": "master",
                      "html_url": "https://github.com/square/okhttp",
                      "pushed_at": "2026-12-01T00:00:00Z",
                      "updated_at": "2026-12-01T00:00:00Z"
                    }
                    """.trimIndent()
                )
                path.startsWith("/search/repositories") -> json(
                    """
                    {
                      "total_count": 1,
                      "items": [
                        {
                          "id": 2,
                          "name": "compose",
                          "full_name": "android/compose",
                          "description": "Compose",
                          "owner": { "login": "android" },
                          "language": "Kotlin",
                          "stargazers_count": 10,
                          "open_issues_count": 0,
                          "default_branch": "main",
                          "html_url": "https://github.com/android/compose",
                          "pushed_at": "2026-12-01T00:00:00Z",
                          "updated_at": "2026-12-01T00:00:00Z"
                        }
                      ]
                    }
                    """.trimIndent()
                )
                path.startsWith("/downloads/range/last-week/") -> json(
                    """{"downloads":[{"day":"2026-12-01","downloads":12}],"package":"vite"}"""
                )
                path.startsWith("/downloads/point/last-week/") -> json(
                    """{"downloads":12,"package":"vite"}"""
                )
                path == "/vite" || path.startsWith("/vite?") -> json(
                    """{"name":"vite","description":"Frontend tooling","dist-tags":{"latest":"6.0.0"},"keywords":["bundler"]}"""
                )
                else -> MockResponse().setResponseCode(404).setBody("""{"message":"not found"}""")
            }
        }
    }

    private fun json(body: String): MockResponse =
        MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setHeader("x-ratelimit-remaining", "59")
            .setHeader("x-ratelimit-limit", "60")
            .setHeader("x-ratelimit-reset", "0")
            .setBody(body)
}
