package dev.involvex

import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.repository.DiscoverPageMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverPageMergeTest {

    @Test
    fun mergeKeepsExistingOrderAndDropsDuplicateIds() {
        val first = entity("gh:square/okhttp", "square/okhttp")
        val duplicate = entity("gh:square/okhttp", "square/okhttp")
        val second = entity("gh:square/retrofit", "square/retrofit")

        val merged = DiscoverPageMerge.merge(listOf(first), listOf(duplicate, second))

        assertEquals(listOf("gh:square/okhttp", "gh:square/retrofit"), merged.map { it.id })
    }

    @Test
    fun mergeByFullNameDropsStarFeedDuplicates() {
        val first = entity("STARS:me:gh:square/okhttp", "square/okhttp")
        val duplicate = entity("STARS:me:gh:square/okhttp", "square/okhttp")
        val second = entity("STARS:me:gh:square/retrofit", "square/retrofit")

        val merged = DiscoverPageMerge.merge(listOf(first), listOf(duplicate, second)) { it.fullName }

        assertEquals(listOf("square/okhttp", "square/retrofit"), merged.map { it.fullName })
        assertEquals(2, merged.size)
    }

    @Test
    fun hasMoreStopsOnPartialPage() {
        assertFalse(
            DiscoverPageMerge.hasMoreOffsetPage(
                page = 2,
                pageSize = 30,
                returnedCount = 12,
                totalCount = 42
            )
        )
    }

    @Test
    fun hasMoreStopsAtGitHubSearchCap() {
        assertFalse(
            DiscoverPageMerge.hasMoreOffsetPage(
                page = 34,
                pageSize = 30,
                returnedCount = 30,
                totalCount = 5000,
                maxAccessible = DiscoverPageMerge.GITHUB_SEARCH_MAX_RESULTS
            )
        )
        assertTrue(
            DiscoverPageMerge.hasMoreOffsetPage(
                page = 1,
                pageSize = 30,
                returnedCount = 30,
                totalCount = 90,
                maxAccessible = DiscoverPageMerge.GITHUB_SEARCH_MAX_RESULTS
            )
        )
    }

    private fun entity(id: String, fullName: String) = DiscoverCacheEntity(
        id = id,
        sourceType = SourceType.GITHUB.name,
        fullName = fullName,
        description = "desc",
        ownerOrScope = fullName.substringBefore("/"),
        languageOrKeywords = "Kotlin",
        starsOrDownloads = 1L,
        latestVersion = "main",
        htmlUrl = "https://github.com/$fullName",
        cacheKey = "GITHUB:all",
        cachedAt = 1L
    )
}
