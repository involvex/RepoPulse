package dev.involvex

import dev.involvex.data.local.SourceType
import dev.involvex.data.repository.SharedWatchParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedWatchParserTest {

    @Test
    fun parsesHttpsGitHubUrlAndRawSlug() {
        assertEquals(
            SourceType.GITHUB to "square/okhttp",
            SharedWatchParser.parse("https://github.com/square/okhttp")?.let { it.source to it.input }
        )
        assertEquals(
            SourceType.GITHUB to "square/okhttp",
            SharedWatchParser.parse("square/okhttp")?.let { it.source to it.input }
        )
        assertEquals("square/okhttp", SharedWatchParser.githubSlug("https://github.com/square/okhttp.git"))
    }

    @Test
    fun parsesNpmUrlIncludingScopedAndEncodedNames() {
        assertEquals(
            SourceType.NPM to "vite",
            SharedWatchParser.parse("https://www.npmjs.com/package/vite")?.let { it.source to it.input }
        )
        assertEquals(
            SourceType.NPM to "@types/node",
            SharedWatchParser.parse("https://www.npmjs.com/package/@types/node")?.let { it.source to it.input }
        )
        assertEquals(
            SourceType.NPM to "@types/node",
            SharedWatchParser.parse("https://www.npmjs.com/package/%40types%2Fnode")?.let { it.source to it.input }
        )
        assertEquals("@tanstack/react-query", SharedWatchParser.npmPackageName("@tanstack/react-query"))
    }

    @Test
    fun extractsUrlFromSharedProse() {
        val draft = SharedWatchParser.parse(
            "Check this out: OkHttp\nhttps://github.com/square/okhttp/issues/123"
        )
        requireNotNull(draft)
        assertEquals(SourceType.GITHUB, draft.source)
        assertEquals("square/okhttp", draft.input)
    }

    @Test
    fun shareFallsBackToSubjectWhenTextHasNoMatch() {
        val draft = SharedWatchParser.parseShare(
            text = "see the project page",
            subject = "https://www.npmjs.com/package/react"
        )
        requireNotNull(draft)
        assertEquals(SourceType.NPM, draft.source)
        assertEquals("react", draft.input)
    }

    @Test
    fun ignoresGarbageAndReservedGitHubPaths() {
        assertNull(SharedWatchParser.parse(null))
        assertNull(SharedWatchParser.parse("   "))
        assertNull(SharedWatchParser.parse("not a repo or package!!!"))
        assertNull(SharedWatchParser.parse("https://github.com/topics"))
        assertNull(SharedWatchParser.githubSlug("not a slug"))
    }

    @Test
    fun parsesTopicUrlsAndPrefixedSlugs() {
        assertEquals(
            SourceType.TOPIC to "compose",
            SharedWatchParser.parse("https://github.com/topics/compose")?.let { it.source to it.input }
        )
        assertEquals(
            SourceType.TOPIC to "cli",
            SharedWatchParser.parse("topic:cli")?.let { it.source to it.input }
        )
    }
}
