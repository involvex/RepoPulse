package dev.involvex.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.involvex.R
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.SourceType
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CiStatusBadge(
    ciStatus: String,
    modifier: Modifier = Modifier
) {
    val status = runCatching { CiStatus.valueOf(ciStatus) }.getOrDefault(CiStatus.UNKNOWN)
    val (bg, fg, label, icon) = when (status) {
        CiStatus.PASSING -> Quad(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
            stringResource(R.string.common_ci_pass),
            Icons.Outlined.CheckCircle
        )
        CiStatus.FAILING -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            stringResource(R.string.common_ci_fail),
            Icons.Outlined.ErrorOutline
        )
        CiStatus.RUNNING -> Quad(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.secondary,
            stringResource(R.string.common_ci_run),
            Icons.Outlined.Sync
        )
        CiStatus.QUEUED -> Quad(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.tertiary,
            stringResource(R.string.common_ci_queue),
            Icons.Outlined.Schedule
        )
        CiStatus.UNKNOWN -> Quad(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            stringResource(R.string.common_ci_na),
            Icons.Outlined.Schedule
        )
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.common_ci_status, label),
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

@Composable
fun SourcePill(
    sourceType: String,
    modifier: Modifier = Modifier
) {
    val kind = runCatching { SourceType.valueOf(sourceType) }.getOrDefault(SourceType.GITHUB)
    val tint = when (kind) {
        SourceType.NPM -> MaterialTheme.colorScheme.secondary
        SourceType.TOPIC -> MaterialTheme.colorScheme.tertiary
        SourceType.GITHUB -> MaterialTheme.colorScheme.primary
    }
    val bg = when (kind) {
        SourceType.NPM -> MaterialTheme.colorScheme.secondaryContainer
        SourceType.TOPIC -> MaterialTheme.colorScheme.tertiaryContainer
        SourceType.GITHUB -> MaterialTheme.colorScheme.primaryContainer
    }
    val label = when (kind) {
        SourceType.NPM -> stringResource(R.string.common_source_npm)
        SourceType.TOPIC -> stringResource(R.string.common_source_topic)
        SourceType.GITHUB -> stringResource(R.string.common_source_gh)
    }
    val icon = when (kind) {
        SourceType.NPM -> Icons.Outlined.Inventory2
        SourceType.TOPIC -> Icons.Outlined.Tag
        SourceType.GITHUB -> Icons.Rounded.Code
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = when (kind) {
                    SourceType.NPM -> stringResource(R.string.common_npm_package)
                    SourceType.TOPIC -> stringResource(R.string.common_github_topic)
                    SourceType.GITHUB -> stringResource(R.string.common_github_repository)
                },
                tint = tint,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}

@Composable
fun StatusBanner(
    isOnline: Boolean,
    lastSyncEpochMs: Long,
    rateLimitRemaining: Int,
    rateLimitLimit: Int,
    hasToken: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lowRate = isOnline && !hasToken && rateLimitLimit > 0 && rateLimitRemaining <= 12
    if (isOnline && !lowRate) return

    val bg = if (!isOnline) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
    val fg = if (!isOnline) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
    val icon = if (!isOnline) Icons.Outlined.CloudOff else Icons.Outlined.WarningAmber
    val text = if (!isOnline) {
        stringResource(R.string.banner_offline, TimeFormatting.relativeTime(lastSyncEpochMs))
    } else {
        stringResource(R.string.banner_quota_low, rateLimitRemaining, rateLimitLimit)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = bg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (lowRate) {
                TextButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("banner_add_token_button")
                ) {
                    Text(
                        text = stringResource(R.string.banner_add_token),
                        style = MaterialTheme.typography.labelLarge,
                        color = fg
                    )
                }
            }
        }
    }
}

