package dev.involvex.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.WorkflowRunEntity
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.data.repository.WorkflowJob
import dev.involvex.data.repository.WorkflowJobsUiState
import dev.involvex.ui.components.CiStatusBadge
import dev.involvex.ui.components.EmptyStatePanel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CiDashboardScreen(
    runs: List<WorkflowRunEntity>,
    activeFilter: String,
    hasToken: Boolean,
    isRefreshing: Boolean,
    rerunningRunId: Long?,
    onFilterChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onRerunWorkflow: (WorkflowRunEntity) -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateToItem: (String) -> Unit,
    jobsState: WorkflowJobsUiState = WorkflowJobsUiState.Idle,
    onLoadJobs: (WorkflowRunEntity) -> Unit = {},
    onClearJobs: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedRun by remember { mutableStateOf<WorkflowRunEntity?>(null) }

    LaunchedEffect(selectedRun?.runId) {
        val run = selectedRun
        if (run != null) onLoadJobs(run) else onClearJobs()
    }

    val passing = remember(runs) { runs.count { it.toCiStatus() == CiStatus.PASSING } }
    val failing = remember(runs) { runs.count { it.toCiStatus() == CiStatus.FAILING } }
    val running = remember(runs) { runs.count { it.toCiStatus() == CiStatus.RUNNING } }
    val queued = remember(runs) { runs.count { it.toCiStatus() == CiStatus.QUEUED } }

    val filteredRuns = remember(runs, activeFilter) {
        runs.filter { run ->
            when (activeFilter) {
                "FAILING" -> run.toCiStatus() == CiStatus.FAILING
                "PASSING" -> run.toCiStatus() == CiStatus.PASSING
                "RUNNING" -> run.toCiStatus() == CiStatus.RUNNING
                "QUEUED" -> run.toCiStatus() == CiStatus.QUEUED
                else -> true
            }
        }.sortedWith(
            compareByDescending<WorkflowRunEntity> { it.toCiStatus() == CiStatus.FAILING }
                .thenByDescending { it.toCiStatus() == CiStatus.RUNNING }
                .thenByDescending { it.updatedEpochMs }
        )
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CiKpiTile(
                            label = "Passing",
                            count = passing,
                            selected = activeFilter == "PASSING",
                            accent = MaterialTheme.colorScheme.primary,
                            icon = Icons.Outlined.CheckCircle,
                            onClick = { onFilterChange(if (activeFilter == "PASSING") "ALL" else "PASSING") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ci_kpi_passing")
                        )
                        CiKpiTile(
                            label = "Failing",
                            count = failing,
                            selected = activeFilter == "FAILING",
                            accent = MaterialTheme.colorScheme.error,
                            icon = Icons.Outlined.ErrorOutline,
                            onClick = { onFilterChange(if (activeFilter == "FAILING") "ALL" else "FAILING") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ci_kpi_failing")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CiKpiTile(
                            label = "Running",
                            count = running,
                            selected = activeFilter == "RUNNING",
                            accent = MaterialTheme.colorScheme.secondary,
                            icon = Icons.Outlined.Sync,
                            onClick = { onFilterChange(if (activeFilter == "RUNNING") "ALL" else "RUNNING") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ci_kpi_running")
                        )
                        CiKpiTile(
                            label = "Queued",
                            count = queued,
                            selected = activeFilter == "QUEUED",
                            accent = MaterialTheme.colorScheme.tertiary,
                            icon = Icons.Outlined.Schedule,
                            onClick = { onFilterChange(if (activeFilter == "QUEUED") "ALL" else "QUEUED") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ci_kpi_queued")
                        )
                    }
                }
            }

            if (filteredRuns.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Sync,
                        title = if (runs.isEmpty()) "No workflow runs yet" else "No runs match filter",
                        subtitle = if (runs.isEmpty()) {
                            "Watch GitHub repositories with Actions enabled and pull to refresh."
                        } else {
                            "Tap the active KPI card again to view all cached runs."
                        },
                        actionLabel = if (activeFilter != "ALL") "Show All" else "Sync Now",
                        onAction = {
                            if (activeFilter != "ALL") onFilterChange("ALL") else onRefresh()
                        }
                    )
                }
            } else {
                items(filteredRuns, key = { it.runId }) { run ->
                    WorkflowRunCard(
                        run = run,
                        onClick = { selectedRun = run }
                    )
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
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
            onOpenRepo = {
                selectedRun = null
                onNavigateToItem(run.watchedItemId)
            }
        )
    }
}

