package dev.involvex.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.involvex.R
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.PendingWatchEntity
import dev.involvex.data.local.SavedFilterEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.data.repository.StarterStack
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.ui.components.CiStatusBadge
import dev.involvex.ui.components.EmptyStatePanel
import dev.involvex.ui.components.SourcePill
import dev.involvex.ui.components.StatusBanner
import dev.involvex.ui.viewmodel.WatchCiFilter
import dev.involvex.ui.viewmodel.WatchSortOrder
import dev.involvex.ui.viewmodel.WatchSourceFilter
import dev.involvex.ui.viewmodel.WatchlistUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(
    state: WatchlistUiState,
    pendingWatches: List<PendingWatchEntity>,
    starterStacks: List<StarterStack>,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSourceFilterChange: (WatchSourceFilter) -> Unit,
    onCiFilterChange: (WatchCiFilter) -> Unit,
    onSortChange: (WatchSortOrder) -> Unit,
    onApplySavedFilter: (SavedFilterEntity) -> Unit,
    onSaveFilter: (String) -> Unit,
    onDeleteSavedFilter: (Long) -> Unit,
    onAddClick: () -> Unit,
    onStarterStackClick: (StarterStack) -> Unit,
    onItemClick: (String) -> Unit,
    onTogglePin: (WatchedItemEntity) -> Unit,
    onToggleMute: (WatchedItemEntity) -> Unit,
    onRemovePending: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveFilterDialog by remember { mutableStateOf(false) }

    val passingCount = remember(state.items) { state.items.count { it.ciStatus == CiStatus.PASSING.name } }
    val failingCount = remember(state.items) { state.items.count { it.ciStatus == CiStatus.FAILING.name } }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StatusBanner(
                    isOnline = state.isOnline,
                    lastSyncEpochMs = state.preferences.lastGlobalSyncAt,
                    rateLimitRemaining = state.preferences.rateLimit.remaining,
                    rateLimitLimit = state.preferences.rateLimit.limit,
                    hasToken = state.preferences.hasToken,
                    onOpenSettings = onOpenSettings
                )
            }

            if (pendingWatches.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pending_offline_queue_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.watchlist_queued_offline, pendingWatches.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold
                            )
                            pendingWatches.forEach { pending ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SourcePill(sourceType = pending.sourceType)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = pending.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = { onRemovePending(pending.id) },
                                        modifier = Modifier.testTag("remove_pending_${pending.displayName}")
                                    ) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = stringResource(
                                                R.string.watchlist_remove_queued,
                                                pending.displayName
                                            ),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.items.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryStatPill(
                            label = stringResource(R.string.watchlist_stat_watched),
                            value = state.items.size.toString(),
                            accent = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatPill(
                            label = stringResource(R.string.watchlist_stat_passing),
                            value = passingCount.toString(),
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatPill(
                            label = stringResource(R.string.watchlist_stat_failing),
                            value = failingCount.toString(),
                            accent = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(stringResource(R.string.watchlist_filter_placeholder)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotBlank()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.watchlist_clear_filter)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watchlist_search_input")
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WatchSourceFilter.entries.forEach { src ->
                            FilterChip(
                                selected = state.sourceFilter == src,
                                onClick = { onSourceFilterChange(src) },
                                label = { Text(watchSourceLabel(src)) },
                                modifier = Modifier.testTag("filter_source_${src.name.lowercase()}")
                            )
                        }
                        WatchCiFilter.entries.filter { it != WatchCiFilter.ALL }.forEach { ci ->
                            FilterChip(
                                selected = state.ciFilter == ci,
                                onClick = {
                                    onCiFilterChange(if (state.ciFilter == ci) WatchCiFilter.ALL else ci)
                                },
                                label = { Text(watchCiLabel(ci)) },
                                modifier = Modifier.testTag("filter_ci_${ci.name.lowercase()}")
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = when (state.sortOrder) {
                                    WatchSortOrder.PINNED_UPDATED -> WatchSortOrder.STARS_DOWNLOADS
                                    WatchSortOrder.STARS_DOWNLOADS -> WatchSortOrder.NAME
                                    WatchSortOrder.NAME -> WatchSortOrder.PINNED_UPDATED
                                }
                                onSortChange(next)
                            },
                            modifier = Modifier.testTag("watchlist_sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FilterList,
                                contentDescription = stringResource(
                                    R.string.watchlist_sort_by,
                                    watchSortLabel(state.sortOrder)
                                )
                            )
                        }
                        IconButton(
                            onClick = { showSaveFilterDialog = true },
                            modifier = Modifier.testTag("watchlist_save_filter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BookmarkAdd,
                                contentDescription = stringResource(R.string.watchlist_save_filter)
                            )
                        }
                    }
                }

                item {
                    AnimatedVisibility(visible = state.savedFilters.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.watchlist_saved),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            state.savedFilters.forEach { preset ->
                                InputChip(
                                    selected = false,
                                    onClick = { onApplySavedFilter(preset) },
                                    label = { Text(preset.label) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = stringResource(
                                                R.string.watchlist_delete_preset,
                                                preset.label
                                            ),
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onDeleteSavedFilter(preset.id) }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (state.items.isEmpty()) {
                item {
                    WelcomeStarterSection(
                        starterStacks = starterStacks,
                        isOnline = state.isOnline,
                        onAddClick = onAddClick,
                        onStackClick = onStarterStackClick
                    )
                }
            } else if (state.filteredItems.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Search,
                        title = stringResource(R.string.watchlist_no_matching_title),
                        subtitle = stringResource(R.string.watchlist_no_matching_subtitle),
                        actionLabel = stringResource(R.string.common_reset_filters),
                        onAction = {
                            onQueryChange("")
                            onSourceFilterChange(WatchSourceFilter.ALL)
                            onCiFilterChange(WatchCiFilter.ALL)
                        }
                    )
                }
            } else {
                items(state.filteredItems, key = { it.id }) { item ->
                    WatchedItemCard(
                        item = item,
                        onClick = { onItemClick(item.id) },
                        onTogglePin = { onTogglePin(item) },
                        onToggleMute = { onToggleMute(item) }
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }
    }

    if (showSaveFilterDialog) {
        SaveFilterDialog(
            onDismiss = { showSaveFilterDialog = false },
            onSave = { label ->
                onSaveFilter(label)
                showSaveFilterDialog = false
            }
        )
    }
}

@Composable
private fun SummaryStatPill(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WatchedItemCard(
    item: WatchedItemEntity,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit
) {
    val isNpm = item.sourceType == SourceType.NPM.name
    val isTopic = item.sourceType == SourceType.TOPIC.name
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("watched_card_${item.fullName}")
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (item.ciStatus == CiStatus.FAILING.name) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SourcePill(sourceType = item.sourceType)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.fullName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.testTag("pin_button_${item.fullName}")
                ) {
                    Icon(
                        imageVector = if (item.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = stringResource(
                            if (item.isPinned) R.string.watchlist_unpin else R.string.watchlist_pin
                        ),
                        tint = if (item.isPinned) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isNpm && !isTopic) {
                    CiStatusBadge(ciStatus = item.ciStatus)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (isTopic) "#${item.fullName}" else item.latestVersion.take(14),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isNpm) Icons.Outlined.Download else Icons.Outlined.StarOutline,
                        contentDescription = when {
                            isNpm -> stringResource(R.string.watchlist_weekly_downloads)
                            isTopic -> stringResource(R.string.watchlist_repositories)
                            else -> stringResource(R.string.watchlist_stars)
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isTopic) {
                            stringResource(
                                R.string.watchlist_repos_count,
                                TimeFormatting.formatCompactCount(item.starsOrDownloads)
                            )
                        } else {
                            TimeFormatting.formatCompactCount(item.starsOrDownloads)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = TimeFormatting.relativeTime(item.lastSyncedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier.testTag("mute_button_${item.fullName}")
                ) {
                    Icon(
                        imageVector = if (item.notificationsEnabled) Icons.Outlined.NotificationsActive
                        else Icons.Outlined.NotificationsOff,
                        contentDescription = stringResource(
                            if (item.notificationsEnabled) R.string.watchlist_mute else R.string.watchlist_unmute
                        ),
                        tint = if (item.notificationsEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeStarterSection(
    starterStacks: List<StarterStack>,
    isOnline: Boolean,
    onAddClick: () -> Unit,
    onStackClick: (StarterStack) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.watchlist_welcome_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.watchlist_welcome_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAddClick,
                    modifier = Modifier.testTag("empty_add_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.watchlist_add_cta))
                }
            }
        }

        Text(
            text = stringResource(R.string.watchlist_quick_start),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        starterStacks.forEach { stack ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("starter_stack_${stack.id}")
                    .clickable(enabled = isOnline) { onStackClick(stack) },
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = starterTitle(stack),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = starterSubtitle(stack),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { onStackClick(stack) },
                        enabled = isOnline
                    ) {
                        Text(stringResource(R.string.common_load))
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(64.dp))
    }
}

@Composable
private fun SaveFilterDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var label by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.watchlist_save_filter_title)) },
        text = {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.watchlist_preset_name)) },
                placeholder = { Text(stringResource(R.string.watchlist_preset_placeholder)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_filter_input")
            )
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label) },
                enabled = label.isNotBlank()
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    )
}

