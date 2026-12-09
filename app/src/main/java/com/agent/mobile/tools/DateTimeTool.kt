package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class DateTimeTool : Tool {
    override val spec = toolSpec(
        name = "current_datetime",
        description = "获取当前日期时间。tz 传 IANA 时区名（如 Asia/Shanghai、UTC），默认设备时区。",
        "tz" to ToolSpec.Property("string", "IANA 时区名", emptyList()),
        required = emptyList(),
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String {
        val zone = args["tz"]?.takeIf { it.isNotBlank() }?.let { TimeZone.getTimeZone(it) } ?: TimeZone.getDefault()
        val tz = if (zone.id == "GMT" && args["tz"] != null) "（未知时区，已按 GMT）" else ""
        val now = Date()
        val local = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).apply { timeZone = zone }.format(now)
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply { timeZone = zone }.format(now)
        val weekday = SimpleDateFormat("EEEE", Locale.CHINA).apply { timeZone = zone }.format(now)
        return "当前时间：$local $weekday$tz (ISO: $iso)，时区 ${zone.id}，Unix 秒 ${now.time / 1000}"
    }
}
