package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** DuckDuckGo Instant Answer：免 key 的网页检索，拿摘要与标题链接。 */
class WebSearchTool : Tool {
    override val spec = toolSpec(
        name = "web_search",
        description = "联网搜索（DuckDuckGo，无需 key）。query 传关键词，返回标题、摘要与链接列表。适合查时事、事实类问题。",
        "query" to ToolSpec.Property("string", "搜索词"),
        "count" to ToolSpec.Property("string", "返回条数 1-8", emptyList()),
        required = listOf("query"),
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String = withContext(Dispatchers.IO) {
        val q = args["query"]?.trim() ?: return@withContext "错误：缺少 query"
        val count = (args["count"]?.toIntOrNull() ?: 5).coerceIn(1, 8)
        val raw = runCatching {
            val conn = (URL("https://api.duckduckgo.com/?q=${enc(q)}&format=json&no_html=1&skip_disambig=1")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("User-Agent", "MobileAgent/1.0")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        }.getOrElse { return@withContext "错误：搜索失败（${it.message}）" }

        val o = JSONObject(raw)
        val sb = StringBuilder()
        fun emit(title: String, snippet: String, link: String = "") {
            sb.append("· $title")
            if (snippet.isNotBlank()) sb.append(" — ${snippet.take(220)}")
            if (link.isNotBlank()) sb.append(" ($link)")
            sb.append('\n')
        }

        o.optString("AbstractText", "").takeIf { it.isNotBlank() }?.let {
            emit(o.optString("Heading", q), it, o.optString("AbstractURL", ""))
        }
        o.optJSONArray("AbstractSource")?.let {
            if (sb.isEmpty()) emit(o.optString("Heading", q), o.optString("AbstractText", ""), o.optString("AbstractURL", ""))
        }
        o.optString("Definition", "").takeIf { it.isNotBlank() }?.let { emit("定义", it) }
        o.optString("Answer", "").takeIf { it.isNotBlank() }?.let { emit("答案", it) }

        val related = o.optJSONArray("RelatedTopics")
        var n = 0
        if (related != null) {
            for (i in 0 until related.length()) {
                if (n >= count) break
                val item = related.opt(i)
                when {
                    item is JSONObject && item.has("Topics") -> {
                        val topics = item.getJSONArray("Topics")
                        for (j in 0 until topics.length()) {
                            if (n >= count) break
                            val t = topics.optJSONObject(j) ?: continue
                            emit(t.optString("Text", "").substringBefore(" - "), t.optString("Text", ""), t.optString("FirstURL", ""))
                            n++
                        }
                    }
                    item is JSONObject -> {
                        emit(item.optString("Text", "").substringBefore(" - "), item.optString("Text", ""), item.optString("FirstURL", ""))
                        n++
                    }
                }
            }
        }
        if (sb.isBlank()) "「$q」没有拿到结果，可换个说法或让模型直接作答。" else sb.toString().trim()
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
