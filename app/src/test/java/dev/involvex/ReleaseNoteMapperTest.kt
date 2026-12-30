package dev.involvex

import dev.involvex.data.remote.GitHubReleaseDto
import dev.involvex.data.repository.ReleaseNoteMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNoteMapperTest {

    @Test
    fun mapsGitHubReleaseIntoCacheRow() {
        val dto = GitHubReleaseDto(
            tagName = "v1.2.0",
            name = "Compose notes",
            body = "Fixed widgets\n\nCached offline",
            publishedAt = "2026-12-01T00:00:00Z",
            htmlUrl = "https://github.com/square/okhttp/releases/tag/v1.2.0"
        )

        val note = ReleaseNoteMapper.fromGitHub(
            dto = dto,
            watchedItemId = "gh:square/okhttp",
            owner = "square",
            repo = "okhttp",
            cachedAt = 42L
        )

        requireNotNull(note)
        assertEquals("gh:square/okhttp:v1.2.0", note.id)
        assertEquals("v1.2.0", note.version)
        assertEquals("Compose notes", note.title)
        assertEquals("Fixed widgets\n\nCached offline", note.bodyMarkdown)
        assertTrue(note.publishedAt > 0L)
        assertEquals(42L, note.cachedAt)
    }

    @Test
    fun skipsBlankTagsAndFallsBackToTagTitle() {
        assertNull(
            ReleaseNoteMapper.fromGitHub(
                dto = GitHubReleaseDto(tagName = "  "),
                watchedItemId = "gh:owner/repo",
                owner = "owner",
                repo = "repo",
                cachedAt = 1L
            )
        )

        val note = ReleaseNoteMapper.fromGitHub(
            dto = GitHubReleaseDto(tagName = "v2.0.0"),
            watchedItemId = "gh:owner/repo",
            owner = "owner",
            repo = "repo",
            cachedAt = 1L
        )
        requireNotNull(note)
        assertEquals("v2.0.0", note.title)
        assertEquals("https://github.com/owner/repo/releases/tag/v2.0.0", note.htmlUrl)
    }

    @Test
    fun summaryKeepsFirstFourNonBlankLines() {
        val summary = ReleaseNoteMapper.summary(
            body = "\nOne\n\nTwo\nThree\nFour\nFive",
            name = "Release"
        )
        assertEquals("One\nTwo\nThree\nFour", summary)
        assertEquals("Release", ReleaseNoteMapper.summary(body = "  ", name = "Release"))
    }
}
