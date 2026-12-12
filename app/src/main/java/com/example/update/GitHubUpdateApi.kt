package com.example.update

import androidx.annotation.Keep
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers

@Keep
@JsonClass(generateAdapter = true)
data class GitHubReleaseResponse(
    @Json(name = "tag_name") val tagName: String = "",
    @Json(name = "name") val name: String? = null,
    @Json(name = "body") val body: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    @Json(name = "assets") val assets: List<GitHubReleaseAsset> = emptyList()
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubReleaseAsset(
    @Json(name = "name") val name: String = "",
    @Json(name = "browser_download_url") val browserDownloadUrl: String = "",
    @Json(name = "size") val size: Long = 0L,
    @Json(name = "content_type") val contentType: String? = null,
    @Json(name = "digest") val digest: String? = null
)

interface GitHubUpdateApi {
    @Headers(
        "Accept: application/vnd.github+json",
        "User-Agent: MassPDF-Android"
    )
    @GET("repos/bimofakot/mass-pdf/releases/latest")
    suspend fun getLatestRelease(
        @Header("If-None-Match") ifNoneMatch: String? = null
    ): Response<GitHubReleaseResponse>
}
