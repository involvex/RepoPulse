package dev.involvex.data.repository

import dev.involvex.data.local.SourceType

object WatchlistImportRouter {
    fun sourceOf(raw: String): SourceType {
        return runCatching { SourceType.valueOf(raw.trim().uppercase()) }
            .getOrDefault(
                when {
                    raw.startsWith("npm", ignoreCase = true) -> SourceType.NPM
                    raw.startsWith("topic", ignoreCase = true) -> SourceType.TOPIC
                    else -> SourceType.GITHUB
                }
            )
    }
}
