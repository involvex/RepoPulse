package dev.involvex.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.remote.StarListSummary
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.ui.components.EmptyStatePanel
import dev.involvex.ui.components.LoadMoreFooter
import dev.involvex.ui.components.SkeletonCard
import dev.involvex.ui.viewmodel.StarsViewMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarsScreen(
    items: List<DiscoverCacheEntity>,
    lists: List<StarListSummary>,
    viewMode: StarsViewMode,
    selectedListId: String,
    watchedIds: Set<String>,
    isLoading: Boolean,
    isLoadingMore: Boolean = false,
    hasMore: Boolean = false,
    errorMessage: String?,
    hasIdentity: Boolean,
    onViewModeChange: (StarsViewMode) -> Unit,
    onSelectList: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onItemClick: (DiscoverCacheEntity) -> Unit,
    onToggleWatch: (DiscoverCacheEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    PullToRefreshBox(
        isRefreshing = isLoading && items.isNotEmpty(),
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = viewMode == StarsViewMode.STARS,
                        onClick = { onViewModeChange(StarsViewMode.STARS) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("stars_mode_all")
                    ) { Text("All stars") }
                    SegmentedButton(
                        selected = viewMode == StarsViewMode.LISTS,
                        onClick = { onViewModeChange(StarsViewMode.LISTS) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("stars_mode_lists")
                    ) { Text("Lists") }
                }
            }

            if (viewMode == StarsViewMode.LISTS) {
                item {
                    if (lists.isEmpty()) {
                        Text(
                            text = "No star lists found for this account yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            lists.forEach { list ->
                                FilterChip(
                                    selected = selectedListId == list.id,
                                    onClick = { onSelectList(list.id) },
                                    label = { Text("${list.name} (${list.itemCount})") },
                                    modifier = Modifier.testTag("star_list_${list.slug.ifBlank { list.id }}")
                                )
                            }
                        }
                    }
                }
            }

            if (!hasIdentity) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.StarOutline,
                        title = "Connect GitHub stars",
                        subtitle = "Add a GitHub username or personal access token in Settings to load starred repositories and lists.",
                        actionLabel = "Open Settings",
                        onAction = onOpenSettings
                    )
                }
            } else if (!errorMessage.isNullOrBlank() && items.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.StarOutline,
                        title = "Could not load stars",
                        subtitle = errorMessage,
                        actionLabel = "Retry",
                        onAction = onRefresh
                    )
                }
            } else if (isLoading && items.isEmpty()) {
                items(4) { SkeletonCard() }
            } else if (items.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.StarOutline,
                        title = if (viewMode == StarsViewMode.LISTS) "No repositories in this list" else "No starred repositories",
                        subtitle = "Star repositories on GitHub, then pull to refresh this feed.",
                        actionLabel = "Refresh",
                        onAction = onRefresh
                    )
                }
            } else {
                item {
                    Text(
                        text = "${items.size} recently updated ${if (viewMode == StarsViewMode.LISTS) "list" else "starred"} repositories",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(items, key = { it.id }) { item ->
                    StarredNewsCard(
                        item = item,
                        isWatched = watchedIds.contains("gh:${item.fullName}"),
                        onClick = { onItemClick(item) },
                        onToggleWatch = { onToggleWatch(item) }
                    )
                }
                item {
                    LoadMoreFooter(
                        hasMore = hasMore,
                        isLoading = isLoadingMore,
                        onLoadMore = onLoadMore,
                        testTag = "stars_load_more"
                    )
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }
}

@Composable
private fun StarredNewsCard(
    item: DiscoverCacheEntity,
    isWatched: Boolean,
    onClick: () -> Unit,
    onToggleWatch: () -> Unit
) {
    val pushedMs = TimeFormatting.parseIsoToEpochMs(item.pushedAt)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stars_card_${item.fullName}")
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = item.fullName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(item.languageOrKeywords)
                    append(" · ")
                    append(TimeFormatting.formatCompactCount(item.starsOrDownloads))
                    append(" ★")
                    if (pushedMs > 0L) {
                        append(" · pushed ")
                        append(TimeFormatting.relativeTime(pushedMs))
                    }
                    if (item.latestReleaseTag.isNotBlank()) {
                        append(" · ")
                        append(item.latestReleaseTag)
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (isWatched) {
                    OutlinedButton(onClick = onToggleWatch, modifier = Modifier.testTag("stars_watch_${item.fullName}")) {
                        Text("Watching")
                    }
                } else {
                    Button(
                        onClick = onToggleWatch,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("stars_watch_${item.fullName}")
                    ) {
                        Text("Watch")
                    }
                }
            }
        }
    }
}
