package com.agent.mobile.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/** 应用级设置。 */
data class Settings(
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini",
    val systemPrompt: String = "",
    val temperature: Float = 0.7f,
    val maxSteps: Int = 8,
    val stream: Boolean = true,
    /** 自动联网城市：发消息前抓这个城市的天气。 */
    val city: String = "北京",
    /** 自更新用的 GitHub 仓库 owner/repo。 */
    val repo: String = "yud25007/Android_re",
    /** 每条消息自动联网抓实时上下文。 */
    val autoNet: Boolean = true,
)

/** SharedPreferences 持久化 + StateFlow 暴露给 UI。 */
class Store(context: Context) {

    private val prefs = context.getSharedPreferences("agent", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _conversations = MutableStateFlow(loadConversations())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _activeId = MutableStateFlow(prefs.getString(ACTIVE, null))
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun saveSettings(s: Settings) {
        _settings.value = s
        prefs.edit()
            .putString(BASE_URL, s.baseUrl)
            .putString(API_KEY, s.apiKey)
            .putString(MODEL, s.model)
            .putString(SYSTEM, s.systemPrompt)
            .putFloat(TEMP, s.temperature)
            .putInt(MAX_STEPS, s.maxSteps)
            .putBoolean(STREAM, s.stream)
            .putString(CITY, s.city)
            .putString(REPO, s.repo)
            .putBoolean(AUTO_NET, s.autoNet)
            .apply()
    }

    fun active(): Conversation? =
        _conversations.value.firstOrNull { it.id == _activeId.value }

    fun select(id: String) {
        _activeId.value = id
        prefs.edit().putString(ACTIVE, id).apply()
    }

    fun newConversation(): Conversation {
        val c = Conversation(id = UUID.randomUUID().toString(), updatedAt = System.currentTimeMillis())
        _conversations.value = listOf(c) + _conversations.value
        select(c.id)
        persist()
        return c
    }

    fun rename(convId: String, title: String) {
        val conv = _conversations.value.firstOrNull { it.id == convId } ?: return
        update(conv.copy(title = title))
    }

    fun delete(convId: String) {
        _conversations.value = _conversations.value.filterNot { it.id == convId }
        if (_activeId.value == convId) {
            val next = _conversations.value.firstOrNull()
            _activeId.value = next?.id
            prefs.edit().putString(ACTIVE, next?.id).apply()
        }
        persist()
    }

    /** 整体替换会话（消息、标题、时间戳）。 */
    fun update(conv: Conversation) = update(conv, touch = true)

    private fun update(conv: Conversation, touch: Boolean) {
        val stamped = if (touch) conv.copy(updatedAt = System.currentTimeMillis()) else conv
        _conversations.value = _conversations.value.map { if (it.id == conv.id) stamped else it }
        persist()
    }

    fun append(convId: String, message: ChatMessage) {
        val conv = _conversations.value.firstOrNull { it.id == convId } ?: return
        update(conv.copy(messages = conv.messages + message))
    }

    private fun persist() {
        prefs.edit().putString(KEY_CONV, json.encodeToString(ListSerializer(Conversation.serializer()), _conversations.value)).apply()
    }

    private fun loadConversations(): List<Conversation> = runCatching {
        prefs.getString(KEY_CONV, null)
            ?.let { json.decodeFromString(ListSerializer(Conversation.serializer()), it) }
            .orEmpty()
            // 丢掉历史里的空气泡（早期版本失败时会留下空消息）
            .map { c -> c.copy(messages = c.messages.filter { it.text.isNotBlank() || it.toolCalls.isNotEmpty() }) }
    }.getOrDefault(emptyList())

    private fun readSettings(): Settings {
        val d = Settings()
        return Settings(
            baseUrl = prefs.getString(BASE_URL, d.baseUrl)!!,
            apiKey = prefs.getString(API_KEY, d.apiKey)!!,
            model = prefs.getString(MODEL, d.model)!!,
            systemPrompt = prefs.getString(SYSTEM, d.systemPrompt)!!,
            temperature = prefs.getFloat(TEMP, d.temperature),
            maxSteps = prefs.getInt(MAX_STEPS, d.maxSteps),
            stream = prefs.getBoolean(STREAM, d.stream),
            city = prefs.getString(CITY, d.city)!!,
            repo = prefs.getString(REPO, d.repo)!!,
            autoNet = prefs.getBoolean(AUTO_NET, d.autoNet),
        )
    }

    companion object {
        private const val KEY_CONV = "conversations"
        private const val ACTIVE = "active_id"
        private const val BASE_URL = "base_url"
        private const val API_KEY = "api_key"
        private const val MODEL = "model"
        private const val SYSTEM = "system_prompt"
        private const val TEMP = "temperature"
        private const val MAX_STEPS = "max_steps"
        private const val STREAM = "stream"
        private const val CITY = "city"
        private const val REPO = "repo"
        private const val AUTO_NET = "auto_net"
    }
}
