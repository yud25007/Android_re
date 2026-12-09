package com.agent.mobile.tools

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * 每条消息发送前自动联网抓一份"此刻的现实"：城市天气 + 技术热点。
 * 抓不到就静默降级——不打断对话，也不留错误痕迹。
 */
class WebContext(private val ctx: Context) {

    private val weather = WeatherTool()
    private val news = NewsFeedTool()

    suspend fun fetch(city: String): String = coroutineScope {
        val weatherJob = async { runCatching { weather.run(ctx, mapOf("city" to city, "days" to "1")) }.getOrNull() }
        val newsJob = async { runCatching { news.run(ctx, mapOf("limit" to "5")) }.getOrNull() }
        val parts = listOf(weatherJob.await(), newsJob.await())
            .filterNotNull()
            .filter { it.isNotBlank() && !it.startsWith("错误") }
        if (parts.isEmpty()) "" else "【自动联网抓取的实时信息】\n${parts.joinToString("\n\n")}"
    }
}
