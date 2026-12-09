package com.agent.mobile.agent

import com.agent.mobile.net.ChatRequest
import com.agent.mobile.net.Delta

/** 模型客户端抽象，便于在测试里替换成假实现。 */
interface AgentClient {
    suspend fun complete(
        baseUrl: String,
        apiKey: String,
        request: ChatRequest,
        onDelta: (Delta) -> Unit,
    ): String
}
