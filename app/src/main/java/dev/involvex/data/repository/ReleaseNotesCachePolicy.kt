package dev.involvex.data.repository

object ReleaseNotesCachePolicy {
    /**
     * Fetch the 10-item release history when the cache is empty, or when the
     * latest GitHub tag differs from the newest cached version.
     * A missing latest tag keeps existing notes so a failed probe does not
     * trigger another history request.
     */
    fun shouldFetchHistory(cachedNewestVersion: String?, latestTag: String?): Boolean {
        if (cachedNewestVersion.isNullOrBlank()) return true
        if (latestTag.isNullOrBlank()) return false
        return cachedNewestVersion != latestTag
    }
}
