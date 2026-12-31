package dev.involvex.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.involvex.data.local.AlertEventEntity
import dev.involvex.data.local.AppPreferences
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.ThemeMode
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    watchedItems: List<WatchedItemEntity>,
    trendingNpm: List<DiscoverCacheEntity>,
    recentAlerts: List<AlertEventEntity>,
    hasNotificationPermission: Boolean,
    syncWorkStatus: String,
    isVerifyingToken: Boolean,
    tokenFeedback: String?,
    cacheSizeLabel: String,
    exportJson: String?,
    onSaveToken: (String) -> Unit,
    onClearToken: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onPollIntervalChange: (Int) -> Unit,
    onRunSyncNow: () -> Unit,
    onNotifyCiFailuresChange: (Boolean) -> Unit,
    onNotifyCiRecoveriesChange: (Boolean) -> Unit,
    onNotifyNewReleasesChange: (Boolean) -> Unit,
    onShowCiTabChange: (Boolean) -> Unit,
    onGithubUsernameSave: (String) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onClearCache: () -> Unit,
    onExportWatchlist: () -> Unit,
    onDismissExport: () -> Unit,
    onImportWatchlist: (String) -> Unit,
    onSaveBackupUri: (Uri) -> Unit = {},
    onImportBackupUri: (Uri) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tokenInput by remember { mutableStateOf("") }
    var usernameInput by remember(preferences.githubUsername) { mutableStateOf(preferences.githubUsername) }
    var showImportDialog by remember { mutableStateOf(false) }
    val saveBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onSaveBackupUri(uri)
    }
    val loadBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackupUri(uri)
    }

    val intervals = listOf(15 to "15m", 30 to "30m", 60 to "1h", 240 to "4h", 0 to "Off")
    val passingCount = remember(watchedItems) { watchedItems.count { it.ciStatus == CiStatus.PASSING.name } }
    val failingCount = remember(watchedItems) { watchedItems.count { it.ciStatus == CiStatus.FAILING.name } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // GitHub Token & Rate Limit Card
        item {
            SettingsCard(
                icon = Icons.Outlined.Key,
                title = "GitHub Token & Rate Limit"
            ) {
                Text(
                    text = if (preferences.hasToken) {
                        "Connected as @${preferences.tokenUsername} (AES/GCM encrypted in Android Keystore)."
                    } else {
                        "Optional. Public APIs work without a token (60 req/hr). Add a PAT for private repos, 5,000 req/hr, and workflow re-runs."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val limit = preferences.rateLimit.limit.coerceAtLeast(1)
                val remaining = preferences.rateLimit.remaining.coerceIn(0, limit)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "API Quota",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$remaining / $limit remaining",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (remaining < 15) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { remaining.toFloat() / limit.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Personal Access Token") },
                    placeholder = { Text("ghp_… or github_pat_…", fontFamily = JetBrainsMonoFontFamily) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_token_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveToken(tokenInput)
                            tokenInput = ""
                        },
                        enabled = !isVerifyingToken && tokenInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_verify_token_button")
                    ) {
                        if (isVerifyingToken) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Verify & Save")
                    }
                    if (preferences.hasToken) {
                        OutlinedButton(
                            onClick = onClearToken,
                            modifier = Modifier.testTag("settings_clear_token_button")
                        ) {
                            Text("Clear")
                        }
                    }
                }

                if (!tokenFeedback.isNullOrBlank()) {
                    Text(
                        text = tokenFeedback,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    label = { Text("GitHub username") },
                    placeholder = { Text("involvex") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_github_username")
                )
                OutlinedButton(
                    onClick = { onGithubUsernameSave(usernameInput) },
                    enabled = usernameInput.isNotBlank(),
                    modifier = Modifier.testTag("settings_save_username")
                ) {
                    Text("Save username for public stars")
                }
            }
        }

        // Background Sync & Notifications Card
        item {
            SettingsCard(
                icon = Icons.Outlined.NotificationsActive,
                title = "Background Checks & Alerts"
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Allow notifications to receive local CI failure and release alerts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.testTag("settings_allow_notifications")
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }

                Text(
                    text = "Polling interval (WorkManager)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    intervals.forEach { (mins, label) ->
                        FilterChip(
                            selected = preferences.pollIntervalMinutes == mins,
                            onClick = { onPollIntervalChange(mins) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("poll_interval_$mins")
                        )
                    }
                }

                SwitchRow(
                    label = "CI workflow failures",
                    checked = preferences.notifyCiFailures,
                    onCheckedChange = onNotifyCiFailuresChange
                )
                SwitchRow(
                    label = "CI recoveries (fail → pass)",
                    checked = preferences.notifyCiRecoveries,
                    onCheckedChange = onNotifyCiRecoveriesChange
                )
                SwitchRow(
                    label = "New releases & npm tags",
                    checked = preferences.notifyNewReleases,
                    onCheckedChange = onNotifyNewReleasesChange
                )
                SwitchRow(
                    label = "Show CI tab",
                    checked = preferences.showCiTab,
                    onCheckedChange = onShowCiTabChange
                )
                Text(
                    text = if (preferences.showCiTab) {
                        "CI dashboard is the third tab. Turn this off to show starred-repo news instead."
                    } else {
                        "Stars news replaces the CI tab. Toggle All stars or Lists on that screen."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Status: $syncWorkStatus",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onRunSyncNow,
                        modifier = Modifier.testTag("settings_check_releases_now")
                    ) {
                        Text("Check Releases Now")
                    }
                }
            }
        }

        // Theme Card
        item {
            SettingsCard(
                icon = Icons.Outlined.Widgets,
                title = "Appearance & Quick-Glance Widgets"
            ) {
                Text(
                    text = "Theme mode",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.OLED_DARK to "OLED Dark",
                        ThemeMode.SYSTEM to "System",
                        ThemeMode.DYNAMIC to "Dynamic"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                Text(
                    text = "Home-screen widget preview (long-press launcher → Widgets → RepoPulse)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Compact Pulse Widget Preview
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "CI Pulse 2×2",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "$passingCount pass",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "$failingCount fail",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    // Stack Widget Preview
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1.25f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Watchlist 4×2",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            val previewItems = watchedItems.take(2)
                            if (previewItems.isEmpty()) {
                                Text(
                                    text = "No watched items",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                previewItems.forEach { it ->
                                    Text(
                                        text = "● ${it.fullName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Daily Trending npm Widget Preview
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Trending npm 4×2",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            val previewPkgs = trendingNpm.take(2)
                            if (previewPkgs.isEmpty()) {
                                Text(
                                    text = "Cache warms on sync",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                previewPkgs.forEach { pkg ->
                                    Text(
                                        text = "◆ ${pkg.fullName} · ${TimeFormatting.formatCompactCount(pkg.starsOrDownloads)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Repository Updates Widget Preview
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Repo Updates 4×2",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val previewAlerts = recentAlerts.take(2)
                            if (previewAlerts.isEmpty()) {
                                Text(
                                    text = "Alerts & sync feed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                previewAlerts.forEach { alert ->
                                    Text(
                                        text = "● ${alert.itemTitle}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Offline Cache & Backup Card
        item {
            SettingsCard(
                icon = Icons.Outlined.Storage,
                title = "Offline Cache & Portability"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Local Room database: $cacheSizeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier.testTag("settings_clear_cache_button")
                    ) {
                        Text("Clear Cache")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onExportWatchlist,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_export_button")
                    ) {
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_import_button")
                    ) {
                        Text("Import JSON")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                            saveBackupLauncher.launch("repopulse-backup-$stamp.json")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_export_file_button")
                    ) {
                        Text("Save to file")
                    }
                    OutlinedButton(
                        onClick = { loadBackupLauncher.launch(arrayOf("application/json", "text/plain")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_import_file_button")
                    ) {
                        Text("Load from file")
                    }
                }
                Text(
                    text = "File backups include saved filters and settings. The GitHub token is never included.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Spacer(modifier = Modifier.height(64.dp)) }
    }

    if (exportJson != null) {
        AlertDialog(
            onDismissRequest = onDismissExport,
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Export Watchlist JSON") },
            text = {
                OutlinedTextField(
                    value = exportJson,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 10,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = onDismissExport) { Text("Close") }
            },
            confirmButton = {
                Button(onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("RepoPulse Watchlist", exportJson))
                    onDismissExport()
                }) {
                    Text("Copy")
                }
            }
        )
    }

    if (showImportDialog) {
        var importText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Import Watchlist JSON") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("Paste exported JSON here…") },
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportWatchlist(importText)
                        showImportDialog = false
                    },
                    enabled = importText.isNotBlank()
                ) {
                    Text("Import")
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
