package dev.involvex.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class ApiClientFactory(
    private val tokenProvider: () -> String?,
    private val onRateLimitUpdated: (remaining: Int, limit: Int, resetEpochSeconds: Long) -> Unit,
    private val gitHubBaseUrl: String = DEFAULT_GITHUB_BASE_URL,
    private val npmRegistryBaseUrl: String = DEFAULT_NPM_REGISTRY_BASE_URL,
    private val npmDownloadsBaseUrl: String = DEFAULT_NPM_DOWNLOADS_BASE_URL,
    private val gitHubGraphQlUrl: String = GitHubGraphQlClient.DEFAULT_GRAPHQL_URL
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val githubClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val original = chain.request()
            val builder = original.newBuilder()
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "RepoPulse-Android")

            if (original.header("Authorization") == null) {
                val token = tokenProvider()
                if (!token.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $token")
                }
            }

            val response = chain.proceed(builder.build())
            val remaining = response.header("x-ratelimit-remaining")?.toIntOrNull()
            val limit = response.header("x-ratelimit-limit")?.toIntOrNull()
            val reset = response.header("x-ratelimit-reset")?.toLongOrNull()
            if (remaining != null && limit != null) {
                onRateLimitUpdated(remaining, limit, reset ?: 0L)
            }
            response
        }
        .build()

    private val npmClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "RepoPulse-Android")
                .build()
            chain.proceed(req)
        }
        .build()

    val gitHubApi: GitHubApiService by lazy {
        Retrofit.Builder()
            .baseUrl(gitHubBaseUrl)
            .client(githubClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubApiService::class.java)
    }

    val gitHubGraphQl: GitHubGraphQlClient by lazy {
        GitHubGraphQlClient(githubClient, gitHubGraphQlUrl)
    }

    val npmRegistryApi: NpmRegistryService by lazy {
        Retrofit.Builder()
            .baseUrl(npmRegistryBaseUrl)
            .client(npmClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(NpmRegistryService::class.java)
    }

    val npmDownloadsApi: NpmDownloadsService by lazy {
        Retrofit.Builder()
            .baseUrl(npmDownloadsBaseUrl)
            .client(npmClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(NpmDownloadsService::class.java)
    }

    companion object {
        const val DEFAULT_GITHUB_BASE_URL = "https://api.github.com/"
        const val DEFAULT_NPM_REGISTRY_BASE_URL = "https://registry.npmjs.org/"
        const val DEFAULT_NPM_DOWNLOADS_BASE_URL = "https://api.npmjs.org/"
    }
}
