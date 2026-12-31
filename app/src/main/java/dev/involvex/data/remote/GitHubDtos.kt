package dev.involvex.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GitHubOwnerDto(
    @Json(name = "login") val login: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubRepoDto(
    @Json(name = "id") val id: Long = 0,
    @Json(name = "name") val name: String = "",
    @Json(name = "full_name") val fullName: String = "",
    @Json(name = "description") val description: String? = null,
    @Json(name = "owner") val owner: GitHubOwnerDto = GitHubOwnerDto(),
    @Json(name = "language") val language: String? = null,
    @Json(name = "stargazers_count") val stargazersCount: Long = 0,
    @Json(name = "open_issues_count") val openIssuesCount: Int = 0,
    @Json(name = "default_branch") val defaultBranch: String = "main",
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "pushed_at") val pushedAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubSearchResponseDto(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "items") val items: List<GitHubRepoDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String = "",
    @Json(name = "name") val name: String? = null,
    @Json(name = "body") val body: String? = null,
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubActorDto(
    @Json(name = "login") val login: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunDto(
    @Json(name = "id") val id: Long = 0,
    @Json(name = "name") val name: String? = null,
    @Json(name = "display_title") val displayTitle: String? = null,
    @Json(name = "head_branch") val headBranch: String? = null,
    @Json(name = "head_sha") val headSha: String? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "conclusion") val conclusion: String? = null,
    @Json(name = "event") val event: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    @Json(name = "actor") val actor: GitHubActorDto? = null,
    @Json(name = "run_started_at") val runStartedAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunsResponseDto(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "workflow_runs") val workflowRuns: List<GitHubWorkflowRunDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubUserDto(
    @Json(name = "login") val login: String = "",
    @Json(name = "name") val name: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowStepDto(
    @Json(name = "name") val name: String = "",
    @Json(name = "status") val status: String? = null,
    @Json(name = "conclusion") val conclusion: String? = null,
    @Json(name = "number") val number: Int = 0
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowJobDto(
    @Json(name = "id") val id: Long = 0,
    @Json(name = "name") val name: String = "",
    @Json(name = "status") val status: String? = null,
    @Json(name = "conclusion") val conclusion: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    @Json(name = "steps") val steps: List<GitHubWorkflowStepDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowJobsResponseDto(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "jobs") val jobs: List<GitHubWorkflowJobDto> = emptyList()
)
