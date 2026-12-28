package dev.involvex.data.repository

import dev.involvex.data.local.ReleaseNoteEntity
import dev.involvex.data.remote.GitHubReleaseDto

object ReleaseNoteMapper {
    fun fromGitHub(
        dto: GitHubReleaseDto,
        watchedItemId: String,
        owner: String,
        repo: String,
        cachedAt: Long
    ): ReleaseNoteEntity? {
        val tag = dto.tagName.trim()
        if (tag.isBlank()) return null
        val title = dto.name?.trim()?.takeIf { it.isNotBlank() } ?: tag
        val htmlUrl = dto.htmlUrl?.takeIf { it.isNotBlank() }
            ?: "https://github.com/$owner/$repo/releases/tag/$tag"
        return ReleaseNoteEntity(
            id = "$watchedItemId:$tag",
            watchedItemId = watchedItemId,
            version = tag,
            title = title,
            bodyMarkdown = dto.body.orEmpty(),
            publishedAt = TimeFormatting.parseIsoToEpochMs(dto.publishedAt),
            htmlUrl = htmlUrl,
            cachedAt = cachedAt
        )
    }

    fun summary(body: String?, name: String?): String {
        val snippet = body?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.take(4)
            ?.joinToString("\n")
            ?.take(360)
        return snippet?.takeIf { it.isNotBlank() } ?: name.orEmpty()
    }
}
