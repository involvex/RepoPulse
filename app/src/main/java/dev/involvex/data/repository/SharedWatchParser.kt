package dev.involvex.data.repository

import dev.involvex.data.local.SourceType
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class SharedWatchDraft(
    val source: SourceType,
    val input: String
)

object SharedWatchParser {
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val githubTopicRegex = Regex(
        """(?:https?://)?(?:www\.)?github\.com/topics/([^\s?#/]+)""",
        RegexOption.IGNORE_CASE
    )
    private val githubRepoRegex = Regex(
        """(?:https?://)?(?:www\.)?github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git)?(?:[/?#].*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val npmPackageRegex = Regex(
        """(?:https?://)?(?:www\.)?npmjs\.com/package/([^\s?#]+)""",
        RegexOption.IGNORE_CASE
    )
    private val npmNameRegex = Regex("""^(?:@[a-z0-9-~][a-z0-9._~-]*/)?[a-z0-9-~][a-z0-9._~-]*$""")
    private val reservedGitHubOwners = setOf(
        "topics",
        "orgs",
        "settings",
        "notifications",
        "marketplace",
        "login",
        "signup",
        "features",
        "about",
        "pricing",
        "explore",
        "collections",
        "events",
        "sponsors",
        "pulls",
        "issues",
        "codespaces",
        "new",
        "organizations",
        "users",
        "search",
        "apps"
    )

    fun parse(raw: String?): SharedWatchDraft? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        extractFromUrls(text)?.let { return it }
        return parseRaw(text)
    }

    fun parseShare(text: String?, subject: String?): SharedWatchDraft? {
        parse(text)?.let { return it }
        parse(subject)?.let { return it }
        val combined = listOfNotNull(
            subject?.trim()?.takeIf { it.isNotEmpty() },
            text?.trim()?.takeIf { it.isNotEmpty() }
        ).joinToString(" ")
        return parse(combined)
    }

    fun stripGitHubInput(rawInput: String): String {
        githubRepoFromLooseText(rawInput)?.let { return it }
        val cleaned = rawInput.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("https://www.github.com/")
            .removePrefix("http://www.github.com/")
            .substringBefore('?')
            .substringBefore('#')
            .trim()
            .trim('/')
        val parts = cleaned.split('/')
        return if (parts.size >= 2) {
            "${parts[0]}/${parts[1].removeSuffix(".git")}"
        } else {
            cleaned.removeSuffix(".git")
        }
    }

    fun stripNpmInput(rawInput: String): String {
        npmNameFromLooseText(rawInput)?.let { return it }
        return decode(rawInput.trim())
            .removePrefix("https://www.npmjs.com/package/")
            .removePrefix("http://www.npmjs.com/package/")
            .removePrefix("https://npmjs.com/package/")
            .removePrefix("http://npmjs.com/package/")
            .substringBefore('?')
            .substringBefore('#')
            .trim()
            .trim('/')
    }

    fun githubSlug(rawInput: String): String? {
        val cleaned = stripGitHubInput(rawInput)
        val parts = cleaned.split('/')
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null
        if (parts[0].lowercase() in reservedGitHubOwners) return null
        return "${parts[0]}/${parts[1]}"
    }

    fun npmPackageName(rawInput: String): String? {
        val pkgName = stripNpmInput(rawInput)
        if (pkgName.isBlank() || pkgName.contains(' ')) return null
        return pkgName
    }

    private fun extractFromUrls(text: String): SharedWatchDraft? {
        val candidates = buildList {
            urlRegex.findAll(text).forEach { add(trimUrl(it.value)) }
            if (text.contains("github.com/", ignoreCase = true) ||
                text.contains("npmjs.com/package/", ignoreCase = true)
            ) {
                add(text)
            }
        }
        for (candidate in candidates) {
            parseUrlCandidate(candidate)?.let { return it }
        }
        githubTopicRegex.find(text)?.groupValues?.getOrNull(1)?.let { slug ->
            TopicSlugParser.parse(decode(slug))?.let { return SharedWatchDraft(SourceType.TOPIC, it) }
        }
        githubRepoFromLooseText(text)?.let { return SharedWatchDraft(SourceType.GITHUB, it) }
        npmNameFromLooseText(text)?.let { return SharedWatchDraft(SourceType.NPM, it) }
        return null
    }

    private fun parseUrlCandidate(candidate: String): SharedWatchDraft? {
        githubTopicRegex.find(candidate)?.groupValues?.getOrNull(1)?.let { slug ->
            TopicSlugParser.parse(decode(slug))?.let { return SharedWatchDraft(SourceType.TOPIC, it) }
        }
        githubRepoFromLooseText(candidate)?.let { return SharedWatchDraft(SourceType.GITHUB, it) }
        npmNameFromLooseText(candidate)?.let { return SharedWatchDraft(SourceType.NPM, it) }
        return null
    }

    private fun parseRaw(text: String): SharedWatchDraft? {
        if (text.startsWith("topic:", ignoreCase = true) || text.startsWith("#")) {
            TopicSlugParser.parse(text)?.let { return SharedWatchDraft(SourceType.TOPIC, it) }
        }
        githubSlug(text)?.let { return SharedWatchDraft(SourceType.GITHUB, it) }
        val npm = stripNpmInput(text)
        if (npmNameRegex.matches(npm.lowercase()) && (npm.startsWith("@") || !npm.contains('/'))) {
            return SharedWatchDraft(SourceType.NPM, npm)
        }
        return null
    }

    private fun githubRepoFromLooseText(text: String): String? {
        val match = githubRepoRegex.find(text.trim()) ?: githubRepoRegex.find(trimUrl(text.trim()))
        val owner = match?.groupValues?.getOrNull(1) ?: return null
        val repo = match.groupValues.getOrNull(2)?.removeSuffix(".git").orEmpty()
        if (owner.lowercase() in reservedGitHubOwners) return null
        if (owner.isBlank() || repo.isBlank()) return null
        return "$owner/$repo"
    }

    private fun npmNameFromLooseText(text: String): String? {
        val match = npmPackageRegex.find(text) ?: return null
        val decoded = decode(match.groupValues[1]).trim().trim('/')
        if (decoded.isBlank() || decoded.contains(' ')) return null
        return decoded
    }

    private fun trimUrl(url: String): String = url.trimEnd('.', ',', ';', ')', ']', '>', '"', '\'')

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)
}