@Composable
fun SparklineChart(
    values: List<Long>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    if (values.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(64.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.sparkline_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
    ) {
        val minVal = values.minOrNull()?.toFloat() ?: 0f
        val maxVal = values.maxOrNull()?.toFloat() ?: 1f
        val range = (maxVal - minVal).coerceAtLeast(1f)
        val pad = 8.dp.toPx()
        val chartW = (size.width - pad * 2f).coerceAtLeast(1f)
        val chartH = (size.height - pad * 2f).coerceAtLeast(1f)

        // Subtle horizontal baseline
        drawLine(
            color = gridColor,
            start = Offset(pad, size.height - pad),
            end = Offset(size.width - pad, size.height - pad),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = gridColor.copy(alpha = 0.5f),
            start = Offset(pad, pad + chartH * 0.5f),
            end = Offset(size.width - pad, pad + chartH * 0.5f),
            strokeWidth = 1.dp.toPx()
        )

        val stepX = chartW / (values.size - 1).coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = pad + i * stepX
            val normalized = (v.toFloat() - minVal) / range
            val y = pad + chartH * (1f - normalized)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val lastX = pad + (values.size - 1) * stepX
        val lastNorm = (values.last().toFloat() - minVal) / range
        val lastY = pad + chartH * (1f - lastNorm)
        drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(lastX, lastY))
    }
}

@Composable
fun EmptyStatePanel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun SkeletonCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                Box(
                    modifier = Modifier
                        .width(160.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            )
        }
    }
}

@Composable
fun AddItemDialog(
    isSubmitting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmit: (SourceType, String) -> Unit,
    initialSource: SourceType = SourceType.GITHUB,
    initialInput: String = ""
) {
    var selectedSource by remember(initialSource, initialInput) { mutableStateOf(initialSource) }
    var inputText by remember(initialSource, initialInput) { mutableStateOf(initialInput) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.add_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedSource == SourceType.GITHUB,
                        onClick = { selectedSource = SourceType.GITHUB },
                        label = { Text(stringResource(R.string.add_dialog_github)) },
                        modifier = Modifier.testTag("add_source_github")
                    )
                    FilterChip(
                        selected = selectedSource == SourceType.NPM,
                        onClick = { selectedSource = SourceType.NPM },
                        label = { Text(stringResource(R.string.add_dialog_npm)) },
                        modifier = Modifier.testTag("add_source_npm")
                    )
                    FilterChip(
                        selected = selectedSource == SourceType.TOPIC,
                        onClick = { selectedSource = SourceType.TOPIC },
                        label = { Text(stringResource(R.string.add_dialog_topic)) },
                        modifier = Modifier.testTag("add_source_topic")
                    )
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = {
                        Text(
                            when (selectedSource) {
                                SourceType.GITHUB -> stringResource(R.string.add_dialog_label_github)
                                SourceType.NPM -> stringResource(R.string.add_dialog_label_npm)
                                SourceType.TOPIC -> stringResource(R.string.add_dialog_label_topic)
                            }
                        )
                    },
                    placeholder = {
                        Text(
                            when (selectedSource) {
                                SourceType.GITHUB -> "square/okhttp"
                                SourceType.NPM -> "@tanstack/react-query"
                                SourceType.TOPIC -> "compose"
                            },
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    },
                    singleLine = true,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_item_input")
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.testTag("add_item_cancel")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedSource, inputText) },
                enabled = !isSubmitting && inputText.isNotBlank(),
                modifier = Modifier.testTag("add_item_confirm")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(stringResource(R.string.common_watch))
            }
        }
    )
}

@Composable
fun LoadMoreFooter(
    hasMore: Boolean,
    isLoading: Boolean,
    onLoadMore: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    if (!hasMore && !isLoading) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(24.dp)
                    .testTag("${testTag}_loading"),
                strokeWidth = 2.dp
            )
        } else {
            OutlinedButton(
                onClick = onLoadMore,
                modifier = Modifier.testTag(testTag)
            ) {
                Text(stringResource(R.string.common_load_more))
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
