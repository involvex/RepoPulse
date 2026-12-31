package dev.involvex

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.involvex.data.local.AlertType
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.PreferencesManager
import dev.involvex.data.local.ReleaseNoteEntity
import dev.involvex.data.local.RepoPulseDatabase
import dev.involvex.data.local.SourceType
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class RepoPulseRepositorySyncTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var database: RepoPulseDatabase
    private lateinit var repository: RepoPulseRepository
    private val latestTag = AtomicReference("v1.0.0")
    private val historyFetches = AtomicInteger(0)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        markNetworkOnline(context)
        runBlocking { context.dataStore.edit { it.clear() } }

        server = MockWebServer()
        server.dispatcher = githubDispatcher()
        server.start()

        database = Room.inMemoryDatabaseBuilder(context, RepoPulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()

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
            preferencesManager = PreferencesManager(context),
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
    fun syncSingleItemPersistsGitHubRepoFromMockServer() = runBlocking {
        database.watchedItemDao().upsert(watchedItem(latestVersion = "v1.0.0"))

        val result = repository.syncSingleItem("gh:square/okhttp", emitAlerts = false)

        assertTrue("sync failed: $result", result is RepoResult.Success)
        val stored = database.watchedItemDao().getById("gh:square/okhttp")!!
        assertEquals("square/okhttp", stored.fullName)
        assertEquals("An HTTP client", stored.description)
        assertEquals(45000L, stored.starsOrDownloads)
        assertEquals("v1.0.0", stored.latestVersion)
        assertEquals(CiStatus.PASSING.name, stored.ciStatus)
        assertEquals(1, database.releaseNoteDao().getNotesForItem("gh:square/okhttp").size)
    }

    @Test
    fun newLatestTagRefetchesReleaseHistoryAndEmitsReleaseAlert() = runBlocking {
        database.watchedItemDao().upsert(watchedItem(latestVersion = "v1.0.0"))
        database.releaseNoteDao().upsertAll(
            listOf(
                ReleaseNoteEntity(
                    id = "gh:square/okhttp:v1.0.0",
                    watchedItemId = "gh:square/okhttp",
                    version = "v1.0.0",
                    title = "OkHttp 1.0",
                    bodyMarkdown = "First cut",
                    publishedAt = 1L,
                    htmlUrl = "https://github.com/square/okhttp/releases/tag/v1.0.0",
                    cachedAt = 1L
                )
            )
        )
        historyFetches.set(0)
        latestTag.set("v1.1.0")

        val result = repository.syncSingleItem("gh:square/okhttp", emitAlerts = true)

        assertTrue("sync failed: $result", result is RepoResult.Success)
        val stored = database.watchedItemDao().getById("gh:square/okhttp")!!
        assertEquals("v1.1.0", stored.latestVersion)
        assertEquals(1, historyFetches.get())
        val notes = database.releaseNoteDao().getNotesForItem("gh:square/okhttp")
        assertEquals("v1.1.0", notes.first().version)
        val alerts = repository.alerts.first()
        assertEquals(1, alerts.size)
        assertEquals(AlertType.NEW_RELEASE.name, alerts.first().alertType)
        assertTrue(alerts.first().message.contains("v1.1.0"))
    }

    @Test
    fun unchangedLatestTagKeepsCachedReleaseHistory() = runBlocking {
        database.watchedItemDao().upsert(watchedItem(latestVersion = "v1.0.0"))
        database.releaseNoteDao().upsertAll(
            listOf(
                ReleaseNoteEntity(
                    id = "gh:square/okhttp:v1.0.0",
                    watchedItemId = "gh:square/okhttp",
                    version = "v1.0.0",
                    title = "OkHttp 1.0",
                    bodyMarkdown = "First cut",
                    publishedAt = 1L,
                    htmlUrl = "https://github.com/square/okhttp/releases/tag/v1.0.0",
                    cachedAt = 1L
                )
            )
        )
        historyFetches.set(0)
        latestTag.set("v1.0.0")

        val result = repository.syncSingleItem("gh:square/okhttp", emitAlerts = true)

        assertTrue("sync failed: $result", result is RepoResult.Success)
        assertEquals(0, historyFetches.get())
        assertEquals("v1.0.0", database.releaseNoteDao().getNotesForItem("gh:square/okhttp").single().version)
        assertTrue(repository.alerts.first().isEmpty())
    }

    private fun githubDispatcher() = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.path.orEmpty()
            return when {
                path.startsWith("/repos/square/okhttp/releases/latest") -> json(
                    releaseJson(latestTag.get(), "OkHttp ${latestTag.get()}")
                )
                path.startsWith("/repos/square/okhttp/releases") -> {
                    historyFetches.incrementAndGet()
                    json("[${releaseJson(latestTag.get(), "OkHttp ${latestTag.get()}")}]")
                }
                path.startsWith("/repos/square/okhttp/actions/runs") -> json(
                    """
                    {
                      "total_count": 1,
                      "workflow_runs": [
                        {
                          "id": 99,
                          "name": "CI",
                          "display_title": "CI",
                          "head_branch": "main",
                          "head_sha": "abcdef1",
                          "status": "completed",
                          "conclusion": "success",
                          "event": "push",
                          "html_url": "https://github.com/square/okhttp/actions/runs/99",
                          "actor": { "login": "square" },
                          "created_at": "2026-12-01T00:00:00Z",
                          "updated_at": "2026-12-01T00:05:00Z",
                          "run_started_at": "2026-12-01T00:00:00Z"
                        }
                      ]
                    }
                    """.trimIndent()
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

    private fun releaseJson(tag: String, name: String): String =
        """
        {
          "tag_name": "$tag",
          "name": "$name",
          "body": "Notes for $tag",
          "published_at": "2026-12-02T00:00:00Z",
          "html_url": "https://github.com/square/okhttp/releases/tag/$tag"
        }
        """.trimIndent()

    private fun watchedItem(latestVersion: String) = WatchedItemEntity(
        id = "gh:square/okhttp",
        sourceType = SourceType.GITHUB.name,
        fullName = "square/okhttp",
        description = "cached",
        ownerOrScope = "square",
        languageOrKeywords = "Kotlin",
        starsOrDownloads = 1,
        weeklyDownloadTrendJson = "[]",
        latestVersion = latestVersion,
        latestReleaseSummary = "cached notes",
        ciStatus = CiStatus.UNKNOWN.name,
        openIssuesCount = 0,
        defaultBranch = "master",
        isPinned = false,
        notificationsEnabled = true,
        lastSyncedAt = 1L,
        htmlUrl = "https://github.com/square/okhttp"
    )
}
