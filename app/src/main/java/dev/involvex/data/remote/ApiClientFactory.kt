package dev.involvex.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class ApiClientFactory(
    private val tokenProvider: () -> String?,
    private val onRateLimitUpdated: (remaining: Int, limit: Int, resetEpochSeconds: Long) -> Unit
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
            .baseUrl("https://api.github.com/")
            .client(githubClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubApiService::class.java)
    }

    val gitHubGraphQl: GitHubGraphQlClient by lazy {
        GitHubGraphQlClient(githubClient)
    }

    val npmRegistryApi: NpmRegistryService by lazy {
        Retrofit.Builder()
            .baseUrl("https://registry.npmjs.org/")
            .client(npmClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(NpmRegistryService::class.java)
    }

    val npmDownloadsApi: NpmDownloadsService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.npmjs.org/")
            .client(npmClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(NpmDownloadsService::class.java)
    }
}
