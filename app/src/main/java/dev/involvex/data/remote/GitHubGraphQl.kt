package dev.involvex.data.remote

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class StarredRepoNews(
    val fullName: String,
    val description: String,
    val owner: String,
    val language: String,
    val stars: Long,
    val htmlUrl: String,
    val pushedAt: String,
    val latestReleaseTag: String,
    val latestReleasePublishedAt: String
)

data class StarListSummary(
    val id: String,
    val name: String,
    val slug: String,
    val itemCount: Int
)

data class StarsGraphQlPayload(
    val login: String,
    val starred: List<StarredRepoNews>,
    val lists: List<StarListSummary>
)

class GitHubGraphQlClient(
    private val client: OkHttpClient
) {
    fun fetchViewerStarsAndLists(): StarsGraphQlPayload? {
        val json = post(VIEWER_STARS_AND_LISTS) ?: return null
        val data = json.optJSONObject("data") ?: return null
        val viewer = data.optJSONObject("viewer") ?: return null
        return parseUserStarsAndLists(viewer)
    }

    fun fetchUserStarsAndLists(login: String): StarsGraphQlPayload? {
        val json = post(USER_STARS_AND_LISTS, JSONObject().put("login", login)) ?: return null
        val data = json.optJSONObject("data") ?: return null
        val user = data.optJSONObject("user") ?: return null
        return parseUserStarsAndLists(user)
    }

    fun fetchListItems(listId: String): List<StarredRepoNews>? {
        val json = post(LIST_ITEMS, JSONObject().put("listId", listId)) ?: return null
        val node = json.optJSONObject("data")?.optJSONObject("node") ?: return null
        return parseRepoNodes(node.optJSONObject("items")?.optJSONArray("nodes"))
    }

    private fun post(query: String, variables: JSONObject = JSONObject()): JSONObject? {
        val bodyJson = requestBody(query, variables)
        val request = Request.Builder()
            .url("https://api.github.com/graphql")
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful || text.isBlank()) null
                else JSONObject(text).takeIf { !it.has("errors") || it.optJSONObject("data") != null }
            }
        }.getOrNull()
    }

    companion object {
        private val REPO_FIELDS = """
            nameWithOwner
            description
            url
            stargazerCount
            pushedAt
            primaryLanguage { name }
            latestRelease { tagName publishedAt url }
        """.trimIndent()

        internal val VIEWER_STARS_AND_LISTS = """
            query {
              viewer {
                login
                starredRepositories(first: 30, orderBy: {field: PUSHED_AT, direction: DESC}) {
                  nodes { $REPO_FIELDS }
                }
                lists(first: 32) {
                  nodes { id name slug items { totalCount } }
                }
              }
            }
        """.trimIndent()

        internal val USER_STARS_AND_LISTS = """
            query(${'$'}login: String!) {
              user(login: ${'$'}login) {
                login
                starredRepositories(first: 30, orderBy: {field: PUSHED_AT, direction: DESC}) {
                  nodes { $REPO_FIELDS }
                }
                lists(first: 32) {
                  nodes { id name slug items { totalCount } }
                }
              }
            }
        """.trimIndent()

        internal val LIST_ITEMS = """
            query(${'$'}listId: ID!) {
              node(id: ${'$'}listId) {
                ... on UserList {
                  items(first: 50) {
                    nodes {
                      ... on Repository { $REPO_FIELDS }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        fun requestBody(query: String, variables: JSONObject = JSONObject()): String {
            return JSONObject()
                .put("query", query)
                .put("variables", variables)
                .toString()
        }

        fun parseUserStarsAndLists(user: JSONObject): StarsGraphQlPayload {
            return StarsGraphQlPayload(
                login = user.optString("login"),
                starred = parseRepoNodes(user.optJSONObject("starredRepositories")?.optJSONArray("nodes")),
                lists = parseLists(user.optJSONObject("lists")?.optJSONArray("nodes"))
            )
        }

        fun parseRepoNodes(nodes: JSONArray?): List<StarredRepoNews> {
            if (nodes == null) return emptyList()
            val out = mutableListOf<StarredRepoNews>()
            for (i in 0 until nodes.length()) {
                val node = nodes.optJSONObject(i) ?: continue
                val fullName = node.optString("nameWithOwner")
                if (fullName.isBlank()) continue
                val release = node.optJSONObject("latestRelease")
                out.add(
                    StarredRepoNews(
                        fullName = fullName,
                        description = node.optString("description").ifBlank { "No description." },
                        owner = fullName.substringBefore("/"),
                        language = node.optJSONObject("primaryLanguage")?.optString("name").orEmpty().ifBlank { "Code" },
                        stars = node.optLong("stargazerCount"),
                        htmlUrl = node.optString("url").ifBlank { "https://github.com/$fullName" },
                        pushedAt = node.optString("pushedAt"),
                        latestReleaseTag = release?.optString("tagName").orEmpty(),
                        latestReleasePublishedAt = release?.optString("publishedAt").orEmpty()
                    )
                )
            }
            return out
        }

        fun parseLists(nodes: JSONArray?): List<StarListSummary> {
            if (nodes == null) return emptyList()
            val out = mutableListOf<StarListSummary>()
            for (i in 0 until nodes.length()) {
                val node = nodes.optJSONObject(i) ?: continue
                val id = node.optString("id")
                if (id.isBlank()) continue
                out.add(
                    StarListSummary(
                        id = id,
                        name = node.optString("name").ifBlank { "List" },
                        slug = node.optString("slug"),
                        itemCount = node.optJSONObject("items")?.optInt("totalCount") ?: 0
                    )
                )
            }
            return out
        }
    }
}
