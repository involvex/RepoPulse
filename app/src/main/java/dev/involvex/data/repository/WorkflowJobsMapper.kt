package dev.involvex.data.repository

import dev.involvex.data.remote.GitHubWorkflowJobDto
import dev.involvex.data.remote.GitHubWorkflowJobsResponseDto
import dev.involvex.data.remote.GitHubWorkflowStepDto

data class WorkflowJobStep(
    val name: String,
    val status: String?,
    val conclusion: String?,
    val number: Int
) {
    val isFailed: Boolean
        get() = conclusion == "failure" || conclusion == "timed_out" || conclusion == "startup_failure"
}

data class WorkflowJob(
    val id: Long,
    val name: String,
    val status: String?,
    val conclusion: String?,
    val htmlUrl: String?,
    val steps: List<WorkflowJobStep>
) {
    val isFailed: Boolean
        get() = conclusion == "failure" || conclusion == "timed_out" || conclusion == "startup_failure" ||
            steps.any { it.isFailed }
}

data class WorkflowJobsSummary(
    val jobs: List<WorkflowJob>,
    val totalJobs: Int,
    val failedJobCount: Int,
    val failedStepCount: Int
)

sealed interface WorkflowJobsUiState {
    data object Idle : WorkflowJobsUiState
    data class Loading(val runId: Long) : WorkflowJobsUiState
    data class Ready(val runId: Long, val summary: WorkflowJobsSummary) : WorkflowJobsUiState
    data class Failed(val runId: Long, val message: String) : WorkflowJobsUiState
}

object WorkflowJobsMapper {
    fun fromResponse(dto: GitHubWorkflowJobsResponseDto?): WorkflowJobsSummary {
        val jobs = dto?.jobs.orEmpty().map(::fromJob).sortedWith(
            compareByDescending<WorkflowJob> { it.isFailed }
                .thenBy { it.name.lowercase() }
        )
        return WorkflowJobsSummary(
            jobs = jobs,
            totalJobs = jobs.size,
            failedJobCount = jobs.count { it.isFailed },
            failedStepCount = jobs.sumOf { job -> job.steps.count { it.isFailed } }
        )
    }

    private fun fromJob(dto: GitHubWorkflowJobDto): WorkflowJob {
        val steps = dto.steps.map(::fromStep).sortedWith(
            compareByDescending<WorkflowJobStep> { it.isFailed }
                .thenBy { it.number }
        )
        return WorkflowJob(
            id = dto.id,
            name = dto.name.ifBlank { "Job" },
            status = dto.status,
            conclusion = dto.conclusion,
            htmlUrl = dto.htmlUrl,
            steps = steps
        )
    }

    private fun fromStep(dto: GitHubWorkflowStepDto): WorkflowJobStep =
        WorkflowJobStep(
            name = dto.name.ifBlank { "Step" },
            status = dto.status,
            conclusion = dto.conclusion,
            number = dto.number
        )
}
