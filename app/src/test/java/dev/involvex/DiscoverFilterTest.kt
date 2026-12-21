package dev.involvex

import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.SourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverFilterTest {

    @Test
    fun gitHubFilterTermsBuildCorrectly() {
        val language = "Kotlin"
        val tag = "compose"
        val minStars = 1000
        val query = "ui"

        val terms = buildList {
            if (query.isNotBlank()) add(query.trim())
            if (language != "All") add("language:${language.lowercase()}")
            if (tag != "All" && tag.isNotBlank()) add("topic:${tag.lowercase().trim()}")
            if (minStars > 0) add("stars:>=$minStars")
        }

        assertTrue(terms.contains("ui"))
        assertTrue(terms.contains("language:kotlin"))
        assertTrue(terms.contains("topic:compose"))
        assertTrue(terms.contains("stars:>=1000"))
    }

    @Test
    fun npmFilterQueryCombinesTagAndQuery() {
        val query = "validator"
        val tag = "typescript"
        val searchTokens = buildList {
            if (query.isNotBlank()) add(query.trim())
            if (tag != "All" && tag.isNotBlank()) add("keywords:${tag.lowercase().trim()}")
        }.joinToString(" ")

        assertEquals("validator keywords:typescript", searchTokens)
    }

    @Test
    fun discoverEntityMaintainsOfflineFields() {
        val entity = DiscoverCacheEntity(
            id = "npm:zod",
            sourceType = SourceType.NPM.name,
            fullName = "zod",
            description = "TypeScript-first schema validation",
            ownerOrScope = "colinhacks",
            languageOrKeywords = "typescript, validation, schema",
            starsOrDownloads = 12_500_000L,
            latestVersion = "3.23.8",
            htmlUrl = "https://www.npmjs.com/package/zod",
            cacheKey = "NPM:0:typescript:zod:downloads",
            cachedAt = 1700000000000L
        )

        assertEquals("npm:zod", entity.id)
        assertEquals(SourceType.NPM.name, entity.sourceType)
        assertTrue(entity.starsOrDownloads > 10_000_000L)
        assertTrue(entity.languageOrKeywords.contains("validation"))
    }
}