@Composable
private fun CiKpiTile(
    label: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = accent
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun WorkflowRunCard(
    run: WorkflowRunEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = run.toCiStatus()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("workflow_run_${run.runId}")
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (status == CiStatus.FAILING) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CiStatusBadge(ciStatus = status.name)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = run.repoFullName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = TimeFormatting.relativeTime(run.updatedEpochMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = run.displayTitle,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = run.workflowName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Outlined.AccountTree,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = run.branch.take(16),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Text(
                    text = run.commitSha,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = TimeFormatting.formatDuration(run.durationSeconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowRunDetailSheet(
    run: WorkflowRunEntity,
    hasToken: Boolean,
    isRerunning: Boolean,
    onDismiss: () -> Unit,
    onRerun: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRepo: () -> Unit,
    jobsState: WorkflowJobsUiState = WorkflowJobsUiState.Idle
) {
    val context = LocalContext.current
    val status = run.toCiStatus()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CiStatusBadge(ciStatus = status.name)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = run.repoFullName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = run.displayTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            MetaRow("Workflow", run.workflowName)
            MetaRow("Branch", run.branch)
            MetaRow("Commit", run.commitSha)
            MetaRow("Duration", TimeFormatting.formatDuration(run.durationSeconds))
            MetaRow("Trigger", "${run.event} · @${run.actorLogin}")
            MetaRow("Updated", TimeFormatting.relativeTime(run.updatedEpochMs))

            WorkflowJobsBreakdown(
                runId = run.runId,
                jobsState = jobsState
            )

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(run.runUrl)))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("run_sheet_open_browser")
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Logs")
                }
                Button(
                    onClick = { if (hasToken) onRerun() else onOpenSettings() },
                    enabled = !isRerunning,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("run_sheet_rerun")
                ) {
                    if (isRerunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            if (hasToken) Icons.Outlined.Refresh else Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (hasToken) "Re-run" else "Add Token")
                }
            }
            OutlinedButton(
                onClick = onOpenRepo,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("View Repository Details")
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
fun WorkflowJobsBreakdown(
    runId: Long,
    jobsState: WorkflowJobsUiState
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("run_sheet_jobs"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Jobs",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        when (jobsState) {
            WorkflowJobsUiState.Idle,
            is WorkflowJobsUiState.Loading -> {
                if (jobsState is WorkflowJobsUiState.Loading && jobsState.runId != runId) {
                    Text(
                        text = "Loading jobs…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Loading jobs…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            is WorkflowJobsUiState.Failed -> {
                if (jobsState.runId == runId) {
                    Text(
                        text = jobsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("run_sheet_jobs_error")
                    )
                }
            }
            is WorkflowJobsUiState.Ready -> {
                if (jobsState.runId != runId) return@Column
                val summary = jobsState.summary
                if (summary.jobs.isEmpty()) {
                    Text(
                        text = "No jobs reported for this run.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "${summary.totalJobs} job${if (summary.totalJobs == 1) "" else "s"} · " +
                            "${summary.failedJobCount} failed · ${summary.failedStepCount} failed step" +
                            if (summary.failedStepCount == 1) "" else "s",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("run_sheet_jobs_summary")
                    )
                    summary.jobs.forEach { job ->
                        WorkflowJobBlock(job)
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowJobBlock(job: WorkflowJob) {
    val failedSteps = job.steps.filter { it.isFailed }
    val otherSteps = job.steps.filterNot { it.isFailed }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = job.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = job.conclusion ?: job.status ?: "unknown",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (job.isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            failedSteps.forEach { step ->
                Text(
                    text = "Failed: ${step.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("run_sheet_failed_step")
                )
            }
            if (!job.isFailed && otherSteps.isNotEmpty()) {
                Text(
                    text = "${otherSteps.size} step${if (otherSteps.size == 1) "" else "s"} passed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (job.isFailed && otherSteps.isNotEmpty()) {
                Text(
                    text = "${otherSteps.size} other step${if (otherSteps.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun WorkflowRunEntity.toCiStatus(): CiStatus = when {
    status == "in_progress" -> CiStatus.RUNNING
    status == "queued" || status == "waiting" -> CiStatus.QUEUED
    conclusion == "success" -> CiStatus.PASSING
    conclusion == "failure" || conclusion == "timed_out" -> CiStatus.FAILING
    else -> CiStatus.UNKNOWN
}
