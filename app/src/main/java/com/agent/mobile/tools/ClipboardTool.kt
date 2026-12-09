package com.agent.mobile.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.agent.mobile.data.ToolSpec

class ClipboardTool(context: Context) : Tool {

    private val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    override val spec = toolSpec(
        name = "clipboard",
        description = "读写系统剪贴板。action = read 读取当前内容；write 用 text 写入剪贴板。",
        "action" to ToolSpec.Property("string", "read|write", listOf("read", "write")),
        "text" to ToolSpec.Property("string", "要写入的文本（write 必填）", emptyList()),
        required = listOf("action"),
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String = when (args["action"]) {
        "write" -> {
            val t = args["text"] ?: return "错误：write 需要 text"
            cm?.setPrimaryClip(ClipData.newPlainText("agent", t))
            "已复制到剪贴板（${t.length} 字符）"
        }
        else -> {
            val clip = cm?.primaryClip
            val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(ctx).toString() else ""
            if (text.isBlank()) "剪贴板为空" else "剪贴板内容：$text"
        }
    }
}
