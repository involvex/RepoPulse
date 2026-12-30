package dev.involvex

import dev.involvex.data.remote.GitHubGraphQlClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubGraphQlParserTest {

    @Test
    fun parsesStarredReposAndListsFromViewerPayload() {
        val user = JSONObject(
            """
            {
              "login": "involvex",
              "starredRepositories": {
                "nodes": [
                  {
                    "nameWithOwner": "square/okhttp",
                    "description": "HTTP client",
                    "url": "https://github.com/square/okhttp",
                    "stargazerCount": 45000,
                    "pushedAt": "2026-12-01T00:00:00Z",
                    "primaryLanguage": { "name": "Kotlin" },
                    "latestRelease": { "tagName": "v5.0.0", "publishedAt": "2026-11-01T00:00:00Z" }
                  }
                ]
              },
              "lists": {
                "nodes": [
                  { "id": "UL_1", "name": "Android", "slug": "android", "items": { "totalCount": 3 } }
                ]
              }
            }
            """.trimIndent()
        )

        val payload = GitHubGraphQlClient.parseUserStarsAndLists(user)
        assertEquals("involvex", payload.login)
        assertEquals(1, payload.starred.size)
        assertEquals("square/okhttp", payload.starred.first().fullName)
        assertEquals("v5.0.0", payload.starred.first().latestReleaseTag)
        assertEquals(1, payload.lists.size)
        assertEquals("Android", payload.lists.first().name)
        assertTrue(payload.lists.first().itemCount == 3)
    }

    @Test
    fun userAndListQueriesUseGraphQlVariables() {
        assertTrue(GitHubGraphQlClient.USER_STARS_AND_LISTS.contains("\$login"))
        assertTrue(GitHubGraphQlClient.USER_STARS_AND_LISTS.contains("user(login: \$login)"))
        assertTrue(GitHubGraphQlClient.LIST_ITEMS.contains("\$listId"))
        assertTrue(GitHubGraphQlClient.LIST_ITEMS.contains("node(id: \$listId)"))
        assertTrue(!GitHubGraphQlClient.USER_STARS_AND_LISTS.contains("user(login: \""))
        assertTrue(!GitHubGraphQlClient.LIST_ITEMS.contains("node(id: \""))
    }

    @Test
    fun requestBodyKeepsUntrustedValuesInVariables() {
        val login = "octo\"cat\\nadmin"
        val listId = "UL_1\"} extra"
        val userBody = JSONObject(
            GitHubGraphQlClient.requestBody(
                GitHubGraphQlClient.USER_STARS_AND_LISTS,
                JSONObject().put("login", login)
            )
        )
        val listBody = JSONObject(
            GitHubGraphQlClient.requestBody(
                GitHubGraphQlClient.LIST_ITEMS,
                JSONObject().put("listId", listId)
            )
        )

        assertEquals(login, userBody.getJSONObject("variables").getString("login"))
        assertEquals(listId, listBody.getJSONObject("variables").getString("listId"))
        assertTrue(!userBody.getString("query").contains(login))
        assertTrue(!listBody.getString("query").contains(listId))
    }
}
