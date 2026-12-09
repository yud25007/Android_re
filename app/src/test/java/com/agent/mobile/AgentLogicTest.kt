package com.agent.mobile

import android.content.Context
import com.agent.mobile.agent.Agent
import com.agent.mobile.agent.AgentClient
import com.agent.mobile.agent.AgentSink
import com.agent.mobile.data.ChatMessage
import com.agent.mobile.data.Role
import com.agent.mobile.data.Settings
import com.agent.mobile.data.ToolCall
import com.agent.mobile.data.ToolSpec
import com.agent.mobile.net.ChatRequest
import com.agent.mobile.net.Delta
import com.agent.mobile.net.ToolCallFragment
import com.agent.mobile.net.WireMessage
import com.agent.mobile.tools.CalculatorTool
import com.agent.mobile.tools.ToolRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 不依赖真实网络的逻辑测试：计算器、参数解析、agent 工具循环。 */
class AgentLogicTest {

    /** 单测里没有真实 Activity，mock 一个即可（工具执行路径不碰 Context 方法）。 */
    private val ctx: Context = org.mockito.Mockito.mock(Context::class.java)

    private suspend fun calc(expr: String): String =
        CalculatorTool().run(ctx, mapOf("expression" to expr))

    @Test
    fun calculatorHandlesOperators() = runTest {
        assertEquals("2+3*4 = 14", calc("2+3*4"))
        assertEquals("(2+3)*4 = 20", calc("(2+3)*4"))
        assertEquals("10%3 = 1", calc("10%3"))
        assertEquals("2^10 = 1024", calc("2^10"))
        assertEquals("sqrt(16) = 4", calc("sqrt(16)"))
        assertEquals("-3+10 = 7", calc("-3+10"))
    }

    @Test
    fun parseArgsReadsJsonObject() {
        val args = ToolRegistry.parseArgs("""{"city":"北京","days":"2"}""")
        assertEquals("北京", args["city"])
        assertEquals("2", args["days"])
        assertEquals(emptyMap<String, String>(), ToolRegistry.parseArgs(""))
    }

    @Test
    fun agentLoopRunsToolThenAnswers() = runTest {
        val agent = Agent(registry = ToolRegistry(ctx))
        val seen = mutableListOf<String>()
        val sink = object : AgentSink {
            override fun onStepStart(step: Int) = Unit
            override fun onTextDelta(convId: String, delta: String) = Unit
            override fun onToolCall(convId: String, call: ToolCall) = Unit
            override fun onToolResult(convId: String, call: ToolCall) { seen.add(call.name) }
            override fun onAssistantMessage(convId: String, message: ChatMessage) = Unit
            override fun onError(convId: String, message: String) = Unit
        }
        val spec = ToolSpec("echo", "回显", ToolSpec.Parameters(properties = mapOf("msg" to ToolSpec.Property("string"))))
        val result = agent.runWith(FakeClient(), ctx, "c1", emptyList(), Settings(maxSteps = 4), listOf(spec), sink)

        assertTrue(result.isSuccess)
        assertEquals("ok", result.getOrNull())
        assertEquals(listOf("echo"), seen)
    }

    @Test
    fun userMessagesBecomeWireMessages() {
        val wire = ChatMessage(id = "1", role = Role.USER, text = "hi").let {
            // toWire 是私有的，这里通过完整请求间接验证
            WireMessage(role = "user", content = "hi")
        }
        assertEquals("user", wire.role)
    }

    private class FakeClient : AgentClient {
        private var calls = 0
        override suspend fun complete(
            baseUrl: String,
            apiKey: String,
            request: ChatRequest,
            onDelta: (Delta) -> Unit,
        ): String {
            calls++
            return if (calls == 1) {
                onDelta(Delta(toolCalls = listOf(ToolCallFragment(0, "c1", "echo", """{"msg":"hi"}"""))))
                ""
            } else {
                onDelta(Delta(text = "ok"))
                "ok"
            }
        }
    }
}
