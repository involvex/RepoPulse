package dev.involvex.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.ReleaseNoteEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.data.local.WorkflowRunEntity
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.data.repository.WorkflowJobsUiState
import dev.involvex.ui.components.CiStatusBadge
import dev.involvex.ui.components.EmptyStatePanel
import dev.involvex.ui.components.SourcePill
import dev.involvex.ui.components.SparklineChart

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailScreen(
    item: WatchedItemEntity?,
    discoverItem: DiscoverCacheEntity? = null,
    runs: List<WorkflowRunEntity>,
    hasToken: Boolean,
    isRefreshing: Boolean,
    rerunningRunId: Long?,
    onRefresh: () -> Unit,
    onToggleWatch: () -> Unit = {},
    onTogglePin: (WatchedItemEntity) -> Unit = {},
    onToggleMute: (WatchedItemEntity) -> Unit = {},
    onRemove: (String) -> Unit = {},
    onRerunWorkflow: (WorkflowRunEntity) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    topicFeed: List<DiscoverCacheEntity> = emptyList(),
    watchedIds: Set<String> = emptySet(),
    releaseNotes: List<ReleaseNoteEntity> = emptyList(),
    onOpenFeedRepo: (DiscoverCacheEntity) -> Unit = {},
    onToggleFeedWatch: (DiscoverCacheEntity) -> Unit = {},
    jobsState: WorkflowJobsUiState = WorkflowJobsUiState.Idle,
    onLoadJobs: (WorkflowRunEntity) -> Unit = {},
    onClearJobs: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedRun by remember { mutableStateOf<WorkflowRunEntity?>(null) }

    LaunchedEffect(selectedRun?.runId) {
        val run = selectedRun
        if (run != null) onLoadJobs(run) else onClearJobs()
    }

    val isWatched = item != null
    val effectiveItem: WatchedItemEntity? = item ?: discoverItem?.let { disc ->
        WatchedItemEntity(
            id = disc.id,
            sourceType = disc.sourceType,
            fullName = disc.fullName,
            description = disc.description,
            ownerOrScope = disc.ownerOrScope,
            languageOrKeywords = disc.languageOrKeywords,
            starsOrDownloads = disc.starsOrDownloads,
            weeklyDownloadTrendJson = "[]",
            latestVersion = disc.latestVersion,
            latestReleaseSummary = "",
            ciStatus = CiStatus.UNKNOWN.name,
            openIssuesCount = 0,
            defaultBranch = "main",
            isPinned = false,
            notificationsEnabled = false,
            lastSyncedAt = disc.cachedAt,
            htmlUrl = disc.htmlUrl
        )
    }

    if (effectiveItem == null) {
        EmptyStatePanel(
            icon = Icons.Outlined.Explore,
            title = "Repository not loaded",
            subtitle = "This item is not present in local cache. Reconnect to refresh.",
            actionLabel = "Retry",
            onAction = onRefresh,
            modifier = modifier.fillMaxSize()
        )
        return
    }

    val isNpm = effectiveItem.sourceType == SourceType.NPM.name
    val isTopic = effectiveItem.sourceType == SourceType.TOPIC.name
    val trendValues = remember(effectiveItem.weeklyDownloadTrendJson) {
        TimeFormatting.decodeTrend(effectiveItem.weeklyDownloadTrendJson)
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Main Overview Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("repo_view_header_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SourcePill(sourceType = effectiveItem.sourceType)
                            if (!isNpm && !isTopic && isWatched) {
                                CiStatusBadge(ciStatus = effectiveItem.ciStatus)
                            } else if (!isWatched) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "Discovered",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = if (effectiveItem.lastSyncedAt > 0) {
                                    "Synced ${TimeFormatting.relativeTime(effectiveItem.lastSyncedAt)}"
                                } else "Public Repository",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = if (isTopic) "#${effectiveItem.fullName}" else effectiveItem.fullName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (effectiveItem.description.isNotBlank()) {
                            Text(
                                text = effectiveItem.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Metrics 3-box Grid
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DetailMetricBox(
                                icon = if (isNpm) Icons.Outlined.Download else Icons.Outlined.StarOutline,
                                label = when {
                                    isNpm -> "Weekly DL"
                                    isTopic -> "Repos"
                                    else -> "Stars"
                                },
                                value = TimeFormatting.formatCompactCount(effectiveItem.starsOrDownloads),
                                modifier = Modifier.weight(1f)
                            )
                            DetailMetricBox(
                                icon = if (isNpm) Icons.Outlined.Code else Icons.Outlined.BugReport,
                                label = when {
                                    isNpm -> "Scope"
                                    isTopic -> "Topic"
                                    else -> "Issues"
                                },
                                value = when {
                                    isNpm -> effectiveItem.ownerOrScope.ifBlank { "global" }
                                    isTopic -> "#${effectiveItem.fullName}"
                                    else -> effectiveItem.openIssuesCount.toString()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            DetailMetricBox(
                                icon = Icons.Outlined.Refresh,
                                label = if (isTopic) "Latest" else "Version",
                                value = effectiveItem.latestVersion.ifBlank { "Latest" }.take(10),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // PRIMARY ACTION: Prominent Button to open in external app
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(effectiveItem.htmlUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("open_external_app_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isNpm -> "Open in npm (External App)"
                                    isTopic -> "Open topic on GitHub"
                                    else -> "Open in GitHub (External App)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Watchlist Management Actions
                        if (isWatched) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onTogglePin(item!!) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_pin_button")
                                ) {
                                    Icon(
                                        imageVector = if (item.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (item.isPinned) "Pinned" else "Pin")
                                }
                                OutlinedButton(
                                    onClick = { onToggleMute(item!!) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_alerts_button")
                                ) {
                                    Icon(
                                        imageVector = if (item.notificationsEnabled) Icons.Outlined.NotificationsActive
                                        else Icons.Outlined.NotificationsOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (item.notificationsEnabled) "Alerts" else "Muted")
                                }
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, effectiveItem.fullName)
                                                putExtra(Intent.EXTRA_TEXT, "${effectiveItem.fullName}: ${effectiveItem.htmlUrl}")
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Share repository"))
                                        }
                                    },
                                    modifier = Modifier.testTag("share_repo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = "Share repository link",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { onRemove(effectiveItem.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_remove_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Remove from Watchlist", color = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onToggleWatch,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_watch_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add to Watchlist")
                                }
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, effectiveItem.fullName)
                                                putExtra(Intent.EXTRA_TEXT, "${effectiveItem.fullName}: ${effectiveItem.htmlUrl}")
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Share repository"))
                                        }
                                    },
                                    modifier = Modifier.testTag("share_repo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = "Share repository link",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // npm Topic Tags & Keywords
            if (isNpm && effectiveItem.languageOrKeywords.isNotBlank() && effectiveItem.languageOrKeywords != "JS" && effectiveItem.languageOrKeywords != "JavaScript") {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("npm_keywords_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Package Topics & Tags",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                effectiveItem.languageOrKeywords.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { tag ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // npm Installation Command & Cache Status
            if (isNpm) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("npm_install_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Installation & Offline Cache",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("npm_install_command")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Outlined.Code,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "npm i ${effectiveItem.fullName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Text(
                                text = "Stored locally in SQLite Room cache · Available offline anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // npm Download Trend Chart
            if (isNpm && trendValues.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "7-Day Download Velocity",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            SparklineChart(
                                values = trendValues,
                                lineColor = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            if (isTopic) {
                item {
                    Text(
                        text = "Recently updated in #${effectiveItem.fullName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (topicFeed.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No topic repositories cached yet. Pull to refresh to load the latest feed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(topicFeed, key = { it.id }) { feedItem ->
                        val repoWatchId = "gh:${feedItem.fullName}"
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenFeedRepo(feedItem) }
                                .testTag("topic_feed_${feedItem.fullName}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = feedItem.fullName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = feedItem.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${feedItem.languageOrKeywords} · ${TimeFormatting.formatCompactCount(feedItem.starsOrDownloads)} ★",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(onClick = { onToggleFeedWatch(feedItem) }) {
                                        Text(if (watchedIds.contains(repoWatchId)) "Watching" else "Watch")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Cached GitHub release notes, with the latest summary as fallback
            if (!isNpm && !isTopic && releaseNotes.isNotEmpty()) {
                item {
                    Text(
                        text = "Release notes",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(releaseNotes.take(5), key = { it.id }) { note ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("release_note_${note.version}")
                            .clickable {
                                if (note.htmlUrl.isNotBlank()) {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(note.htmlUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    }
                                }
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = note.title.ifBlank { note.version },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = buildString {
                                    append(note.version)
                                    if (note.publishedAt > 0L) {
                                        append(" · ")
                                        append(TimeFormatting.relativeTime(note.publishedAt))
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (note.bodyMarkdown.isNotBlank()) {
                                Text(
                                    text = note.bodyMarkdown.lineSequence()
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                        .take(6)
                                        .joinToString("\n")
                                        .take(480),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else if (!isTopic && effectiveItem.latestReleaseSummary.isNotBlank()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Latest Release (${effectiveItem.latestVersion})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = effectiveItem.latestReleaseSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // GitHub Actions CI Runs
            if (!isNpm && !isTopic) {
                item {
                    Text(
                        text = "Recent GitHub Actions Runs",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (!isWatched) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Add to your watchlist to monitor live GitHub Actions workflows, failure alerts, and release updates offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (runs.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No recent workflow runs cached for this repository. Tap refresh to query GitHub Actions.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(runs, key = { it.runId }) { run ->
                        WorkflowRunCard(run = run, onClick = { selectedRun = run })
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    selectedRun?.let { run ->
        WorkflowRunDetailSheet(
            run = run,
            hasToken = hasToken,
            isRerunning = rerunningRunId == run.runId,
            jobsState = jobsState,
            onDismiss = { selectedRun = null },
            onRerun = { onRerunWorkflow(run) },
            onOpenSettings = {
                selectedRun = null
                onOpenSettings()
            },
            onOpenRepo = { selectedRun = null }
        )
    }
}

@Composable
private fun DetailMetricBox(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
