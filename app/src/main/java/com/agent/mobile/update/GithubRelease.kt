package com.agent.mobile.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** GitHub Releases API 的 /releases/latest 响应（只取用得上的字段）。 */
@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val prerelease: Boolean = false,
    val body: String = "",
    val assets: List<GithubAsset> = emptyList(),
    @SerialName("published_at") val publishedAt: String = "",
)

@Serializable
data class GithubAsset(
    val id: Long = 0,
    val name: String = "",
    @SerialName("browser_download_url") val url: String = "",
    val size: Long = 0,
)

/** 一次可用的更新。 */
data class UpdateInfo(
    val tagName: String,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val release: GithubRelease,
)
