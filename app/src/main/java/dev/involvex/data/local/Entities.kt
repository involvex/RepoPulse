package dev.involvex.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SourceType {
    GITHUB,
    NPM,
    TOPIC
}

enum class CiStatus {
    PASSING,
    FAILING,
    RUNNING,
    QUEUED,
    UNKNOWN
}

enum class AlertType {
    CI_FAILURE,
    CI_RECOVERY,
    NEW_RELEASE,
    TOPIC_UPDATE
}

enum class ThemeMode {
    OLED_DARK,
    DYNAMIC,
    SYSTEM
}

@Entity(tableName = "watched_items")
data class WatchedItemEntity(
    @PrimaryKey val id: String, // e.g. "gh:owner/repo" or "npm:package-name"
    val sourceType: String, // SourceType.name
    val fullName: String,
    val description: String,
    val ownerOrScope: String,
    val languageOrKeywords: String,
    val starsOrDownloads: Long,
    val weeklyDownloadTrendJson: String, // JSON array of daily counts for sparkline
    val latestVersion: String,
    val latestReleaseSummary: String,
    val ciStatus: String, // CiStatus.name
    val openIssuesCount: Int,
    val defaultBranch: String,
    val isPinned: Boolean,
    val notificationsEnabled: Boolean,
    val lastSyncedAt: Long,
    val htmlUrl: String
)

@Entity(
    tableName = "workflow_runs",
    foreignKeys = [
        ForeignKey(
            entity = WatchedItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["watchedItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("watchedItemId")]
)
data class WorkflowRunEntity(
    @PrimaryKey val runId: Long,
    val watchedItemId: String,
    val repoFullName: String,
    val workflowName: String,
    val displayTitle: String,
    val branch: String,
    val commitSha: String,
    val status: String, // queued, in_progress, completed
    val conclusion: String?, // success, failure, cancelled, skipped, null
    val durationSeconds: Long,
    val actorLogin: String,
    val event: String,
    val runUrl: String,
    val updatedAt: String,
    val updatedEpochMs: Long
)

@Entity(
    tableName = "alert_events",
    indices = [Index("watchedItemId"), Index("createdAt")]
)
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val watchedItemId: String,
    val itemTitle: String,
    val alertType: String, // AlertType.name
    val message: String,
    val createdAt: Long,
    val isRead: Boolean = false
)

@Entity(tableName = "saved_filters")
data class SavedFilterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val sourceFilter: String, // ALL, GITHUB, NPM
    val ciFilter: String, // ALL, FAILING, PASSING, RUNNING, PINNED
    val sortOrder: String, // PINNED_UPDATED, STARS_DOWNLOADS, NAME
    val query: String
)

@Entity(tableName = "discover_cache")
data class DiscoverCacheEntity(
    @PrimaryKey val id: String, // "gh:owner/repo" or "npm:name"
    val sourceType: String,
    val fullName: String,
    val description: String,
    val ownerOrScope: String,
    val languageOrKeywords: String,
    val starsOrDownloads: Long,
    val latestVersion: String,
    val htmlUrl: String,
    val cacheKey: String, // e.g. "GITHUB:Kotlin" or "NPM:compose"
    val cachedAt: Long,
    val pushedAt: String = "",
    val latestReleaseTag: String = "",
    val latestReleasePublishedAt: String = ""
)

@Entity(tableName = "pending_watch_queue")
data class PendingWatchEntity(
    @PrimaryKey val id: String, // e.g. "gh:owner/repo" or "npm:package"
    val sourceType: String, // SourceType.name
    val rawInput: String,
    val displayName: String,
    val queuedAt: Long
)

@Entity(
    tableName = "release_notes",
    indices = [Index("watchedItemId"), Index("publishedAt")]
)
data class ReleaseNoteEntity(
    @PrimaryKey val id: String, // e.g. "gh:owner/repo:v1.2.0" or "npm:package:1.2.0"
    val watchedItemId: String,
    val version: String,
    val title: String,
    val bodyMarkdown: String,
    val publishedAt: Long,
    val htmlUrl: String,
    val cachedAt: Long
)
