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

data class GraphQlPageInfo(
    val hasNextPage: Boolean = false,
    val endCursor: String? = null
)

data class StarsGraphQlPayload(
    val login: String,
    val starred: List<StarredRepoNews>,
    val lists: List<StarListSummary>,
    val starredPage: GraphQlPageInfo = GraphQlPageInfo(),
    val listsPage: GraphQlPageInfo = GraphQlPageInfo()
)

data class StarredPagePayload(
    val starred: List<StarredRepoNews>,
    val page: GraphQlPageInfo = GraphQlPageInfo()
)

data class StarListsPagePayload(
    val lists: List<StarListSummary>,
    val page: GraphQlPageInfo = GraphQlPageInfo()
)

data class StarListItemsPayload(
    val items: List<StarredRepoNews>,
    val page: GraphQlPageInfo = GraphQlPageInfo()
)

class GitHubGraphQlClient(
    private val client: OkHttpClient,
    private val graphQlUrl: String = DEFAULT_GRAPHQL_URL
) {
    fun fetchViewerStarsAndLists(
        starredAfter: String? = null,
        listsAfter: String? = null
    ): StarsGraphQlPayload? {
        val json = post(VIEWER_STARS_AND_LISTS, cursorVariables(starredAfter, listsAfter)) ?: return null
        val data = json.optJSONObject("data") ?: return null
        val viewer = data.optJSONObject("viewer") ?: return null
        return parseUserStarsAndLists(viewer)
    }

    fun fetchUserStarsAndLists(
        login: String,
        starredAfter: String? = null,
        listsAfter: String? = null
    ): StarsGraphQlPayload? {
        val variables = cursorVariables(starredAfter, listsAfter).put("login", login)
        val json = post(USER_STARS_AND_LISTS, variables) ?: return null
        val data = json.optJSONObject("data") ?: return null
        val user = data.optJSONObject("user") ?: return null
        return parseUserStarsAndLists(user)
    }

    fun fetchViewerStarred(after: String?): StarredPagePayload? {
        val json = post(VIEWER_STARRED, JSONObject().put("starredAfter", after ?: JSONObject.NULL)) ?: return null
        val viewer = json.optJSONObject("data")?.optJSONObject("viewer") ?: return null
        return parseStarredPage(viewer)
    }

    fun fetchUserStarred(login: String, after: String?): StarredPagePayload? {
        val variables = JSONObject()
            .put("login", login)
            .put("starredAfter", after ?: JSONObject.NULL)
        val json = post(USER_STARRED, variables) ?: return null
        val user = json.optJSONObject("data")?.optJSONObject("user") ?: return null
        return parseStarredPage(user)
    }

    fun fetchViewerLists(after: String?): StarListsPagePayload? {
        val json = post(VIEWER_LISTS, JSONObject().put("listsAfter", after ?: JSONObject.NULL)) ?: return null
        val viewer = json.optJSONObject("data")?.optJSONObject("viewer") ?: return null
        return parseListsPage(viewer)
    }

    fun fetchUserLists(login: String, after: String?): StarListsPagePayload? {
        val variables = JSONObject()
            .put("login", login)
            .put("listsAfter", after ?: JSONObject.NULL)
        val json = post(USER_LISTS, variables) ?: return null
        val user = json.optJSONObject("data")?.optJSONObject("user") ?: return null
        return parseListsPage(user)
    }

    fun fetchListItems(listId: String, after: String? = null): StarListItemsPayload? {
        val variables = JSONObject()
            .put("listId", listId)
            .put("after", after ?: JSONObject.NULL)
        val json = post(LIST_ITEMS, variables) ?: return null
        val node = json.optJSONObject("data")?.optJSONObject("node") ?: return null
        val items = node.optJSONObject("items")
        return StarListItemsPayload(
            items = parseRepoNodes(items?.optJSONArray("nodes")),
            page = parsePageInfo(items)
        )
    }

    private fun post(query: String, variables: JSONObject = JSONObject()): JSONObject? {
        val bodyJson = requestBody(query, variables)
        val request = Request.Builder()
            .url(graphQlUrl)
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
        const val DEFAULT_GRAPHQL_URL = "https://api.github.com/graphql"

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
            query(${'$'}starredAfter: String, ${'$'}listsAfter: String) {
              viewer {
                login
                starredRepositories(first: 30, after: ${'$'}starredAfter, orderBy: {field: PUSHED_AT, direction: DESC}) {
                  pageInfo { hasNextPage endCursor }
                  nodes { $REPO_FIELDS }
                }
                lists(first: 32, after: ${'$'}listsAfter) {
                  pageInfo { hasNextPage endCursor }
                  nodes { id name slug items { totalCount } }
                }
              }
            }
        """.trimIndent()

        internal val USER_STARS_AND_LISTS = """
            query(${'$'}login: String!, ${'$'}starredAfter: String, ${'$'}listsAfter: String) {
              user(login: ${'$'}login) {
                login
                starredRepositories(first: 30, after: ${'$'}starredAfter, orderBy: {field: PUSHED_AT, direction: DESC}) {
                  pageInfo { hasNextPage endCursor }
                  nodes { $REPO_FIELDS }
                }
                lists(first: 32, after: ${'$'}listsAfter) {
                  pageInfo { hasNextPage endCursor }
                  nodes { id name slug items { totalCount } }
                }
              }
            }
        """.trimIndent()

        internal val VIEWER_STARRED = """
            query(${'$'}starredAfter: String) {
              viewer {
                starredRepositories(first: 30, after: ${'$'}starredAfter, orderBy: {field: PUSHED_AT, direction: DESC}) {
                  pageInfo { hasNextPage endCursor }
                  nodes { $REPO_FIELDS }
                }
              }
            }
        """.trimIndent()

        internal val USER_STARRED = """
            query(${'$'}login: String!, ${'$'}starredAfter: String) {
              user(login: ${'$'}login) {
                starredRepositories(first: 30, after: ${'$'}starredAfter, orderBy: {field: PUSHED_AT, direction: DESC}) {
                  pageInfo { hasNextPage endCursor }
                  nodes { $REPO_FIELDS }
                }
              }
            }
        """.trimIndent()

        internal val VIEWER_LISTS = """
            query(${'$'}listsAfter: String) {
              viewer {
                lists(first: 32, after: ${'$'}listsAfter) {
                  pageInfo { hasNextPage endCursor }
                  nodes { id name slug items { totalCount } }
                }
              }
            }
        """.trimIndent()

        internal val USER_LISTS = """
            query(${'$'}login: String!, ${'$'}listsAfter: String) {
              user(login: ${'$'}login) {
                lists(first: 32, after: ${'$'}listsAfter) {
                  pageInfo { hasNextPage endCursor }
                  nodes { id name slug items { totalCount } }
                }
              }
            }
        """.trimIndent()

        internal val LIST_ITEMS = """
            query(${'$'}listId: ID!, ${'$'}after: String) {
              node(id: ${'$'}listId) {
                ... on UserList {
                  items(first: 50, after: ${'$'}after) {
                    pageInfo { hasNextPage endCursor }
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
                lists = parseLists(user.optJSONObject("lists")?.optJSONArray("nodes")),
                starredPage = parsePageInfo(user.optJSONObject("starredRepositories")),
                listsPage = parsePageInfo(user.optJSONObject("lists"))
            )
        }

        fun parseStarredPage(user: JSONObject): StarredPagePayload {
            val connection = user.optJSONObject("starredRepositories")
            return StarredPagePayload(
                starred = parseRepoNodes(connection?.optJSONArray("nodes")),
                page = parsePageInfo(connection)
            )
        }

        fun parseListsPage(user: JSONObject): StarListsPagePayload {
            val connection = user.optJSONObject("lists")
            return StarListsPagePayload(
                lists = parseLists(connection?.optJSONArray("nodes")),
                page = parsePageInfo(connection)
            )
        }

        fun parsePageInfo(connection: JSONObject?): GraphQlPageInfo {
            val info = connection?.optJSONObject("pageInfo") ?: return GraphQlPageInfo()
            return GraphQlPageInfo(
                hasNextPage = info.optBoolean("hasNextPage"),
                endCursor = info.optString("endCursor").ifBlank { null }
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

        private fun cursorVariables(starredAfter: String?, listsAfter: String?): JSONObject {
            return JSONObject()
                .put("starredAfter", starredAfter ?: JSONObject.NULL)
                .put("listsAfter", listsAfter ?: JSONObject.NULL)
        }
    }
}
