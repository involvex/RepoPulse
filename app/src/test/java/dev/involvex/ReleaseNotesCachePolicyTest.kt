package dev.involvex

import dev.involvex.data.repository.ReleaseNotesCachePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesCachePolicyTest {

    @Test
    fun fetchesWhenCacheIsEmpty() {
        assertTrue(ReleaseNotesCachePolicy.shouldFetchHistory(null, "v1.0.1"))
        assertTrue(ReleaseNotesCachePolicy.shouldFetchHistory("  ", "v1.0.1"))
        assertTrue(ReleaseNotesCachePolicy.shouldFetchHistory(null, null))
    }

    @Test
    fun fetchesWhenLatestTagChanged() {
        assertTrue(ReleaseNotesCachePolicy.shouldFetchHistory("v1.0.0", "v1.0.1"))
    }

    @Test
    fun skipsWhenLatestTagMatchesCache() {
        assertFalse(ReleaseNotesCachePolicy.shouldFetchHistory("v1.0.1", "v1.0.1"))
    }

    @Test
    fun keepsExistingNotesWhenLatestTagIsUnknown() {
        assertFalse(ReleaseNotesCachePolicy.shouldFetchHistory("v1.0.1", null))
        assertFalse(ReleaseNotesCachePolicy.shouldFetchHistory("v1.0.1", " "))
    }
}
