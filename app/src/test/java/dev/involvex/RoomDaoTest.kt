package dev.involvex

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.involvex.data.local.AlertEventEntity
import dev.involvex.data.local.AlertType
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.RepoPulseDatabase
import dev.involvex.data.local.SavedFilterEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.WatchedItemEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class RoomDaoTest {

    private lateinit var database: RepoPulseDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, RepoPulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun watchlistUpsertPinAndDelete() = runBlocking {
        val dao = database.watchedItemDao()
        val item = watchedItem(id = "gh:square/okhttp", fullName = "square/okhttp", pinned = false)

        dao.upsert(item)
        assertEquals(1, dao.count())
        assertEquals("square/okhttp", dao.getById(item.id)?.fullName)

        dao.setPinned(item.id, true)
        assertTrue(dao.getById(item.id)!!.isPinned)
        assertEquals(listOf(item.id), dao.observeWatchedIds().first())

        dao.deleteById(item.id)
        assertEquals(0, dao.count())
        assertNull(dao.getById(item.id))
    }

    @Test
    fun savedFilterInsertAndGetAllRoundTrip() = runBlocking {
        val dao = database.savedFilterDao()
        dao.insert(
            SavedFilterEntity(
                label = "Failing GitHub",
                sourceFilter = "GITHUB",
                ciFilter = "FAILING",
                sortOrder = "NAME",
                query = "okhttp"
            )
        )

        val stored = dao.getAll()
        assertEquals(1, stored.size)
        assertEquals("Failing GitHub", stored.single().label)
        assertEquals("GITHUB", stored.single().sourceFilter)
        assertEquals("okhttp", stored.single().query)

        dao.deleteById(stored.single().id)
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun discoverCacheReplaceThenAppendKeepsBothPages() = runBlocking {
        val dao = database.discoverCacheDao()
        val cacheKey = "GITHUB:compose"
        val page1 = discoverItem(id = "gh:android/compose", cacheKey = cacheKey, stars = 10, cachedAt = 1L)
        val page2 = discoverItem(id = "gh:square/okhttp", cacheKey = cacheKey, stars = 20, cachedAt = 2L)
        val otherKey = discoverItem(id = "gh:other/repo", cacheKey = "GITHUB:other", stars = 5, cachedAt = 3L)

        dao.upsertAll(listOf(page1, otherKey))
        dao.deleteByCacheKey(cacheKey)
        dao.upsertAll(listOf(page1))
        assertEquals(listOf(page1.id), dao.getByCacheKey(cacheKey).map { it.id })
        assertEquals(listOf(otherKey.id), dao.getByCacheKey(otherKey.cacheKey).map { it.id })

        dao.upsertAll(listOf(page2))
        assertEquals(setOf(page1.id, page2.id), dao.getByCacheKey(cacheKey).map { it.id }.toSet())
    }

    @Test
    fun alertsInsertMarkReadAndUnreadCount() = runBlocking {
        val dao = database.alertEventDao()
        dao.insert(
            AlertEventEntity(
                watchedItemId = "gh:square/okhttp",
                itemTitle = "square/okhttp",
                alertType = AlertType.NEW_RELEASE.name,
                message = "New release v5.0.0 published",
                createdAt = 10L,
                isRead = false
            )
        )
        dao.insert(
            AlertEventEntity(
                watchedItemId = "gh:square/okhttp",
                itemTitle = "square/okhttp",
                alertType = AlertType.CI_FAILURE.name,
                message = "GitHub Actions workflow failed",
                createdAt = 20L,
                isRead = false
            )
        )

        assertEquals(2, dao.observeUnreadCount().first())
        val newest = dao.getRecent(2)
        assertEquals(AlertType.CI_FAILURE.name, newest.first().alertType)

        dao.markRead(newest.first().id)
        assertEquals(1, dao.observeUnreadCount().first())
        assertTrue(dao.getRecent(2).first { it.id == newest.first().id }.isRead)

        dao.markAllRead()
        assertEquals(0, dao.observeUnreadCount().first())
    }

    private fun watchedItem(
        id: String,
        fullName: String,
        pinned: Boolean
    ) = WatchedItemEntity(
        id = id,
        sourceType = SourceType.GITHUB.name,
        fullName = fullName,
        description = "HTTP client",
        ownerOrScope = "square",
        languageOrKeywords = "Kotlin",
        starsOrDownloads = 100,
        weeklyDownloadTrendJson = "[]",
        latestVersion = "v1.0.0",
        latestReleaseSummary = "Initial",
        ciStatus = CiStatus.PASSING.name,
        openIssuesCount = 0,
        defaultBranch = "main",
        isPinned = pinned,
        notificationsEnabled = true,
        lastSyncedAt = 1L,
        htmlUrl = "https://github.com/$fullName"
    )

    private fun discoverItem(
        id: String,
        cacheKey: String,
        stars: Long,
        cachedAt: Long
    ) = DiscoverCacheEntity(
        id = id,
        sourceType = SourceType.GITHUB.name,
        fullName = id.removePrefix("gh:"),
        description = "cached",
        ownerOrScope = id.substringAfter("gh:").substringBefore("/"),
        languageOrKeywords = "Kotlin",
        starsOrDownloads = stars,
        latestVersion = "",
        htmlUrl = "https://github.com/${id.removePrefix("gh:")}",
        cacheKey = cacheKey,
        cachedAt = cachedAt
    )
}
