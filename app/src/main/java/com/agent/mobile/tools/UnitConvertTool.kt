package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec

/** 长度 / 重量 / 温度 / 数据 换算，避免模型手算出错。 */
class UnitConvertTool : Tool {
    override val spec = toolSpec(
        name = "unit_convert",
        description = "单位换算。category 取 length|weight|temperature|data；from、to 为单位名（如 km、m、mile、kg、lb、c、f、kb、mb）。",
        "category" to ToolSpec.Property("string", "length|weight|temperature|data"),
        "value" to ToolSpec.Property("string", "数值"),
        "from" to ToolSpec.Property("string", "源单位"),
        "to" to ToolSpec.Property("string", "目标单位"),
    )

    private val length = mapOf("nm" to 1e-9, "um" to 1e-6, "mm" to 1e-3, "cm" to 1e-2, "m" to 1.0, "km" to 1e3,
        "in" to 0.0254, "inch" to 0.0254, "ft" to 0.3048, "yd" to 0.9144, "mi" to 1609.344, "mile" to 1609.344, "nmi" to 1852.0)
    private val weight = mapOf("mg" to 1e-6, "g" to 1e-3, "kg" to 1.0, "t" to 1e3, "oz" to 0.028349523125,
        "lb" to 0.45359237, "jin" to 0.5, "斤" to 0.5, "liang" to 0.05)
    private val data = mapOf("b" to 1.0, "bit" to 1.0, "kb" to 1e3, "mb" to 1e6, "gb" to 1e9, "tb" to 1e12)

    override suspend fun run(ctx: Context, args: Map<String, String>): String {
        val value = args["value"]?.toDoubleOrNull() ?: return "错误：value 不是数字"
        val from = args["from"]?.lowercase()?.trim().orEmpty()
        val to = args["to"]?.lowercase()?.trim().orEmpty()
        require(from.isNotEmpty() && to.isNotEmpty()) { "缺少 from / to" }
        val category = args["category"]?.lowercase()?.trim().orEmpty().ifBlank { detect(from, to) }
        val result = when (category) {
            "temperature", "temp" -> {
                val c = when (from) { "c", "celsius", "℃" -> value; "f", "fahrenheit", "℉" -> (value - 32) / 1.8; "k", "kelvin" -> value - 273.15; else -> error("未知温度单位 $from") }
                when (to) { "c", "celsius", "℃" -> c; "f", "fahrenheit", "℉" -> c * 1.8 + 32; "k", "kelvin" -> c + 273.15; else -> error("未知温度单位 $to") }
            }
            else -> {
                val table = when (args["category"]?.lowercase()) {
                    "length", "len" -> length
                    "weight", "mass" -> weight
                    "data" -> data
                    else -> error("未知类别 $category，可选 length|weight|temperature|data（省略 category 时自动判断）")
                }
                val f = table[from] ?: error("未知单位 $from，可用：${table.keys.joinToString()}")
                val t = table[to] ?: error("未知单位 $to，可用：${table.keys.joinToString()}")
                value * f / t
            }
        }
        val out = if (result == result.toLong().toDouble()) result.toLong().toString() else "%.6g".format(result)
        return "$value $from = $out $to"
    }

    /** category 省略时按单位表推断。 */
    private fun detect(from: String, to: String): String {
        val f = from.lowercase(); val t = to.lowercase()
        val temps = setOf("c", "f", "k", "celsius", "fahrenheit", "kelvin")
        return when {
            f in temps || t in temps -> "temperature"
            length.keys.any { it == f || it == t } -> "length"
            weight.keys.any { it == f || it == t } -> "weight"
            data.keys.any { it == f || it == t } -> "data"
            else -> "未知单位 $from / $to"
        }
    }
}