@Composable
private fun watchSourceLabel(filter: WatchSourceFilter): String = stringResource(
    when (filter) {
        WatchSourceFilter.ALL -> R.string.common_all
        WatchSourceFilter.GITHUB -> R.string.common_github
        WatchSourceFilter.NPM -> R.string.common_npm
        WatchSourceFilter.TOPIC -> R.string.watchlist_filter_topics
    }
)

@Composable
private fun watchCiLabel(filter: WatchCiFilter): String = stringResource(
    when (filter) {
        WatchCiFilter.ALL -> R.string.watchlist_filter_any
        WatchCiFilter.FAILING -> R.string.watchlist_filter_failing_ci
        WatchCiFilter.PASSING -> R.string.watchlist_stat_passing
        WatchCiFilter.RUNNING -> R.string.watchlist_filter_active
        WatchCiFilter.PINNED -> R.string.watchlist_filter_pinned
    }
)

@Composable
private fun watchSortLabel(order: WatchSortOrder): String = stringResource(
    when (order) {
        WatchSortOrder.PINNED_UPDATED -> R.string.watchlist_sort_recent
        WatchSortOrder.STARS_DOWNLOADS -> R.string.watchlist_sort_popular
        WatchSortOrder.NAME -> R.string.watchlist_sort_name
    }
)

@Composable
private fun starterTitle(stack: StarterStack): String = when (stack.id) {
    "android_kotlin" -> stringResource(R.string.starter_android_kotlin_title)
    "web_ts" -> stringResource(R.string.starter_web_ts_title)
    "devops_cli" -> stringResource(R.string.starter_devops_cli_title)
    else -> stack.title
}

@Composable
private fun starterSubtitle(stack: StarterStack): String = when (stack.id) {
    "android_kotlin" -> stringResource(R.string.starter_android_kotlin_subtitle)
    "web_ts" -> stringResource(R.string.starter_web_ts_subtitle)
    "devops_cli" -> stringResource(R.string.starter_devops_cli_subtitle)
    else -> stack.subtitle
}
