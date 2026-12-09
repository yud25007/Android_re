package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec

/** 手机上的持久便签：Agent 可以把清单、备忘、待办写下来，跨会话保留。 */
class NotesTool(context: Context) : Tool {

    private val prefs = context.getSharedPreferences("agent_notes", Context.MODE_PRIVATE)

    override val spec = toolSpec(
        name = "notes",
        description = "读写本地便签（跨会话保留）。action = read 查看全部；write 用 key/value 覆盖一条；append 追加一行；delete 删除一条；clear 清空。",
        "action" to ToolSpec.Property("string", "read|write|append|delete|clear", listOf("read", "write", "append", "delete", "clear")),
        "key" to ToolSpec.Property("string", "便签名（write/append/delete 必填）", emptyList()),
        "value" to ToolSpec.Property("string", "内容（write/append 必填）", emptyList()),
        required = listOf("action"),
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String = when (args["action"]) {
        "write" -> {
            val key = args["key"]?.trim().orEmpty()
            if (key.isEmpty()) "错误：write 需要 key"
            else {
                prefs.edit().putString(key, args["value"].orEmpty()).apply()
                onChanged?.invoke()
                "已写入便签「$key」"
            }
        }
        "append" -> {
            val key = args["key"]?.trim().orEmpty()
            if (key.isEmpty()) "错误：append 需要 key"
            else {
                val old = prefs.getString(key, "").orEmpty()
                val value = args["value"].orEmpty()
                prefs.edit().putString(key, if (old.isEmpty()) value else "$old\n$value").apply()
                onChanged?.invoke()
                "已追加到便签「$key」"
            }
        }
        "delete" -> {
            val key = args["key"]?.trim().orEmpty()
            if (key.isEmpty()) "错误：delete 需要 key"
            else {
                prefs.edit().remove(key).apply()
                onChanged?.invoke()
                "已删除便签「$key」"
            }
        }
        "clear" -> {
            prefs.edit().clear().apply()
            onChanged?.invoke()
            "已清空全部便签"
        }
        else -> read()
    }

    /** 便签内容，供 UI 直接展示。 */
    fun read(): String {
        val all = prefs.all.filterKeys { !it.startsWith("_") }
        return if (all.isEmpty()) ""
        else all.entries.sortedBy { it.key }.joinToString("\n\n") { "【${it.key}】\n${it.value}" }
    }

    companion object {
        const val PREFS = "agent_notes"

        /** 便签变化通知，UI 订阅后刷新。 */
        var onChanged: (() -> Unit)? = null
    }
}
