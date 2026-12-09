package com.agent.mobile.agent

import android.content.Context
import com.agent.mobile.data.ChatMessage
import com.agent.mobile.data.Role
import com.agent.mobile.data.ToolCall
import com.agent.mobile.data.ToolSpec
import com.agent.mobile.net.ChatRequest
import com.agent.mobile.net.Delta
import com.agent.mobile.net.OpenAiClient
import com.agent.mobile.net.WireMessage
import com.agent.mobile.net.WireToolCall
import com.agent.mobile.net.WireFunction
import com.agent.mobile.tools.ToolRegistry
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import java.util.UUID

/** 运行状态回调，供 UI 渲染流式文本与工具执行卡片。 */
interface AgentSink {
    fun onStepStart(step: Int)
    fun onTextDelta(convId: String, delta: String)
    fun onToolCall(convId: String, call: ToolCall)
    fun onToolResult(convId: String, call: ToolCall)
    fun onAssistantMessage(convId: String, message: ChatMessage)
    fun onError(convId: String, message: String)
}

class Agent(
    private val client: AgentClient = OpenAiClient(),
    private val registry: ToolRegistry,
) {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 跑一轮完整的 agent 循环：
     * 模型 → (tool_calls → 执行 → 回填 tool 消息 → 再问模型) × maxSteps → 最终文本。
     */
    suspend fun run(
        ctx: Context,
        convId: String,
        history: List<ChatMessage>,
        settings: com.agent.mobile.data.Settings,
        tools: List<ToolSpec>,
        sink: AgentSink,
    ): Result<String> = runWith(client, ctx, convId, history, settings, tools, sink)

    /** 可注入 client 的入口，测试用。 */
    suspend fun runWith(
        client: AgentClient,
        ctx: Context,
        convId: String,
        history: List<ChatMessage>,
        settings: com.agent.mobile.data.Settings,
        tools: List<ToolSpec>,
        sink: AgentSink,
    ): Result<String> {
        val wire = history.map { it.toWire() }.toMutableList()
        var lastText = ""
        var steps = 0

        while (steps < settings.maxSteps) {
            currentCoroutineContext().ensureActive()
            steps++
            sink.onStepStart(steps)

            val request = ChatRequest(
                model = settings.model,
                messages = wire,
                temperature = settings.temperature.toDouble(),
                stream = settings.stream,
                tools = tools.takeIf { it.isNotEmpty() }?.map { OpenAiClient.toJson(it) },
                toolChoice = if (tools.isEmpty()) null else "auto",
            )

            val buffer = StringBuilder()
            val toolAcc = mutableMapOf<Int, ToolCall>()

            val outcome = runCatching {
                client.complete(OpenAiClient.normalize(settings.baseUrl), settings.apiKey, request) { delta ->
                    delta.text?.let {
                        buffer.append(it)
                        sink.onTextDelta(convId, it)
                    }
                    delta.toolCalls.forEach { f ->
                        val cur = toolAcc.getOrPut(f.index) {
                            ToolCall(
                                id = f.id ?: "call_${UUID.randomUUID()}",
                                name = f.name.orEmpty(),
                                argsJson = "",
                                running = true,
                            )
                        }
                        val merged = cur.copy(
                            id = cur.id.ifBlank { f.id.orEmpty() },
                            name = cur.name.ifBlank { f.name.orEmpty() },
                            argsJson = cur.argsJson + f.arguments,
                        )
                        toolAcc[f.index] = merged
                        sink.onToolCall(convId, merged)
                    }
                }
            }

            val failure = outcome.exceptionOrNull()
            if (failure != null) {
                val msg = failure.message ?: "请求失败"
                sink.onError(convId, msg)
                return Result.failure(failure)
            }

            lastText = buffer.toString()

            if (toolAcc.isEmpty()) {
                if (lastText.isBlank()) {
                    // 流关闭但一个字节都没收到：多半是网关/代理返回了空响应
                    sink.onError(convId, "模型没有返回内容（${settings.model} @ ${OpenAiClient.normalize(settings.baseUrl)}）")
                    return Result.failure(IllegalStateException("空响应"))
                }
                val message = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = Role.ASSISTANT,
                    text = lastText,
                    createdAt = System.currentTimeMillis(),
                )
                sink.onAssistantMessage(convId, message)
                return Result.success(lastText)
            }

            // 这一轮模型要调工具：把 assistant(tool_calls) 落进历史
            val calls = toolAcc.entries.sortedBy { it.key }.map { it.value }
            val assistantMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = Role.ASSISTANT,
                text = lastText,
                toolCalls = calls,
                createdAt = System.currentTimeMillis(),
            )
            sink.onAssistantMessage(convId, assistantMsg)
            wire.add(assistantMsg.toWire())

            calls.forEach { call ->
                val args = ToolRegistry.parseArgs(call.argsJson)
                val result = registry.execute(call.name, args)
                val done = call.copy(result = result, running = false, isError = result.startsWith("错误"))
                sink.onToolResult(convId, done)
                wire.add(WireMessage(role = "tool", content = result, toolCallId = call.id))
            }
        }

        val msg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = Role.ASSISTANT,
            text = lastText.ifBlank { "已达到最大工具调用步数（${settings.maxSteps}），结果可能不完整。" },
            createdAt = System.currentTimeMillis(),
            error = lastText.isBlank(),
        )
        sink.onAssistantMessage(convId, msg)
        return Result.success(msg.text)
    }

    /* ---------- 内部：本地模型 ↔ wire ---------- */

    private fun ChatMessage.toWire(): WireMessage = when (role) {
        Role.SYSTEM -> WireMessage(role = "system", content = text)
        Role.USER -> WireMessage(role = "user", content = text)
        Role.TOOL -> WireMessage(role = "tool", content = text, toolCallId = toolCallId)
        Role.ASSISTANT -> if (toolCalls.isEmpty()) {
            WireMessage(role = "assistant", content = text)
        } else {
            WireMessage(
                role = "assistant",
                content = text.ifBlank { null },
                toolCalls = toolCalls.map {
                    WireToolCall(id = it.id, function = WireFunction(it.name, it.argsJson.ifBlank { "{}" }))
                },
            )
        }
    }
}
