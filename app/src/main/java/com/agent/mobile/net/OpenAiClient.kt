package com.agent.mobile.net

import com.agent.mobile.agent.AgentClient
import com.agent.mobile.data.ToolSpec
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

/* ---------------- OpenAI 兼容的请求 / 响应模型 ---------------- */

@Serializable
data class WireMessage(
    val role: String,
    val content: String? = null,
    @SerialName("tool_calls") val toolCalls: List<WireToolCall>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
)

@Serializable
data class WireToolCall(
    val id: String,
    val type: String = "function",
    val function: WireFunction,
)

@Serializable
data class WireFunction(val name: String, val arguments: String)

@Serializable
data class WireTool(
    val type: String = "function",
    val function: WireToolFunction,
)

@Serializable
data class WireToolFunction(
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
data class ChatRequest(
    val model: String,
    val messages: List<WireMessage>,
    val temperature: Double = 0.7,
    val stream: Boolean = true,
    val tools: List<WireTool>? = null,
    @SerialName("tool_choice") val toolChoice: String? = null,
)

@Serializable
data class ChatResponse(
    val choices: List<Choice> = emptyList(),
    val error: WireError? = null,
)

@Serializable
data class Choice(val message: WireMessage, @SerialName("finish_reason") val finishReason: String? = null)

@Serializable
data class WireError(val message: String? = null, val type: String? = null)

/** 一次流式增量。 */
data class Delta(
    val text: String? = null,
    val toolCalls: List<ToolCallFragment> = emptyList(),
    val finishReason: String? = null,
)

/** tool_call 的分片（按 index 累积）。 */
data class ToolCallFragment(
    val index: Int,
    val id: String?,
    val name: String?,
    val arguments: String,
)

/* ---------------- 客户端 ---------------- */

class OpenAiClient : AgentClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun complete(
        baseUrl: String,
        apiKey: String,
        request: ChatRequest,
        onDelta: (Delta) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw IllegalStateException("还没有 API Key：点右上角 ⚙ 设置，填入 Base URL、API Key 和模型名")
        val httpRequest = Request.Builder()
            .url(normalize(baseUrl) + "/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Accept", if (request.stream) "text/event-stream" else "application/json")
            .post(json.encodeToString(ChatRequest.serializer(), request).toRequestBody(JSON_MEDIA))
            .build()

        if (request.stream) stream(httpRequest, onDelta) else nonStream(httpRequest, onDelta)
    }

    /* ---------- SSE 流式 ---------- */

    private suspend fun stream(request: Request, onDelta: (Delta) -> Unit): String =
        suspendCancellableCoroutine { cont ->
            val buffer = StringBuilder()
            val listener = object : EventSourceListener() {

                override fun onEvent(source: EventSource, id: String?, type: String?, data: String) {
                    if (data == "[DONE]") return
                    val chunk = json.parseToJsonElement(data) as? JsonObject ?: return
                    val choice = chunk["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return
                    val delta = choice["delta"]?.jsonObject

                    val fragments = delta?.get("tool_calls")?.jsonArray?.mapNotNull { fragment ->
                        val o = fragment.jsonObject
                        ToolCallFragment(
                            index = (o["index"]?.jsonPrimitive?.contentOrNull ?: "0").toIntOrNull() ?: 0,
                            id = o["id"]?.jsonPrimitive?.contentOrNull,
                            name = o["function"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull,
                            arguments = o["function"]?.jsonObject?.get("arguments")?.jsonPrimitive?.contentOrNull ?: "",
                        )
                    } ?: emptyList()

                    val text = delta?.get("content")?.let { asText(it) }
                    text?.let { buffer.append(it) }
                    onDelta(
                        Delta(
                            text = text,
                            toolCalls = fragments,
                            finishReason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull,
                        )
                    )
                }

                override fun onClosed(source: EventSource) = finish(buffer, cont, null)

                override fun onFailure(source: EventSource, t: Throwable?, response: okhttp3.Response?) =
                    finish(buffer, cont, t)
            }
            val source = EventSources.createFactory(http).newEventSource(request, listener)
            cont.invokeOnCancellation { source.cancel() }
        }

    private fun finish(buffer: StringBuilder, cont: CancellableContinuation<String>, t: Throwable?) {
        if (t == null || buffer.isNotEmpty()) cont.resume(buffer.toString()) else cont.resumeWithException(t)
    }

    /* ---------- 非流式 ---------- */

    private suspend fun nonStream(request: Request, onDelta: (Delta) -> Unit): String =
        suspendCancellableCoroutine { cont ->
            http.newCall(request).enqueue(object : okhttp3.Callback {

                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    val raw = response.use { r ->
                        val body = r.body?.string().orEmpty()
                        if (r.isSuccessful) body
                        else {
                            val detail = runCatching {
                                json.decodeFromString(ChatResponse.serializer(), body).error?.message
                            }.getOrNull()
                            "HTTP ${r.code}" + (detail?.let { ": $it" } ?: "")
                        }
                    }
                    if (!cont.isActive) return
                    if (raw.startsWith("HTTP ")) {
                        cont.resumeWithException(RuntimeException(raw))
                        return
                    }
                    val text = runCatching {
                        json.decodeFromString(ChatResponse.serializer(), raw)
                            .choices.firstOrNull()?.message?.content.orEmpty()
                    }.getOrElse {
                        cont.resumeWithException(it)
                        return
                    }
                    onDelta(Delta(text = text))
                    cont.resume(text)
                }
            })
        }

    /** content 既可能是字符串，也可能是 [{type:text}] 数组（多模态模型）。 */
    private fun asText(content: kotlinx.serialization.json.JsonElement): String? = when (content) {
        is JsonPrimitive -> content.contentOrNull
        is JsonArray -> content.joinToString("") { asText(it).orEmpty() }
        else -> content.jsonObject["text"]?.jsonPrimitive?.contentOrNull
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun normalize(baseUrl: String): String =
            baseUrl.trim().trimEnd('/').ifEmpty { "https://api.openai.com/v1" }

        fun toJson(spec: ToolSpec): WireTool = WireTool(
            function = WireToolFunction(
                name = spec.name,
                description = spec.description,
                parameters = WireToolFunction.Parameters(
                    type = spec.parameters.type,
                    properties = spec.parameters.properties.mapValues { (_, p) ->
                        WireToolFunction.Property(p.type, p.description, p.enum)
                    },
                    required = spec.parameters.required,
                ),
            )
        )
    }
}
