package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** 抓网页正文：HTML → 纯文本，去掉 script/style/标签，截断到模型能吃的长度。 */
class WebFetchTool : Tool {

    override val spec = toolSpec(
        name = "web_fetch",
        description = "抓取一个网页的正文（去掉 HTML 标签）。url 传完整链接。适合读文档、公告、文章原文。",
        "url" to ToolSpec.Property("string", "完整 URL，含 https://"),
        "maxChars" to ToolSpec.Property("string", "最多返回多少字符，默认 4000", emptyList()),
        required = listOf("url"),
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String = withContext(Dispatchers.IO) {
        val url = args["url"]?.trim().orEmpty()
        if (url.isEmpty()) return@withContext "错误：缺少 url"
        val limit = (args["maxChars"]?.toIntOrNull() ?: 4000).coerceIn(500, 20000)

        val html = runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 25000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { return@withContext "错误：抓取失败（${it.message ?: it.javaClass.simpleName}）" }

        val text = toText(html).trim()
        when {
            text.isEmpty() -> "「$url」没有取到正文（可能是纯 JS 渲染的页面）"
            text.length <= limit -> text
            else -> text.take(limit) + "\n…（已截断，共 ${text.length} 字符）"
        }
    }

    companion object {
        private const val UA = "Mozilla/5.0 (Linux; Android) MobileAgent/1.0"
        private val SPACES = Regex("\\s+")   // 空白与不换行空格
        private val BLANK_LINES = Regex("\n{3,}")
        private val NUM_REF = Regex("&#(\\d+);")

        /** HTML → 纯文本。测试可直接调用。 */
        fun toText(html: String): String {
            val noScript = html.replace(SCRIPTS, " ")
            val noTags = noScript.replace(TAG_BREAKS, "\n").replace(ANY_TAG, " ")
            return decodeEntities(noTags)
                .replace(SPACES, " ")
                .replace(BLANK_LINES, "\n\n")
                .trim()
        }

        private fun decodeEntities(text: String): String {
            var out = text
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&nbsp;", " ")
            while (true) {
                val m = NUM_REF.find(out) ?: break
                val ch = m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: break
                out = out.replaceRange(m.range, ch)
            }
            return out
        }

        private val SCRIPTS = Regex("(?is)<(script|style|noscript|svg|head)[^>]*>.*?</\\1>")
        private val TAG_BREAKS = Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</tr>|</h[1-6]>")
        private val ANY_TAG = Regex("(?s)<[^>]+>")
    }
}
