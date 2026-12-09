package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec

class TextTool : Tool {
    override val spec = toolSpec(
        name = "text_stats",
        description = "统计文本：字符数、非空白字符数、词数（按空白与中英文标点切分）、行数。",
        "text" to ToolSpec.Property("string", "待统计文本"),
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String {
        val t = args["text"] ?: return "错误：缺少 text"
        val lines = t.lines().count { true }
        val nonSpace = t.count { !it.isWhitespace() }
        val words = t.split(Regex("[\\s,，。.;；:：!！?？、\"'()\\[\\]{}]+")).count { it.isNotBlank() }
        return "字符 ${t.length}，非空白 $nonSpace，词 $words，行 $lines"
    }
}
