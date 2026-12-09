package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ToolRegistry(private val context: Context) {

    private val notes = NotesTool(context)

    private val tools: List<Tool> = listOf(
        DateTimeTool(),
        CalculatorTool(),
        RandomTool(),
        UnitConvertTool(),
        TextTool(),
        notes,
        DeviceInfoTool(),
        ClipboardTool(context),
        WeatherTool(),
        WebSearchTool(),
        WebFetchTool(),
        NewsFeedTool(),
    )

    private val web = WebContext(context)

    val specs: List<ToolSpec> get() = tools.map { it.spec }

    /** 读取便签内容（UI 用）。 */
    fun readNotes(): String = notes.read()

    /** 联网自动抓取：天气 + 热点，给每条消息注入实时上下文。 */
    suspend fun fetchLiveContext(city: String): String = web.fetch(city)

    /** 执行；找不到工具或抛异常都转成模型可读的错误文本。 */
    suspend fun execute(name: String, args: Map<String, String>): String {
        val tool = tools.firstOrNull { it.spec.name == name }
            ?: return "错误：没有名为 $name 的工具。可用工具：${tools.joinToString { it.spec.name }}"
        return runCatching { tool.run(context, args) }
            .fold(onSuccess = { it }, onFailure = { "错误：${it.message ?: it.javaClass.simpleName}" })
    }

    /** 把工具调用的 arguments JSON 解析成扁平的字符串 Map。 */
    companion object {
        fun parseArgs(json: String): Map<String, String> = runCatching {
            (Json.parseToJsonElement(json.ifBlank { "{}" }) as? JsonObject ?: JsonObject(emptyMap()))
                .mapNotNull { (k, v) ->
                    val s = when (v) {
                        is JsonNull -> null
                        is JsonPrimitive -> v.content
                        else -> v.toString()
                    }
                    s?.let { k to it }
                }
                .toMap()
        }.getOrDefault(emptyMap())
    }
}
