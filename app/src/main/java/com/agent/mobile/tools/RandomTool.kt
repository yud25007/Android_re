package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec
import java.security.SecureRandom

class RandomTool : Tool {
    private val rnd = SecureRandom()

    override val spec = toolSpec(
        name = "random",
        description = "生成随机数或做随机选择。kind = number 时在 [min,max] 取整数随机数；kind = pick 时从 items 里随机挑一个（逗号分隔）。",
        "kind" to ToolSpec.Property("string", "number 或 pick"),
        "min" to ToolSpec.Property("string", "最小值（含）", emptyList()),
        "max" to ToolSpec.Property("string", "最大值（含）", emptyList()),
        "items" to ToolSpec.Property("string", "候选项，逗号分隔", emptyList()),
        required = listOf("kind"),
    )

    override suspend fun run(ctx: Context, args: Map<String, String>): String = when (args["kind"]) {
        "pick" -> {
            val items = args["items"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            if (items.isEmpty()) "错误：items 为空" else "从 ${items.joinToString("、")} 中随机选中：${items[rnd.nextInt(items.size)]}"
        }
        else -> {
            val min = args["min"]?.toIntOrNull() ?: 1
            val max = args["max"]?.toIntOrNull() ?: 100
            val lo = minOf(min, max); val hi = maxOf(min, max)
            "随机整数（$lo..$hi）：${rnd.nextInt(hi - lo + 1) + lo}"
        }
    }
}
