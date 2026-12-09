package com.agent.mobile

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.agent.mobile.agent.Agent
import com.agent.mobile.agent.AgentSink
import com.agent.mobile.data.Attachment
import com.agent.mobile.data.ChatMessage
import com.agent.mobile.data.Conversation
import com.agent.mobile.data.Role
import com.agent.mobile.data.Settings
import com.agent.mobile.data.Store
import com.agent.mobile.data.ToolCall
import com.agent.mobile.tools.ToolRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** 运行期 UI 状态：当前正在流式输出的 assistant 消息 + 工具卡片状态。 */
data class RunState(
    val running: Boolean = false,
    val step: Int = 0,
    val assistantMessageId: String? = null,
    val streamingText: String = "",
    val toolCalls: List<ToolCall> = emptyList(),
    val error: String? = null,
)

class ChatViewModel(app: Application) : AndroidViewModel(app) {

    private val store = Store(app)
    private val registry = ToolRegistry(app)
    private val agent = Agent(registry = registry)

    val conversations: StateFlow<List<Conversation>> = store.conversations
    val activeId: StateFlow<String?> = store.activeId
    val settings: StateFlow<Settings> = store.settings
    val tools = registry.specs

    private val _run = MutableStateFlow(RunState())
    val run: StateFlow<RunState> = _run.asStateFlow()

    private val _notes = MutableStateFlow(registry.readNotes())
    val notes: StateFlow<String> = _notes.asStateFlow()

    private var job: Job? = null

    /** 当前会话。 */
    val active: Conversation?
        get() = store.active() ?: store.conversations.value.firstOrNull()

    init {
        if (store.conversations.value.isEmpty()) store.newConversation()
        com.agent.mobile.tools.NotesTool.onChanged = { _notes.value = registry.readNotes() }
    }

    fun select(id: String) {
        if (_run.value.running) stop()
        store.select(id)
    }

    fun newConversation() {
        if (_run.value.running) stop()
        store.newConversation()
    }

    fun rename(id: String, title: String) = store.rename(id, title)

    fun delete(id: String) {
        store.delete(id)
        if (store.conversations.value.isEmpty()) store.newConversation()
    }

    fun saveSettings(s: Settings) = store.saveSettings(s)

    fun send(text: String, attachments: List<Attachment> = emptyList()) {
        val body = text.trim()
        if (body.isEmpty() && attachments.isEmpty()) return
        if (_run.value.running) return

        val conv = active ?: store.newConversation()
        val user = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = Role.USER,
            text = body,
            attachments = attachments,
            createdAt = System.currentTimeMillis(),
        )
        val withUser = conv.copy(
            messages = conv.messages + user,
            title = if (conv.title == "新会话") body.take(24) else conv.title,
        )
        store.update(withUser)

        _run.value = RunState(running = true, assistantMessageId = UUID.randomUUID().toString())

        job = viewModelScope.launch {
            // 联网自动更新：发消息前抓一份实时上下文，抓不到也不阻塞
            val settings0 = store.settings.value
            val live = if (settings0.autoNet) {
                runCatching { registry.fetchLiveContext(settings0.city) }.getOrDefault("")
            } else ""
            android.util.Log.i("AgentLive", "autoNet=${settings0.autoNet} city=${settings0.city} len=${live.length}")
            if (live.isNotBlank()) android.util.Log.i("AgentLiveBody", live)

            val sink = object : AgentSink {
                override fun onStepStart(step: Int) { _run.value = _run.value.copy(step = step) }

                override fun onTextDelta(convId: String, delta: String) {
                    _run.value = _run.value.copy(streamingText = _run.value.streamingText + delta)
                }

                override fun onToolCall(convId: String, call: ToolCall) {
                    val list = _run.value.toolCalls.toMutableList()
                    val at = list.indexOfFirst { it.id == call.id }
                    if (at >= 0) list[at] = call else list.add(call)
                    // 模型开始调工具后，之前的流式文本就交给这条 assistant 消息展示
                    _run.value = _run.value.copy(toolCalls = list)
                }

                override fun onToolResult(convId: String, call: ToolCall) {
                    val list = _run.value.toolCalls.map { if (it.id == call.id) call else it }
                    _run.value = _run.value.copy(toolCalls = list)
                }

                override fun onAssistantMessage(convId: String, message: ChatMessage) {
                    // 请求失败时不要留下空气泡
                    if (message.text.isBlank() && message.toolCalls.isEmpty()) return
                    store.append(convId, message)
                }

                override fun onError(convId: String, message: String) {
                    _run.value = _run.value.copy(error = message, running = false)
                }
            }

            val history = buildList {
                add(systemMessage(store.settings.value))
                if (live.isNotBlank()) {
                    add(
                        ChatMessage(
                            id = "live-${System.currentTimeMillis()}",
                            role = Role.SYSTEM,
                            text = live,
                            hidden = true,
                            createdAt = System.currentTimeMillis(),
                        )
                    )
                }
                addAll(withUser.messages)
            }
            val result = agent.run(
                ctx = getApplication(),
                convId = conv.id,
                history = history,
                settings = store.settings.value,
                tools = tools,
                sink = sink,
            )

            val error = result.exceptionOrNull()?.let {
                "${it.javaClass.simpleName}: ${it.message ?: "(无 message)"}"
            }
            _run.value = if (error != null) RunState(error = error) else RunState()
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        val msgId = _run.value.assistantMessageId
        val partial = _run.value.streamingText
        if (msgId != null && partial.isNotBlank()) {
            val conv = active
            if (conv != null && conv.messages.none { it.id == msgId }) {
                store.append(
                    conv.id,
                    ChatMessage(
                        id = msgId,
                        role = Role.ASSISTANT,
                        text = partial + "\n\n（已停止）",
                        createdAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
        _run.value = RunState()
    }

    fun clearError() { _run.value = _run.value.copy(error = null) }

    private fun systemMessage(s: Settings): ChatMessage = ChatMessage(
        id = "sys",
        role = Role.SYSTEM,
        text = buildString {
            append("你是运行在 Android 手机上的助手，用简体中文回答，简洁直接。")
            appendLine()
            append("需要实时信息、精确计算或持久记录时调用工具：")
            tools.forEach { appendLine("\n- ${it.name}：${it.description}") }
            if (s.systemPrompt.isNotBlank()) {
                appendLine()
                append(s.systemPrompt.trim())
            }
        },
        hidden = true,
        createdAt = System.currentTimeMillis(),
    )
}
