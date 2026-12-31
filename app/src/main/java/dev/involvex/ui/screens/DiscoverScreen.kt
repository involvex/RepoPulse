package dev.involvex.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.involvex.R
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.ui.components.EmptyStatePanel
import dev.involvex.ui.components.LoadMoreFooter
import dev.involvex.ui.components.SkeletonCard
import dev.involvex.ui.components.SourcePill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    source: SourceType,
    language: String,
    daysBack: Int,
    minStars: Int,
    minDownloads: Long,
    tag: String,
    sort: String,
    query: String,
    items: List<DiscoverCacheEntity>,
    watchedIds: Set<String>,
    isLoading: Boolean,
    isLoadingMore: Boolean = false,
    hasMore: Boolean = false,
    errorMessage: String?,
    isOnline: Boolean,
    onSourceChange: (SourceType) -> Unit,
    onLanguageChange: (String) -> Unit,
    onDaysBackChange: (Int) -> Unit,
    onMinStarsChange: (Int) -> Unit,
    onMinDownloadsChange: (Long) -> Unit,
    onTagChange: (String) -> Unit,
    onSortChange: (String) -> Unit,
    onResetFilters: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onLoadMore: () -> Unit = {},
    onToggleWatch: (DiscoverCacheEntity) -> Unit,
    onWatchTopic: (String) -> Unit = {},
    onItemClick: (DiscoverCacheEntity) -> Unit,
    onOpenExternal: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var customTagInput by remember { mutableStateOf("") }
    var showCustomTagDialog by remember { mutableStateOf(false) }

    val languages = listOf("All", "Kotlin", "Java", "TypeScript", "JavaScript", "Rust", "Go", "Python", "Swift", "C++", "Dart", "Shell")
    val starThresholds = listOf(
        0 to stringResource(R.string.discover_any_stars),
        100 to stringResource(R.string.discover_stars_100),
        500 to stringResource(R.string.discover_stars_500),
        1000 to stringResource(R.string.discover_stars_1000),
        5000 to stringResource(R.string.discover_stars_5000),
        10000 to stringResource(R.string.discover_stars_10000),
        50000 to stringResource(R.string.discover_stars_50000)
    )
    val downloadThresholds = listOf(
        0L to stringResource(R.string.discover_any_dl),
        1000L to stringResource(R.string.discover_dl_1000),
        10000L to stringResource(R.string.discover_dl_10000),
        50000L to stringResource(R.string.discover_dl_50000),
        100000L to stringResource(R.string.discover_dl_100000),
        500000L to stringResource(R.string.discover_dl_500000),
        1000000L to stringResource(R.string.discover_dl_1000000)
    )
    val popularTags = listOf("All", "android", "compose", "ai", "cli", "react", "typescript", "devtools", "testing", "security", "web", "cloud", "ui", "utility")
    val timeframes = listOf(
        1 to stringResource(R.string.discover_time_24h),
        7 to stringResource(R.string.discover_time_7d),
        30 to stringResource(R.string.discover_time_30d),
        0 to stringResource(R.string.discover_all_time)
    )

    val activeFilterCount = remember(language, minStars, minDownloads, tag, daysBack, source) {
        var count = 0
        if (source == SourceType.GITHUB) {
            if (language != "All") count++
            if (minStars > 0) count++
            if (daysBack != 7) count++
        } else {
            if (minDownloads > 0L) count++
        }
        if (tag != "All" && tag.isNotBlank()) count++
        count
    }

    PullToRefreshBox(
        isRefreshing = isLoading && items.isNotEmpty(),
        onRefresh = onSearch,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Offline Warning Banner
            if (!isOnline) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discover_offline_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WifiOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.discover_offline_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Source Selector Tabs
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = source == SourceType.GITHUB,
                        onClick = { onSourceChange(SourceType.GITHUB) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("discover_tab_github")
                    ) {
                        Text(stringResource(R.string.discover_tab_github))
                    }
                    SegmentedButton(
                        selected = source == SourceType.NPM,
                        onClick = { onSourceChange(SourceType.NPM) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("discover_tab_npm")
                    ) {
                        Text(stringResource(R.string.discover_tab_npm))
                    }
                }
            }

            // Search Bar with Filter Toggle
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = {
                            Text(
                                stringResource(
                                    if (source == SourceType.GITHUB) R.string.discover_search_github
                                    else R.string.discover_search_npm
                                )
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotBlank()) {
                                IconButton(onClick = { onQueryChange(""); onSearch() }) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.discover_clear_search)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("discover_search_input")
                    )

                    // Filter toggle button
                    IconButton(
                        onClick = { showAdvancedFilters = !showAdvancedFilters },
                        modifier = Modifier.testTag("toggle_filters_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (activeFilterCount > 0) {
                                    Badge { Text(activeFilterCount.toString()) }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (showAdvancedFilters) Icons.Outlined.Tune else Icons.Outlined.FilterList,
                                contentDescription = stringResource(R.string.discover_toggle_filters),
                                tint = if (activeFilterCount > 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Run Search button
                    Button(
                        onClick = onSearch,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("discover_search_button")
                    ) {
                        Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.common_search))
                    }
                }
            }

            // Quick Topic/Tag Chips Row (Always visible for fast exploration)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tag,
                        contentDescription = stringResource(R.string.discover_tags),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    popularTags.forEach { t ->
                        val isSelected = tag.equals(t, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onTagChange(if (isSelected && t != "All") "All" else t)
                            },
                            label = {
                                Text(
                                    if (t == "All") stringResource(R.string.discover_all_topics) else "#$t"
                                )
                            },
                            modifier = Modifier.testTag("discover_tag_${t.lowercase()}")
                        )
                    }
                }
            }

            if (source == SourceType.GITHUB && tag != "All" && tag.isNotBlank()) {
                item {
                    OutlinedButton(
                        onClick = { onWatchTopic(tag) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discover_watch_topic")
                    ) {
                        Icon(Icons.Outlined.Tag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.discover_watch_topic, tag))
                    }
                }
            }

            // Advanced Filter Drawer (Expandable)
            item {
                AnimatedVisibility(
                    visible = showAdvancedFilters,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("advanced_filters_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.discover_advanced_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                if (activeFilterCount > 0) {
                                    TextButton(
                                        onClick = onResetFilters,
                                        modifier = Modifier.testTag("reset_filters_button")
                                    ) {
                                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.common_reset))
                                    }
                                }
                            }

                            // 1. Language Filter (for GitHub)
                            if (source == SourceType.GITHUB) {
                                Text(
                                    text = stringResource(R.string.discover_language),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    languages.forEach { lang ->
                                        FilterChip(
                                            selected = language.equals(lang, ignoreCase = true),
                                            onClick = { onLanguageChange(lang) },
                                            label = {
                                                Text(
                                                    if (lang == "All") stringResource(R.string.common_all) else lang
                                                )
                                            },
                                            modifier = Modifier.testTag("discover_lang_${lang.lowercase()}")
                                        )
                                    }
                                }
                            }

                            // 2. Stars Filter (GitHub) or Weekly Downloads (npm)
                            if (source == SourceType.GITHUB) {
                                Text(
                                    text = stringResource(R.string.discover_min_stars),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    starThresholds.forEach { (threshold, label) ->
                                        FilterChip(
                                            selected = minStars == threshold,
                                            onClick = { onMinStarsChange(threshold) },
                                            label = { Text(label) },
                                            leadingIcon = if (threshold > 0) {
                                                { Icon(Icons.Outlined.Star, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                            } else null,
                                            modifier = Modifier.testTag("discover_stars_$threshold")
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.discover_min_downloads),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    downloadThresholds.forEach { (threshold, label) ->
                                        FilterChip(
                                            selected = minDownloads == threshold,
                                            onClick = { onMinDownloadsChange(threshold) },
                                            label = { Text(label) },
                                            leadingIcon = if (threshold > 0) {
                                                { Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                            } else null,
                                            modifier = Modifier.testTag("discover_dl_$threshold")
                                        )
                                    }
                                }
                            }

                            // 3. Timeframe (GitHub trending)
                            if (source == SourceType.GITHUB) {
                                Text(
                                    text = stringResource(R.string.discover_timeframe),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    timeframes.forEach { (days, label) ->
                                        FilterChip(
                                            selected = daysBack == days,
                                            onClick = { onDaysBackChange(days) },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("discover_days_$days")
                                        )
                                    }
                                }
                            }

                            // 4. Sort Order
                            Text(
                                text = stringResource(R.string.discover_sort_order),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = sort == "stars" || sort == "downloads",
                                    onClick = { onSortChange(if (source == SourceType.GITHUB) "stars" else "downloads") },
                                    label = {
                                        Text(
                                            stringResource(
                                                if (source == SourceType.GITHUB) R.string.discover_most_stars
                                                else R.string.discover_most_downloads
                                            )
                                        )
                                    },
                                    modifier = Modifier.testTag("discover_sort_popular")
                                )
                                if (source == SourceType.GITHUB) {
                                    FilterChip(
                                        selected = sort == "updated",
                                        onClick = { onSortChange("updated") },
                                        label = { Text(stringResource(R.string.discover_recently_updated)) },
                                        modifier = Modifier.testTag("discover_sort_updated")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Error Banner with Retry
            if (!errorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(onClick = onSearch) { Text(stringResource(R.string.action_retry)) }
                        }
                    }
                }
            }

            // Results List / Skeleton / Empty state
            if (isLoading && items.isEmpty()) {
                items(5) { SkeletonCard() }
            } else if (items.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Explore,
                        title = stringResource(R.string.discover_empty_title),
                        subtitle = stringResource(
                            if (!isOnline) R.string.discover_empty_offline else R.string.discover_empty_online
                        ),
                        actionLabel = stringResource(R.string.discover_reset_refresh),
                        onAction = {
                            onResetFilters()
                            onSearch()
                        }
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                if (source == SourceType.GITHUB) R.string.discover_count_repos
                                else R.string.discover_count_packages,
                                items.size
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(
                                if (isOnline) R.string.discover_live_registry else R.string.discover_offline_cache
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                items(items, key = { it.id }) { item ->
                    DiscoverCard(
                        item = item,
                        isWatched = watchedIds.contains(item.id),
                        onClick = { onItemClick(item) },
                        onOpenExternal = { onOpenExternal(item.htmlUrl) },
                        onToggleWatch = { onToggleWatch(item) }
                    )
                }
                item {
                    LoadMoreFooter(
                        hasMore = hasMore && isOnline,
                        isLoading = isLoadingMore,
                        onLoadMore = onLoadMore,
                        testTag = "discover_load_more"
                    )
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }
}

@Composable
private fun DiscoverCard(
    item: DiscoverCacheEntity,
    isWatched: Boolean,
    onClick: () -> Unit,
    onOpenExternal: () -> Unit,
    onToggleWatch: () -> Unit
) {
    val isNpm = item.sourceType == SourceType.NPM.name
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("discover_card_${item.fullName}")
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    onClick = onOpenExternal,
                    modifier = Modifier.testTag("open_external_${item.fullName}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = stringResource(R.string.discover_open_external, item.fullName),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                modifier = Modifier.padding(end = 6.dp)
            )

            // Tags / Keywords Preview Chips
            if (item.languageOrKeywords.isNotBlank() && item.languageOrKeywords != "Code" && item.languageOrKeywords != "JS") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.languageOrKeywords.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(3).forEach { kw ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "#$kw",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isNpm) Icons.Outlined.Download else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isNpm) {
                            stringResource(
                                R.string.discover_downloads_week,
                                TimeFormatting.formatCompactCount(item.starsOrDownloads)
                            )
                        } else {
                            TimeFormatting.formatCompactCount(item.starsOrDownloads)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (isNpm) "v${item.latestVersion}" else item.latestVersion.take(12),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isWatched) {
                    OutlinedButton(
                        onClick = onToggleWatch,
                        modifier = Modifier.testTag("watch_toggle_${item.fullName}")
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.common_watching))
                    }
                } else {
                    Button(
                        onClick = onToggleWatch,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("watch_toggle_${item.fullName}")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.common_watch))
                    }
                }
            }
        }
    }
}
