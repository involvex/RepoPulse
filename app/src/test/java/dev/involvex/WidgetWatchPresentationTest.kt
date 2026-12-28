package dev.involvex

import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.widget.WidgetWatchPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetWatchPresentationTest {

    @Test
    fun pulseCountsIgnoreTopicsAndNpmPackages() {
        val items = listOf(
            watched("gh:a/one", SourceType.GITHUB, CiStatus.PASSING),
            watched("gh:a/two", SourceType.GITHUB, CiStatus.FAILING),
            watched("topic:compose", SourceType.TOPIC, CiStatus.UNKNOWN),
            watched("npm:react", SourceType.NPM, CiStatus.UNKNOWN)
        )

        val counts = WidgetWatchPresentation.pulseCounts(items)
        assertEquals(1, counts.passing)
        assertEquals(1, counts.failing)
        assertEquals(0, counts.running)
        assertEquals(4, counts.watchedCount)
    }

    @Test
    fun stackRowMarksTopicsWithoutCiColor() {
        val topic = WidgetWatchPresentation.stackRow(
            watched("topic:compose", SourceType.TOPIC, CiStatus.UNKNOWN, latestVersion = "square/okhttp")
        )
        assertEquals("#compose", topic.title)
        assertEquals("square/okh", topic.trailing)
        assertFalse(topic.usesCiColor)

        val repo = WidgetWatchPresentation.stackRow(
            watched("gh:square/okhttp", SourceType.GITHUB, CiStatus.FAILING, latestVersion = "v5.0.0")
        )
        assertEquals("square/okhttp", repo.title)
        assertTrue(repo.usesCiColor)
    }

    private fun watched(
        id: String,
        source: SourceType,
        ci: CiStatus,
        latestVersion: String = "v1"
    ) = WatchedItemEntity(
        id = id,
        sourceType = source.name,
        fullName = id.substringAfter(":"),
        description = "",
        ownerOrScope = "",
        languageOrKeywords = "",
        starsOrDownloads = 0,
        weeklyDownloadTrendJson = "[]",
        latestVersion = latestVersion,
        latestReleaseSummary = "",
        ciStatus = ci.name,
        openIssuesCount = 0,
        defaultBranch = "main",
        isPinned = false,
        notificationsEnabled = true,
        lastSyncedAt = 0L,
        htmlUrl = ""
    )
}
