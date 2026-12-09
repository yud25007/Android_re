package com.agent.mobile.data

import kotlinx.serialization.Serializable

/** 一条消息的角色。 */
enum class Role { SYSTEM, USER, ASSISTANT, TOOL }

/** 消息附件（图片，走 OpenAI 兼容的 image_url 格式）。 */
@Serializable
data class Attachment(val uri: String, val label: String = "")

/** 一次工具调用及其结果。 */
@Serializable
data class ToolCall(
    val id: String,
    val name: String,
    val argsJson: String,
    val result: String? = null,
    val isError: Boolean = false,
    val running: Boolean = false,
)

/** 发给模型的工具声明（OpenAI function calling 格式）。 */
@Serializable
data class ToolSpec(
    val name: String,
    val description: String,
    val parameters: Parameters,
) {
    @Serializable
    data class Parameters(
        val type: String = "object",
        val properties: Map<String, Property> = emptyMap(),
        val required: List<String> = emptyList(),
    )

    @Serializable
    data class Property(
        val type: String,
        val description: String = "",
        val enum: List<String>? = null,
    )
}

@Serializable
data class ChatMessage(
    val id: String,
    val role: Role,
    val text: String = "",
    val attachments: List<Attachment> = emptyList(),
    val toolCalls: List<ToolCall> = emptyList(),
    val createdAt: Long = 0L,
    val hidden: Boolean = false,
    val error: Boolean = false,
    /** role = TOOL 时指向对应的 tool_call id。 */
    val toolCallId: String? = null,
)

@Serializable
data class Conversation(
    val id: String,
    val title: String = "新会话",
    val messages: List<ChatMessage> = emptyList(),
    val updatedAt: Long = 0L,
)
