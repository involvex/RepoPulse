package dev.involvex.data.repository

object TopicSlugParser {
    private val slugRegex = Regex("^[a-z0-9](?:[a-z0-9-]{0,48}[a-z0-9])?$")

    fun parse(raw: String): String? {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase()
        val fromUrl = when {
            lower.startsWith("https://github.com/topics/") ->
                lower.removePrefix("https://github.com/topics/")
            lower.startsWith("http://github.com/topics/") ->
                lower.removePrefix("http://github.com/topics/")
            lower.startsWith("https://www.github.com/topics/") ->
                lower.removePrefix("https://www.github.com/topics/")
            else -> null
        }
        val slug = (fromUrl ?: lower)
            .removePrefix("topic:")
            .removePrefix("#")
            .trim()
            .trim('/')
            .substringBefore('?')
            .substringBefore('#')
        if (fromUrl == null && slug.contains('/')) return null
        val cleaned = slug.substringBefore('/')
        return cleaned.takeIf { slugRegex.matches(it) }
    }

    fun watchId(slug: String): String = "topic:$slug"

    fun cacheKey(slug: String): String = "TOPIC:$slug"

    fun htmlUrl(slug: String): String = "https://github.com/topics/$slug"
}
