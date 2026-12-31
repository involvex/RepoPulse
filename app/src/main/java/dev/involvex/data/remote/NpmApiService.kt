package dev.involvex.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface NpmRegistryService {
    @GET("-/v1/search")
    suspend fun searchPackages(
        @Query("text") text: String,
        @Query("size") size: Int = 20,
        @Query("from") from: Int = 0
    ): Response<NpmSearchResponseDto>

    @GET("{packageName}")
    suspend fun getPackage(
        @Path("packageName", encoded = true) packageName: String
    ): Response<NpmPackageDetailDto>
}

interface NpmDownloadsService {
    @GET("downloads/point/last-week/{packageName}")
    suspend fun getLastWeekDownloads(
        @Path("packageName", encoded = true) packageName: String
    ): Response<NpmDownloadPointDto>

    @GET("downloads/range/last-week/{packageName}")
    suspend fun getLastWeekRange(
        @Path("packageName", encoded = true) packageName: String
    ): Response<NpmDownloadRangeDto>
}
