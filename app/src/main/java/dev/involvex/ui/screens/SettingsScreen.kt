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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.involvex.R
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

    val intervals = listOf(
        15 to stringResource(R.string.settings_interval_15m),
        30 to stringResource(R.string.settings_interval_30m),
        60 to stringResource(R.string.settings_interval_1h),
        240 to stringResource(R.string.settings_interval_4h),
        0 to stringResource(R.string.common_off)
    )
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
                title = stringResource(R.string.settings_token_title)
            ) {
                Text(
                    text = if (preferences.hasToken) {
                        stringResource(R.string.settings_token_connected, preferences.tokenUsername)
                    } else {
                        stringResource(R.string.settings_token_optional)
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
                            text = stringResource(R.string.settings_api_quota),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.settings_quota_remaining, remaining, limit),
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
                    label = { Text(stringResource(R.string.settings_token_label)) },
                    placeholder = {
                        Text(
                            stringResource(R.string.settings_token_placeholder),
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    },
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
                        Text(stringResource(R.string.settings_verify_save))
                    }
                    if (preferences.hasToken) {
                        OutlinedButton(
                            onClick = onClearToken,
                            modifier = Modifier.testTag("settings_clear_token_button")
                        ) {
                            Text(stringResource(R.string.action_clear))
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
                    label = { Text(stringResource(R.string.settings_username_label)) },
                    placeholder = { Text(stringResource(R.string.settings_username_placeholder)) },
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
                    Text(stringResource(R.string.settings_save_username))
                }
            }
        }

        // Background Sync & Notifications Card
        item {
            SettingsCard(
                icon = Icons.Outlined.NotificationsActive,
                title = stringResource(R.string.settings_sync_title)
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
                                text = stringResource(R.string.settings_notifications_prompt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.testTag("settings_allow_notifications")
                            ) {
                                Text(stringResource(R.string.common_enable))
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.settings_poll_interval),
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
                    label = stringResource(R.string.settings_notify_failures),
                    checked = preferences.notifyCiFailures,
                    onCheckedChange = onNotifyCiFailuresChange
                )
                SwitchRow(
                    label = stringResource(R.string.settings_notify_recoveries),
                    checked = preferences.notifyCiRecoveries,
                    onCheckedChange = onNotifyCiRecoveriesChange
                )
                SwitchRow(
                    label = stringResource(R.string.settings_notify_releases),
                    checked = preferences.notifyNewReleases,
                    onCheckedChange = onNotifyNewReleasesChange
                )
                SwitchRow(
                    label = stringResource(R.string.settings_show_ci_tab),
                    checked = preferences.showCiTab,
                    onCheckedChange = onShowCiTabChange
                )
                Text(
                    text = stringResource(
                        if (preferences.showCiTab) R.string.settings_ci_tab_on else R.string.settings_ci_tab_off
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_status, syncWorkStatus),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onRunSyncNow,
                        modifier = Modifier.testTag("settings_check_releases_now")
                    ) {
                        Text(stringResource(R.string.settings_check_now))
                    }
                }
            }
        }

        // Theme Card
        item {
            SettingsCard(
                icon = Icons.Outlined.Widgets,
                title = stringResource(R.string.settings_appearance_title)
            ) {
                Text(
                    text = stringResource(R.string.settings_theme_mode),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.OLED_DARK to stringResource(R.string.settings_theme_oled),
                        ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                        ThemeMode.DYNAMIC to stringResource(R.string.settings_theme_dynamic)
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
                    text = stringResource(R.string.settings_widget_preview_hint),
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
                                text = stringResource(R.string.settings_widget_pulse),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_pass_count, passingCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.settings_fail_count, failingCount),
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
                                text = stringResource(R.string.settings_widget_watchlist),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            val previewItems = watchedItems.take(2)
                            if (previewItems.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_no_watched_items),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                previewItems.forEach { it ->
                                    Text(
                                        text = stringResource(R.string.settings_widget_item, it.fullName),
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
                                text = stringResource(R.string.settings_widget_npm),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            val previewPkgs = trendingNpm.take(2)
                            if (previewPkgs.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_cache_warms),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                previewPkgs.forEach { pkg ->
                                    Text(
                                        text = stringResource(
                                            R.string.settings_widget_npm_item,
                                            pkg.fullName,
                                            TimeFormatting.formatCompactCount(pkg.starsOrDownloads)
                                        ),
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
                                text = stringResource(R.string.settings_widget_updates),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val previewAlerts = recentAlerts.take(2)
                            if (previewAlerts.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.settings_alerts_feed),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                previewAlerts.forEach { alert ->
                                    Text(
                                        text = stringResource(R.string.settings_widget_item, alert.itemTitle),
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
                title = stringResource(R.string.settings_cache_title)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_cache_size, cacheSizeLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier.testTag("settings_clear_cache_button")
                    ) {
                        Text(stringResource(R.string.settings_clear_cache))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onExportWatchlist,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_export_button")
                    ) {
                        Text(stringResource(R.string.settings_export_json))
                    }
                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_import_button")
                    ) {
                        Text(stringResource(R.string.settings_import_json))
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
                        Text(stringResource(R.string.settings_save_file))
                    }
                    OutlinedButton(
                        onClick = { loadBackupLauncher.launch(arrayOf("application/json", "text/plain")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_import_file_button")
                    ) {
                        Text(stringResource(R.string.settings_load_file))
                    }
                }
                Text(
                    text = stringResource(R.string.settings_backup_note),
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
            title = { Text(stringResource(R.string.settings_export_title)) },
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
                TextButton(onClick = onDismissExport) { Text(stringResource(R.string.common_close)) }
            },
            confirmButton = {
                val clipboardLabel = stringResource(R.string.settings_clipboard_label)
                Button(onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText(clipboardLabel, exportJson))
                    onDismissExport()
                }) {
                    Text(stringResource(R.string.common_copy))
                }
            }
        )
    }

    if (showImportDialog) {
        var importText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.settings_import_title)) },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text(stringResource(R.string.settings_import_placeholder)) },
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportWatchlist(importText)
                        showImportDialog = false
                    },
                    enabled = importText.isNotBlank()
                ) {
                    Text(stringResource(R.string.common_import))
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
