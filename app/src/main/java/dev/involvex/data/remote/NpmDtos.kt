package dev.involvex.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class NpmSearchResponseDto(
    @Json(name = "objects") val objects: List<NpmSearchObjectDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class NpmSearchObjectDto(
    @Json(name = "package") val pkg: NpmPackageSummaryDto = NpmPackageSummaryDto()
)

@JsonClass(generateAdapter = true)
data class NpmLinksDto(
    @Json(name = "npm") val npm: String? = null,
    @Json(name = "repository") val repository: String? = null,
    @Json(name = "homepage") val homepage: String? = null
)

@JsonClass(generateAdapter = true)
data class NpmPackageSummaryDto(
    @Json(name = "name") val name: String = "",
    @Json(name = "scope") val scope: String? = null,
    @Json(name = "version") val version: String = "",
    @Json(name = "description") val description: String? = null,
    @Json(name = "keywords") val keywords: List<String>? = null,
    @Json(name = "links") val links: NpmLinksDto? = null
)

@JsonClass(generateAdapter = true)
data class NpmDistTagsDto(
    @Json(name = "latest") val latest: String? = null
)

@JsonClass(generateAdapter = true)
data class NpmPackageDetailDto(
    @Json(name = "name") val name: String = "",
    @Json(name = "description") val description: String? = null,
    @Json(name = "dist-tags") val distTags: NpmDistTagsDto? = null,
    @Json(name = "keywords") val keywords: List<String>? = null,
    @Json(name = "homepage") val homepage: String? = null,
    @Json(name = "license") val license: String? = null,
    @Json(name = "readme") val readme: String? = null
)

@JsonClass(generateAdapter = true)
data class NpmDownloadPointDto(
    @Json(name = "downloads") val downloads: Long = 0,
    @Json(name = "start") val start: String? = null,
    @Json(name = "end") val end: String? = null,
    @Json(name = "package") val pkg: String? = null
)

@JsonClass(generateAdapter = true)
data class NpmDownloadDayDto(
    @Json(name = "day") val day: String = "",
    @Json(name = "downloads") val downloads: Long = 0
)

@JsonClass(generateAdapter = true)
data class NpmDownloadRangeDto(
    @Json(name = "downloads") val downloads: List<NpmDownloadDayDto> = emptyList(),
    @Json(name = "package") val pkg: String? = null
)
