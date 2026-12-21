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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.SourceType
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.ui.components.EmptyStatePanel
import dev.involvex.ui.components.SkeletonCard
import dev.involvex.ui.components.SourcePill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    source: SourceType,
    language: String,
    daysBack: Int,
    query: String,
    items: List<DiscoverCacheEntity>,
    watchedIds: Set<String>,
    isLoading: Boolean,
    errorMessage: String?,
    onSourceChange: (SourceType) -> Unit,
    onLanguageChange: (String) -> Unit,
    onDaysBackChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onToggleWatch: (DiscoverCacheEntity) -> Unit,
    onItemClick: (DiscoverCacheEntity) -> Unit,
    onOpenExternal: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val languages = listOf("All", "Kotlin", "TypeScript", "Rust", "Go", "Python")
    val timeframes = listOf(1 to "24h", 7 to "7d", 30 to "30d")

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
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = source == SourceType.GITHUB,
                        onClick = { onSourceChange(SourceType.GITHUB) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("discover_tab_github")
                    ) {
                        Text("GitHub Trending")
                    }
                    SegmentedButton(
                        selected = source == SourceType.NPM,
                        onClick = { onSourceChange(SourceType.NPM) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("discover_tab_npm")
                    ) {
                        Text("npm Packages")
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(
                            if (source == SourceType.GITHUB) "Search GitHub repositories…"
                            else "Search npm packages (e.g., react, zod)…"
                        )
                    },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(
                            onClick = onSearch,
                            modifier = Modifier.testTag("discover_search_button")
                        ) {
                            Icon(Icons.Outlined.Explore, contentDescription = "Run search")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discover_search_input")
                )
            }

            if (source == SourceType.GITHUB) {
                item {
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
                        languages.forEach { lang ->
                            FilterChip(
                                selected = language == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang) },
                                modifier = Modifier.testTag("discover_lang_${lang.lowercase()}")
                            )
                        }
                    }
                }
            }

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
                            OutlinedButton(onClick = onSearch) { Text("Retry") }
                        }
                    }
                }
            }

            if (isLoading && items.isEmpty()) {
                items(5) { SkeletonCard() }
            } else if (items.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Explore,
                        title = "No results yet",
                        subtitle = "Search for trending repositories or popular npm packages.",
                        actionLabel = "Refresh",
                        onAction = onSearch
                    )
                }
            } else {
                items(items, key = { it.id }) { item ->
                    DiscoverCard(
                        item = item,
                        isWatched = watchedIds.contains(item.id),
                        onClick = { onItemClick(item) },
                        onOpenExternal = { onOpenExternal(item.htmlUrl) },
                        onToggleWatch = { onToggleWatch(item) }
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
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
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
                        contentDescription = "Open ${item.fullName} in external app",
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
                modifier = Modifier.padding(end = 8.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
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
                        text = TimeFormatting.formatCompactCount(item.starsOrDownloads) +
                            if (isNpm) "/wk" else "",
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
                        text = if (isNpm) "v${item.latestVersion}" else item.languageOrKeywords.take(12),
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
                        Text("Watching")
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
                        Text("Watch")
                    }
                }
            }
        }
    }
}
