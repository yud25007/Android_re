package com.agent.mobile.tools

import android.content.Context
import com.agent.mobile.data.ToolSpec

/** 单个工具：声明 + 执行。返回值是喂回给模型的文本。 */
interface Tool {
    val spec: ToolSpec
    suspend fun run(ctx: Context, args: Map<String, String>): String
}

/** 构造 ToolSpec，减少模板代码。 */
fun toolSpec(
    name: String,
    description: String,
    vararg params: Pair<String, ToolSpec.Property>,
    required: List<String> = emptyList(),
): ToolSpec = ToolSpec(
    name = name,
    description = description,
    parameters = ToolSpec.Parameters(
        type = "object",
        properties = params.toMap(),
        required = required.ifEmpty { params.map { it.first } },
    ),
)
