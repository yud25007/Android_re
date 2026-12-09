package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * 读 RSS/Atom 头条，给 agent 一份"现在网上在说什么"。
 * 用正则而不是 DOM：CDATA 标题、Atom 的 href 属性都更稳，也不会被 DTD 卡住。
 */
class NewsFeedTool : Tool {

    override val spec = toolSpec(
        name = "news_feed",
        description = "读取订阅源的头条列表。source 可选 hn（Hacker News，默认）；limit 条数，默认 8。用于了解时事热点。",
        "source" to ToolSpec.Property("string", "hn 等", emptyList()),
        "limit" to ToolSpec.Property("string", "条数，默认 8", emptyList()),
        required = emptyList(),
    )

    private val sources = linkedMapOf(
        "hn" to "https://hnrss.org/frontpage",
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String = withContext(Dispatchers.IO) {
        val key = args["source"]?.trim()?.lowercase() ?: "hn"
        val url = sources[key] ?: return@withContext "错误：未知 source「$key」，可用：${sources.keys.joinToString()}"
        val limit = (args["limit"]?.toIntOrNull() ?: 8).coerceIn(1, 20)

        val xml = runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 25000
                setRequestProperty("User-Agent", "MobileAgent/1.0")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { return@withContext "错误：拉取失败（${it.message ?: it.javaClass.simpleName}）" }

        val items = parse(xml, limit)
        if (items.isEmpty()) "「$key」没有取到条目"
        else items.joinToString("\n") { (title, link) -> if (link.isBlank()) "· $title" else "· $title\n  $link" }
    }

    companion object {
        private val BLOCKS = Regex("(?is)<(?:item|entry)[>\\s].*?</(?:item|entry)>")
        private val TITLE_CDATA = Regex("(?is)<title[^>]*>\\s*<!\\[CDATA\\[(.*?)\\]\\]>\\s*</title>")
        private val TITLE_PLAIN = Regex("(?is)<title[^>]*>(.*?)</title>")
        private val LINK = Regex("(?is)<link[^>]*>(.*?)</link>")
        private val HREF = Regex("(?is)<link[^>]*href=\"([^\"]+)\"")
        private val NUM_REF = Regex("&#(\\d+);")

        /** 解析 RSS 2.0 / Atom。测试可直接调用。 */
        fun parse(xml: String, limit: Int): List<Pair<String, String>> =
            BLOCKS.findAll(xml).mapNotNull { block ->
                val body = block.value
                val rawTitle = TITLE_CDATA.find(body)?.groupValues?.get(1)
                    ?: TITLE_PLAIN.find(body)?.groupValues?.get(1)
                    ?: return@mapNotNull null
                val rawLink = (LINK.find(body) ?: HREF.find(body))?.groupValues?.get(1)
                decode(rawTitle).trim() to decode(rawLink.orEmpty()).trim()
            }.filter { it.first.isNotEmpty() }.take(limit).toList()

        private fun decode(text: String): String {
            var out = text
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
            while (true) {
                val m = NUM_REF.find(out) ?: break
                val ch = m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: break
                out = out.replaceRange(m.range, ch)
            }
            return out
        }
    }
}
