package dev.involvex.data.repository

import dev.involvex.data.local.DiscoverCacheEntity

data class PagedDiscoverResult(
    val items: List<DiscoverCacheEntity>,
    val hasMore: Boolean,
    val page: Int = 1,
    val endCursor: String? = null,
    val restPage: Int = 1,
    val usedGraphQl: Boolean = false
)

object DiscoverPageMerge {
    const val GITHUB_SEARCH_PAGE_SIZE = 30
    const val NPM_SEARCH_PAGE_SIZE = 24
    const val GITHUB_SEARCH_MAX_RESULTS = 1000
    const val STARS_REST_PAGE_SIZE = 30

    fun merge(
        existing: List<DiscoverCacheEntity>,
        incoming: List<DiscoverCacheEntity>,
        keyOf: (DiscoverCacheEntity) -> String = { it.id }
    ): List<DiscoverCacheEntity> {
        if (incoming.isEmpty()) return existing
        val seen = existing.map(keyOf).toHashSet()
        return existing + incoming.filter { seen.add(keyOf(it)) }
    }

    fun hasMoreOffsetPage(
        page: Int,
        pageSize: Int,
        returnedCount: Int,
        totalCount: Int? = null,
        maxAccessible: Int = Int.MAX_VALUE
    ): Boolean {
        if (pageSize <= 0 || returnedCount < pageSize) return false
        val fetched = page * pageSize
        if (totalCount != null && totalCount > 0) {
            return fetched < minOf(totalCount, maxAccessible)
        }
        return fetched < maxAccessible
    }
}
