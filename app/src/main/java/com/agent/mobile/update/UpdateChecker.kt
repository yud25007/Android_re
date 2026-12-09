package com.agent.mobile.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 从 GitHub Releases 取最新版。约定 release asset 里放一个名为 agent.apk 的文件，
 * 没有就取第一个 .apk。
 */
class UpdateChecker(
    private val owner: String = DEFAULT_OWNER,
    private val repo: String = DEFAULT_REPO,
) {

    constructor(spec: String) : this(
        owner = spec.substringBefore('/', DEFAULT_OWNER),
        repo = spec.substringAfter('/', DEFAULT_REPO),
    )

    private val json = Json { ignoreUnknownKeys = true }

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val apiPath: String get() = "https://api.github.com/repos/$owner/$repo/releases/latest"

    suspend fun check(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(apiPath)
                .addHeader("Accept", "application/vnd.github+json")
                .build()
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}" + if (response.code == 404) "（仓库还没有 release）" else "")
                }
                val release = json.decodeFromString(GithubRelease.serializer(), body)
                val asset = release.assets.firstOrNull { it.name.endsWith(".apk", true) }
                    ?: error("release 里没有 apk 附件")
                UpdateInfo(
                    tagName = release.tagName,
                    title = release.name.ifBlank { release.tagName },
                    notes = release.body.ifBlank { "（无更新说明）" },
                    apkUrl = asset.url,
                    sizeBytes = asset.size,
                    release = release,
                )
            }
        }
    }

    /** 直接下载指定 URL 到目标文件，回调进度（0f..1f）。返回字节数。 */
    suspend fun download(url: String, target: java.io.File, onProgress: (Float) -> Unit = {}): Long =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).build()
            http.newCall(request).execute().use { response ->
                require(response.isSuccessful) { "下载失败：HTTP ${response.code}" }
                val body = response.body ?: error("空响应体")
                val total = if (body.contentLength() > 0) body.contentLength() else -1L
                var written = 0L
                target.outputStream().buffered(64 * 1024).use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            written += n
                            if (total > 0) onProgress(written.toFloat() / total)
                        }
                    }
                }
                if (total > 0) onProgress(1f)
                written
            }
        }

    companion object {
        // 改成你自己的仓库即可
        const val DEFAULT_OWNER = "dong"
        const val DEFAULT_REPO = "Android_re"
    }
}
