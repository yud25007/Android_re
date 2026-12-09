package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Open-Meteo：免费、无需 key，支持城市名 geocoding + WMO 天气码。 */
class WeatherTool : Tool {
    override val spec = toolSpec(
        name = "weather",
        description = "查询天气（Open-Meteo，无需 key）。city 传城市名（中英文都可，如「北京」、\"Tokyo\"）；days 传 1-7 天预报天数，默认 1。",
        "city" to ToolSpec.Property("string", "城市名"),
        "days" to ToolSpec.Property("string", "预报天数 1-7", emptyList()),
        required = listOf("city"),
    )

    private val codes = mapOf(
        0 to "晴", 1 to "大致晴朗", 2 to "局部多云", 3 to "阴",
        45 to "雾", 48 to "雾凇",
        51 to "毛毛雨", 53 to "小雨", 55 to "浓毛毛雨",
        56 to "冻毛毛雨", 57 to "强冻毛毛雨",
        61 to "小雨", 63 to "中雨", 65 to "大雨",
        66 to "冻雨", 67 to "强冻雨",
        71 to "小雪", 73 to "中雪", 75 to "大雪", 77 to "米雪",
        80 to "小阵雨", 81 to "中阵雨", 82 to "强阵雨",
        85 to "小阵雪", 86 to "大阵雪",
        95 to "雷阵雨", 96 to "雷阵雨伴小冰雹", 99 to "雷阵雨伴大冰雹",
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String = withContext(Dispatchers.IO) {
        val city = args["city"]?.trim() ?: return@withContext "错误：缺少 city"
        val days = (args["days"]?.toIntOrNull() ?: 1).coerceIn(1, 7)

        val geoText = get("https://geocoding-api.open-meteo.com/v1/search?name=${url(city)}&count=1&language=zh")
            ?: return@withContext "错误：geocoding 请求失败"
        val results = JSONObject(geoText).optJSONArray("results")
            ?: return@withContext "找不到城市「$city」"
        val place = results.getJSONObject(0)
        val name = place.optString("name", city)
        val admin = place.optString("admin1", "")
        val country = place.optString("country", "")
        val lat = place.getDouble("latitude")
        val lon = place.getDouble("longitude")

        val wx = get(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,wind_speed_10m,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=auto&forecast_days=$days"
        ) ?: return@withContext "错误：天气请求失败"
        val o = JSONObject(wx)
        val cur = o.getJSONObject("current")
        val daily = o.getJSONObject("daily")
        val where = listOf(name, admin, country).filter { it.isNotBlank() }.joinToString(" · ")

        buildString {
            appendLine("地点 $where ($lat,$lon)")
            appendLine("现在：${codes[cur.optInt("weather_code")] ?: "未知"} ${cur.getDouble("temperature_2m")}°C，体感 ${cur.getDouble("apparent_temperature")}°C")
            append("湿度 ${cur.optInt("relative_humidity_2m")}%，降水 ${cur.optDouble("precipitation")}mm，风速 ${cur.optDouble("wind_speed_10m")}km/h")
            val dates = daily.optJSONArray("time") ?: return@buildString
            for (i in 0 until minOf(dates.length(), days)) {
                val c = daily.optJSONArray("weather_code")?.optInt(i) ?: -1
                val max = daily.optJSONArray("temperature_2m_max")?.optDouble(i)
                val min = daily.optJSONArray("temperature_2m_min")?.optDouble(i)
                val pop = daily.optJSONArray("precipitation_probability_max")?.optInt(i)
                append("\n${dates.optString(i)}：${codes[c] ?: "未知"} ${min}~${max}°C，降水概率 ${pop}%")
            }
        }
    }

    private fun get(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("User-Agent", "MobileAgent/1.0")
        }
        conn.inputStream.bufferedReader().use { it.readText() }
    }.getOrNull()

    private fun url(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}
