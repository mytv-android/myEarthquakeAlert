package com.github.mytv.myearthquakealert.harness

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.TreeMap
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class HarnessException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class HarnessStreamOutcome(
    val text: String,
    val reasoning: String,
    val toolCalls: List<LlmToolCall>,
    val stopReason: String? = null,
    val rawProvider: String? = null,
    val rawAssistantContent: String? = null,
)

/**
 * Provider-neutral streaming client. Every protocol is sent as a streaming request with the
 * myHarness User-Agent and normalized into text deltas, reasoning deltas and completed tool
 * calls. HTTP errors are surfaced verbatim enough for the user to see why a model rejected
 * a reasoning level or request shape — there is no silent fallback.
 */
class HarnessLlmClient(private val http: OkHttpClient) {

    suspend fun stream(
        profile: HarnessProfile,
        apiKey: String,
        turns: List<LlmTurn>,
        systemPrompt: String,
        tools: List<HarnessToolDefinition>,
        onText: (String) -> Unit = {},
        onReasoning: (String) -> Unit = {},
    ): HarnessStreamOutcome = withContext(Dispatchers.IO) {
        val request = try {
            buildRequest(profile, apiKey, turns, systemPrompt, tools)
        } catch (e: HarnessException) {
            throw e
        } catch (e: Exception) {
            throw HarnessException("检查模型连接配置：${e.message ?: "Base URL 或请求体无效"}", e)
        }
        val response = try {
            open(request)
        } catch (e: IOException) {
            if (!isActive) throw CancellationException("已取消")
            throw HarnessException("网络请求失败：${e.message ?: e.javaClass.simpleName}", e)
        }
        response.use { resp ->
            if (!resp.isSuccessful) throw HarnessException(httpError(resp))
            val outcome = OutcomeBuffer()
            try {
                if (profile.provider == HarnessProvider.OLLAMA) {
                    readNdjson(resp) { line -> parseOllamaLine(line, outcome, onText, onReasoning) }
                } else {
                    readSse(resp) { event, data ->
                        when (profile.provider) {
                            HarnessProvider.OPENAI_CHAT, HarnessProvider.COMPATIBLE,
                            HarnessProvider.AZURE -> parseOpenAiChatEvent(data, outcome, onText, onReasoning)
                            HarnessProvider.OPENAI_RESPONSES -> parseResponsesEvent(event, data, outcome, onText, onReasoning)
                            HarnessProvider.ANTHROPIC -> parseAnthropicEvent(event, data, outcome, onText, onReasoning)
                            HarnessProvider.GEMINI -> parseGeminiEvent(data, outcome, onText, onReasoning)
                            HarnessProvider.OLLAMA -> Unit
                        }
                    }
                }
            } catch (e: HarnessException) {
                throw e
            } catch (e: IOException) {
                if (!isActive) throw CancellationException("已取消")
                throw HarnessException("流式连接中断：${e.message ?: "连接被断开"}", e)
            }
            outcome.finish(profile.provider)
        }
    }

    private suspend fun open(request: Request): Response = suspendCancellableCoroutine { cont ->
        val call = http.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }
        })
    }

    private fun buildRequest(
        profile: HarnessProfile,
        apiKey: String,
        turns: List<LlmTurn>,
        systemPrompt: String,
        tools: List<HarnessToolDefinition>,
    ): Request {
        val base = profile.baseUrl.trim().trimEnd('/')
        if (base.isBlank()) throw HarnessException("请先填写 Base URL")
        if (profile.model.isBlank()) throw HarnessException("请先填写模型名称")
        val builder = Request.Builder().header("User-Agent", HarnessInfo.userAgent())
        return when (profile.provider) {
            HarnessProvider.OPENAI_CHAT, HarnessProvider.COMPATIBLE -> {
                val body = openAiChatBody(profile, turns, systemPrompt, tools)
                if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
                builder.header("Accept", "text/event-stream")
                    .url(chatUrl(base))
                    .post(body.toString().toRequestBody(JSON_MEDIA))
                    .build()
            }
            HarnessProvider.AZURE -> {
                val body = openAiChatBody(profile, turns, systemPrompt, tools)
                if (apiKey.isNotBlank()) builder.header("api-key", apiKey)
                builder.header("Accept", "text/event-stream")
                    .url(azureUrl(base, profile))
                    .post(body.toString().toRequestBody(JSON_MEDIA))
                    .build()
            }
            HarnessProvider.OPENAI_RESPONSES -> {
                val body = responsesBody(profile, turns, systemPrompt, tools)
                if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
                builder.header("Accept", "text/event-stream")
                    .url(responsesUrl(base))
                    .post(body.toString().toRequestBody(JSON_MEDIA))
                    .build()
            }
            HarnessProvider.ANTHROPIC -> {
                val body = anthropicBody(profile, turns, systemPrompt, tools)
                if (apiKey.isNotBlank()) builder.header("x-api-key", apiKey)
                builder.header("anthropic-version", "2023-06-01")
                    .header("Accept", "text/event-stream")
                    .url(anthropicUrl(base))
                    .post(body.toString().toRequestBody(JSON_MEDIA))
                    .build()
            }
            HarnessProvider.GEMINI -> {
                val body = geminiBody(profile, turns, systemPrompt, tools)
                if (apiKey.isNotBlank()) builder.header("x-goog-api-key", apiKey)
                builder.header("Accept", "text/event-stream")
                    .url(geminiUrl(base, profile.model))
                    .post(body.toString().toRequestBody(JSON_MEDIA))
                    .build()
            }
            HarnessProvider.OLLAMA -> {
                val body = ollamaBody(profile, turns, systemPrompt, tools)
                if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
                builder.header("Accept", "application/x-ndjson")
                    .url(ollamaUrl(base))
                    .post(body.toString().toRequestBody(JSON_MEDIA))
                    .build()
            }
        }
    }

    // ---------------------------------------------------------------- request shapes

    private fun openAiChatBody(
        profile: HarnessProfile,
        turns: List<LlmTurn>,
        systemPrompt: String,
        tools: List<HarnessToolDefinition>,
    ): JSONObject = JSONObject().apply {
        put("model", profile.model)
        put("stream", true)
        put("messages", openAiChatMessages(systemPrompt, turns))
        if (tools.isNotEmpty()) put("tools", openAiStyleTools(tools))
        if (profile.reasoning != ReasoningEffort.AUTO) put("reasoning_effort", openAiEffort(profile.reasoning))
    }

    private fun openAiChatMessages(systemPrompt: String, turns: List<LlmTurn>): JSONArray = JSONArray().apply {
        if (systemPrompt.isNotBlank()) put(JSONObject().put("role", "system").put("content", systemPrompt))
        turns.forEach { turn ->
            when (turn.role) {
                "assistant" -> {
                    val msg = JSONObject().put("role", "assistant")
                    msg.put("content", if (turn.text.isBlank()) JSONObject.NULL else turn.text)
                    if (turn.toolCalls.isNotEmpty()) {
                        msg.put("tool_calls", JSONArray().apply {
                            turn.toolCalls.forEach { call ->
                                put(
                                    JSONObject()
                                        .put("id", call.id)
                                        .put("type", "function")
                                        .put(
                                            "function",
                                            JSONObject()
                                                .put("name", call.name)
                                                .put("arguments", call.argumentsJson.ifBlank { "{}" }),
                                        ),
                                )
                            }
                        })
                    }
                    put(msg)
                }
                "tool" -> put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", turn.toolCallId ?: "")
                        .put("content", turn.text),
                )
                else -> put(JSONObject().put("role", "user").put("content", turn.text))
            }
        }
    }

    private fun openAiStyleTools(tools: List<HarnessToolDefinition>): JSONArray = JSONArray().apply {
        tools.forEach { tool ->
            put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", tool.name)
                            .put("description", tool.description)
                            .put("parameters", tool.parameters),
                    ),
            )
        }
    }

    private fun responsesBody(
        profile: HarnessProfile,
        turns: List<LlmTurn>,
        systemPrompt: String,
        tools: List<HarnessToolDefinition>,
    ): JSONObject = JSONObject().apply {
        put("model", profile.model)
        put("stream", true)
        put("store", false)
        if (systemPrompt.isNotBlank()) put("instructions", systemPrompt)
        put("input", responsesInput(profile, turns))
        if (tools.isNotEmpty()) {
            put("tools", JSONArray().apply {
                tools.forEach { tool ->
                    put(
                        JSONObject()
                            .put("type", "function")
                            .put("name", tool.name)
                            .put("description", tool.description)
                            .put("parameters", tool.parameters)
                            .put("strict", false),
                    )
                }
            })
        }
        if (profile.reasoning != ReasoningEffort.AUTO) {
            put("reasoning", JSONObject().put("effort", openAiEffort(profile.reasoning)))
        }
    }

    private fun responsesInput(profile: HarnessProfile, turns: List<LlmTurn>): JSONArray = JSONArray().apply {
        turns.forEach { turn ->
            when (turn.role) {
                "assistant" -> {
                    val rawUsed = if (turn.rawProvider == profile.provider.id && !turn.rawAssistantContent.isNullOrBlank()) {
                        try {
                            val raw = JSONArray(turn.rawAssistantContent)
                            for (i in 0 until raw.length()) {
                                raw.optJSONObject(i)?.let { put(JSONObject(it.toString())) }
                            }
                            true
                        } catch (e: Exception) {
                            false
                        }
                    } else {
                        false
                    }
                    if (!rawUsed) {
                        if (turn.text.isNotBlank()) put(JSONObject().put("role", "assistant").put("content", turn.text))
                        turn.toolCalls.forEach { call ->
                            put(
                                JSONObject()
                                    .put("type", "function_call")
                                    .put("call_id", call.id)
                                    .put("name", call.name)
                                    .put("arguments", call.argumentsJson.ifBlank { "{}" }),
                            )
                        }
                    }
                }
                "tool" -> put(
                    JSONObject()
                        .put("type", "function_call_output")
                        .put("call_id", turn.toolCallId ?: "")
                        .put("output", turn.text),
                )
                else -> put(JSONObject().put("role", "user").put("content", turn.text))
            }
        }
    }

    private fun anthropicBody(
        profile: HarnessProfile,
        turns: List<LlmTurn>,
        systemPrompt: String,
        tools: List<HarnessToolDefinition>,
    ): JSONObject = JSONObject().apply {
        put("model", profile.model)
        put("max_tokens", 8192)
        put("stream", true)
        if (systemPrompt.isNotBlank()) put("system", systemPrompt)
        put("messages", anthropicMessages(profile, turns))
        if (tools.isNotEmpty()) {
            put("tools", JSONArray().apply {
                tools.forEach { tool ->
                    put(
                        JSONObject()
                            .put("name", tool.name)
                            .put("description", tool.description)
                            .put("input_schema", tool.parameters),
                    )
                }
            })
        }
        when (profile.reasoning) {
            ReasoningEffort.AUTO -> Unit
            ReasoningEffort.OFF -> put("thinking", JSONObject().put("type", "disabled"))
            else -> {
                put("thinking", JSONObject().put("type", "adaptive"))
                put("output_config", JSONObject().put("effort", profile.reasoning.wire))
            }
        }
    }

    private fun anthropicMessages(profile: HarnessProfile, turns: List<LlmTurn>): JSONArray {
        val messages = JSONArray()
        fun appendUserBlocks(blocks: JSONArray) {
            val last = if (messages.length() > 0) messages.optJSONObject(messages.length() - 1) else null
            if (last != null && last.optString("role") == "user") {
                val content = last.optJSONArray("content") ?: JSONArray().also { last.put("content", it) }
                for (i in 0 until blocks.length()) content.put(blocks.opt(i))
            } else {
                messages.put(JSONObject().put("role", "user").put("content", blocks))
            }
        }
        turns.forEach { turn ->
            when (turn.role) {
                "assistant" -> {
                    val blocks = if (turn.rawProvider == profile.provider.id && !turn.rawAssistantContent.isNullOrBlank()) {
                        try {
                            JSONArray(turn.rawAssistantContent)
                        } catch (e: Exception) {
                            null
                        }
                    } else {
                        null
                    } ?: JSONArray().apply {
                        if (turn.text.isNotBlank()) put(JSONObject().put("type", "text").put("text", turn.text))
                        turn.toolCalls.forEach { call ->
                            put(
                                JSONObject()
                                    .put("type", "tool_use")
                                    .put("id", call.id)
                                    .put("name", call.name)
                                    .put("input", parseJsonObjectOrEmpty(call.argumentsJson)),
                            )
                        }
                        if (length() == 0) put(JSONObject().put("type", "text").put("text", ""))
                    }
                    messages.put(JSONObject().put("role", "assistant").put("content", blocks))
                }
                "tool" -> {
                    val block = JSONObject()
                        .put("type", "tool_result")
                        .put("tool_use_id", turn.toolCallId ?: "")
                        .put("content", turn.text)
                    if (turn.isError) block.put("is_error", true)
                    appendUserBlocks(JSONArray().put(block))
                }
                else -> appendUserBlocks(JSONArray().put(JSONObject().put("type", "text").put("text", turn.text)))
            }
        }
        return messages
    }

    private fun geminiBody(
        profile: HarnessProfile,
        turns: List<LlmTurn>,
        systemPrompt: String,
        tools: List<HarnessToolDefinition>,
    ): JSONObject = JSONObject().apply {
        put("contents", geminiContents(turns))
        if (systemPrompt.isNotBlank()) {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
        }
        if (tools.isNotEmpty()) {
            put("tools", JSONArray().put(JSONObject().put("functionDeclarations", JSONArray().apply {
                tools.forEach { tool ->
                    put(
                        JSONObject()
                            .put("name", tool.name)
                            .put("description", tool.description)
                            .put("parameters", tool.parameters),
                    )
                }
            })))
        }
        if (profile.reasoning != ReasoningEffort.AUTO) {
            val budget = when (profile.reasoning) {
                ReasoningEffort.OFF -> 0
                ReasoningEffort.MINIMAL -> 256
                ReasoningEffort.LOW -> 1024
                ReasoningEffort.MEDIUM -> 4096
                ReasoningEffort.HIGH -> 8192
                ReasoningEffort.XHIGH -> 16384
                ReasoningEffort.MAX -> 24576
                ReasoningEffort.AUTO -> -1
            }
            put(
                "generationConfig",
                JSONObject().put(
                    "thinkingConfig",
                    JSONObject()
                        .put("thinkingBudget", budget)
                        .put("includeThoughts", profile.reasoning != ReasoningEffort.OFF),
                ),
            )
        }
    }

    private fun geminiContents(turns: List<LlmTurn>): JSONArray {
        val contents = JSONArray()
        fun appendContent(role: String, parts: JSONArray) {
            if (parts.length() == 0) return
            val last = if (contents.length() > 0) contents.optJSONObject(contents.length() - 1) else null
            if (last != null && last.optString("role") == role) {
                val existing = last.optJSONArray("parts") ?: JSONArray().also { last.put("parts", it) }
                for (i in 0 until parts.length()) existing.put(parts.opt(i))
            } else {
                contents.put(JSONObject().put("role", role).put("parts", parts))
            }
        }
        turns.forEach { turn ->
            when (turn.role) {
                "assistant" -> {
                    val parts = JSONArray()
                    if (turn.text.isNotBlank()) parts.put(JSONObject().put("text", turn.text))
                    turn.toolCalls.forEach { call ->
                        parts.put(
                            JSONObject().put(
                                "functionCall",
                                JSONObject()
                                    .put("name", call.name)
                                    .put("args", parseJsonObjectOrEmpty(call.argumentsJson)),
                            ),
                        )
                    }
                    appendContent("model", parts)
                }
                "tool" -> {
                    val response = JSONObject().put("result", turn.text)
                    appendContent(
                        "user",
                        JSONArray().put(
                            JSONObject().put(
                                "functionResponse",
                                JSONObject()
                                    .put("name", turn.toolName ?: "")
                                    .put("response", response),
                            ),
                        ),
                    )
                }
                else -> appendContent("user", JSONArray().put(JSONObject().put("text", turn.text)))
            }
        }
        return contents
    }

    private fun ollamaBody(
        profile: HarnessProfile,
        turns: List<LlmTurn>,
        systemPrompt: String,
        tools: List<HarnessToolDefinition>,
    ): JSONObject = JSONObject().apply {
        put("model", profile.model)
        put("stream", true)
        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        turns.forEach { turn ->
            when (turn.role) {
                "assistant" -> {
                    val msg = JSONObject().put("role", "assistant").put("content", turn.text)
                    if (turn.toolCalls.isNotEmpty()) {
                        msg.put("tool_calls", JSONArray().apply {
                            turn.toolCalls.forEach { call ->
                                put(
                                    JSONObject().put(
                                        "function",
                                        JSONObject()
                                            .put("name", call.name)
                                            .put("arguments", parseJsonObjectOrEmpty(call.argumentsJson)),
                                    ),
                                )
                            }
                        })
                    }
                    messages.put(msg)
                }
                "tool" -> messages.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("content", turn.text)
                        .put("tool_name", turn.toolName ?: ""),
                )
                else -> messages.put(JSONObject().put("role", "user").put("content", turn.text))
            }
        }
        put("messages", messages)
        if (tools.isNotEmpty()) put("tools", openAiStyleTools(tools))
        if (profile.reasoning != ReasoningEffort.AUTO) {
            put("think", if (profile.reasoning == ReasoningEffort.OFF) false else profile.reasoning.wire)
        }
    }

    // ---------------------------------------------------------------- stream parsers

    private fun parseOpenAiChatEvent(
        data: String,
        out: OutcomeBuffer,
        onText: (String) -> Unit,
        onReasoning: (String) -> Unit,
    ) {
        val trimmed = data.trim()
        if (trimmed == "[DONE]" || trimmed.isEmpty()) return
        val root = safeObject(trimmed) ?: return
        errorFromJson(root)?.let { throw HarnessException(it) }
        val choices = root.optJSONArray("choices") ?: return
        val choice = choices.optJSONObject(0) ?: return
        val delta = choice.optJSONObject("delta")
        if (delta != null) {
            val content = extractText(delta.opt("content"))
            if (!content.isNullOrEmpty()) {
                out.text.append(content)
                onText(content)
            }
            val reasoning = if (!delta.isNull("reasoning_content")) {
                delta.optTrim("reasoning_content")
            } else if (!delta.isNull("reasoning")) {
                delta.optTrim("reasoning")
            } else {
                ""
            }
            if (reasoning.isNotEmpty()) {
                out.reasoning.append(reasoning)
                onReasoning(reasoning)
            }
            val calls = delta.optJSONArray("tool_calls")
            if (calls != null) {
                for (i in 0 until calls.length()) {
                    val tc = calls.optJSONObject(i) ?: continue
                    val index = tc.optInt("index", i)
                    val builder = out.chatToolBuilders.getOrPut(index) { ToolBuilder() }
                    val id = tc.optTrim("id")
                    if (id.isNotEmpty()) builder.id = id
                    val fn = tc.optJSONObject("function")
                    if (fn != null) {
                        val name = fn.optTrim("name")
                        if (name.isNotEmpty()) builder.name = name
                        val args = fn.optTrim("arguments")
                        if (args.isNotEmpty()) builder.args.append(args)
                    } else {
                        val name = tc.optTrim("name")
                        if (name.isNotEmpty()) builder.name = name
                        val args = tc.optTrim("arguments")
                        if (args.isNotEmpty()) builder.args.append(args)
                    }
                }
            }
        }
        val finish = choice.optTrim("finish_reason")
        if (finish.isNotEmpty()) out.stopReason = finish
    }

    private fun parseResponsesEvent(
        eventName: String?,
        data: String,
        out: OutcomeBuffer,
        onText: (String) -> Unit,
        onReasoning: (String) -> Unit,
    ) {
        val trimmed = data.trim()
        if (trimmed == "[DONE]" || trimmed.isEmpty()) return
        val root = safeObject(trimmed) ?: return
        val type = if (!root.isNull("type")) root.optTrim("type") else eventName.orEmpty()
        when (type) {
            "response.output_text.delta" -> {
                val delta = root.optTrim("delta")
                if (delta.isNotEmpty()) {
                    out.text.append(delta)
                    onText(delta)
                }
            }
            "response.reasoning_summary_text.delta", "response.reasoning_text.delta", "response.reasoning.delta" -> {
                val delta = root.optTrim("delta")
                if (delta.isNotEmpty()) {
                    out.reasoning.append(delta)
                    onReasoning(delta)
                }
            }
            "response.output_item.added", "response.output_item.done" -> {
                val item = root.optJSONObject("item")
                if (item != null && item.optString("type") == "function_call") {
                    val key = item.optTrim("id").ifBlank { item.optTrim("call_id") }
                    val builder = out.responsesToolBuilders.getOrPut(key) { ResponsesToolBuilder() }
                    val callId = item.optTrim("call_id")
                    if (callId.isNotEmpty()) builder.callId = callId
                    val name = item.optTrim("name")
                    if (name.isNotEmpty()) builder.name = name
                    val args = item.optTrim("arguments")
                    if (args.isNotEmpty()) builder.args = StringBuilder(args)
                }
            }
            "response.function_call_arguments.delta" -> {
                val key = root.optTrim("item_id").ifBlank { root.optTrim("call_id") }
                val builder = out.responsesToolBuilders.getOrPut(key) { ResponsesToolBuilder() }
                val callId = root.optTrim("call_id")
                if (callId.isNotEmpty()) builder.callId = callId
                builder.args.append(root.optTrim("delta"))
            }
            "response.function_call_arguments.done" -> {
                val key = root.optTrim("item_id").ifBlank { root.optTrim("call_id") }
                val builder = out.responsesToolBuilders.getOrPut(key) { ResponsesToolBuilder() }
                val callId = root.optTrim("call_id")
                if (callId.isNotEmpty()) builder.callId = callId
                val args = root.optTrim("arguments")
                if (args.isNotEmpty()) builder.args = StringBuilder(args)
            }
            "response.completed", "response.incomplete" -> {
                val response = root.optJSONObject("response")
                if (response != null) {
                    val output = response.optJSONArray("output")
                    if (output != null) {
                        out.rawAssistantContent = output.toString()
                        if (out.responsesToolBuilders.isEmpty()) {
                            for (i in 0 until output.length()) {
                                val item = output.optJSONObject(i) ?: continue
                                if (item.optString("type") == "function_call") {
                                    val key = item.optTrim("id").ifBlank { item.optTrim("call_id") }
                                    val builder = out.responsesToolBuilders.getOrPut(key) { ResponsesToolBuilder() }
                                    builder.callId = item.optTrim("call_id")
                                    builder.name = item.optTrim("name")
                                    builder.args = StringBuilder(item.optTrim("arguments"))
                                }
                            }
                        }
                    }
                    val status = response.optTrim("status")
                    out.stopReason = if (status.isNotBlank()) status else type
                    if (out.text.isEmpty()) {
                        val text = responsesOutputText(output)
                        if (text.isNotBlank()) out.text.append(text)
                    }
                }
            }
            "response.failed" -> {
                val response = root.optJSONObject("response")
                val error = response?.optJSONObject("error")?.optTrim("message")
                    ?: root.optJSONObject("error")?.optTrim("message")
                    ?: "Responses 请求失败"
                throw HarnessException(error)
            }
            "error" -> {
                errorFromJson(root)?.let { throw HarnessException(it) }
                throw HarnessException(root.optTrim("message").ifBlank { "Responses 流出错" })
            }
        }
    }

    private fun responsesOutputText(output: JSONArray?): String {
        if (output == null) return ""
        val sb = StringBuilder()
        for (i in 0 until output.length()) {
            val item = output.optJSONObject(i) ?: continue
            if (item.optString("type") != "message") continue
            val content = item.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val part = content.optJSONObject(j) ?: continue
                val text = part.optTrim("text")
                if (text.isNotEmpty()) sb.append(text)
            }
        }
        return sb.toString()
    }

    private fun parseAnthropicEvent(
        eventName: String?,
        data: String,
        out: OutcomeBuffer,
        onText: (String) -> Unit,
        onReasoning: (String) -> Unit,
    ) {
        val trimmed = data.trim()
        if (trimmed == "[DONE]" || trimmed.isEmpty()) return
        val root = safeObject(trimmed) ?: return
        val type = if (!root.isNull("type")) root.optTrim("type") else eventName.orEmpty()
        when (type) {
            "content_block_start" -> {
                val index = root.optInt("index", 0)
                val block = root.optJSONObject("content_block") ?: return
                val builder = AnthropicBlock(block.optString("type"))
                when (builder.type) {
                    "text" -> {
                        val text = block.optTrim("text")
                        if (text.isNotEmpty()) {
                            builder.text.append(text)
                            out.text.append(text)
                            onText(text)
                        }
                    }
                    "thinking" -> {
                        val thinking = block.optTrim("thinking")
                        if (thinking.isNotEmpty()) {
                            builder.thinking.append(thinking)
                            out.reasoning.append(thinking)
                            onReasoning(thinking)
                        }
                    }
                    "tool_use" -> {
                        builder.id = block.optTrim("id")
                        builder.name = block.optTrim("name")
                        val input = block.opt("input")
                        if (input is JSONObject && input.length() > 0) builder.args.append(input.toString())
                    }
                    "redacted_thinking" -> builder.raw = block.toString()
                }
                out.anthropicBlocks[index] = builder
            }
            "content_block_delta" -> {
                val index = root.optInt("index", 0)
                val delta = root.optJSONObject("delta") ?: return
                val builder = out.anthropicBlocks.getOrPut(index) {
                    AnthropicBlock(
                        when (delta.optString("type")) {
                            "text_delta" -> "text"
                            "thinking_delta", "signature_delta" -> "thinking"
                            "input_json_delta" -> "tool_use"
                            else -> "text"
                        },
                    )
                }
                when (delta.optString("type")) {
                    "text_delta" -> {
                        val text = delta.optTrim("text")
                        if (text.isNotEmpty()) {
                            builder.text.append(text)
                            out.text.append(text)
                            onText(text)
                        }
                    }
                    "thinking_delta" -> {
                        val thinking = delta.optTrim("thinking")
                        if (thinking.isNotEmpty()) {
                            builder.thinking.append(thinking)
                            out.reasoning.append(thinking)
                            onReasoning(thinking)
                        }
                    }
                    "signature_delta" -> builder.signature.append(delta.optTrim("signature"))
                    "input_json_delta" -> builder.args.append(delta.optTrim("partial_json"))
                }
            }
            "message_delta" -> {
                val stop = root.optJSONObject("delta")?.optTrim("stop_reason").orEmpty()
                if (stop.isNotEmpty()) out.stopReason = stop
            }
            "error" -> {
                errorFromJson(root)?.let { throw HarnessException(it) }
                throw HarnessException(root.optTrim("message").ifBlank { "Anthropic 流出错" })
            }
            "message_stop", "message_start", "content_block_stop", "ping" -> Unit
        }
    }

    private fun parseGeminiEvent(
        data: String,
        out: OutcomeBuffer,
        onText: (String) -> Unit,
        onReasoning: (String) -> Unit,
    ) {
        val trimmed = data.trim()
        if (trimmed == "[DONE]" || trimmed.isEmpty()) return
        val root = safeObject(trimmed) ?: return
        errorFromJson(root)?.let { throw HarnessException(it) }
        root.optJSONObject("promptFeedback")?.optTrim("blockReason")?.takeIf { it.isNotBlank() }?.let {
            throw HarnessException("Gemini 拦截了这次请求：$it")
        }
        val candidates = root.optJSONArray("candidates") ?: return
        for (i in 0 until candidates.length()) {
            val candidate = candidates.optJSONObject(i) ?: continue
            val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
            if (parts != null) {
                for (j in 0 until parts.length()) {
                    val part = parts.optJSONObject(j) ?: continue
                    val isThought = part.optBoolean("thought", false)
                    if (part.has("text") && !part.isNull("text")) {
                        val text = part.optTrim("text")
                        if (text.isNotEmpty()) {
                            if (isThought) {
                                out.reasoning.append(text)
                                onReasoning(text)
                            } else {
                                out.text.append(text)
                                onText(text)
                            }
                        }
                    }
                    val call = part.optJSONObject("functionCall")
                    if (call != null) {
                        val name = call.optTrim("name")
                        if (name.isNotEmpty()) {
                            val args = call.opt("args")
                            out.toolCalls.add(
                                LlmToolCall(
                                    id = "call_${UUID.randomUUID()}",
                                    name = name,
                                    argumentsJson = when (args) {
                                        is JSONObject -> args.toString()
                                        is String -> args
                                        else -> "{}"
                                    },
                                ),
                            )
                        }
                    }
                }
            }
            val finish = candidate.optTrim("finishReason")
            if (finish.isNotEmpty()) out.stopReason = finish
        }
    }

    private fun parseOllamaLine(
        line: String,
        out: OutcomeBuffer,
        onText: (String) -> Unit,
        onReasoning: (String) -> Unit,
    ) {
        val root = safeObject(line) ?: return
        errorFromJson(root)?.let { throw HarnessException(it) }
        val message = root.optJSONObject("message")
        if (message != null) {
            val content = message.optTrim("content")
            if (content.isNotEmpty()) {
                out.text.append(content)
                onText(content)
            }
            val thinking = if (!message.isNull("thinking")) message.optTrim("thinking") else message.optTrim("reasoning")
            if (thinking.isNotEmpty()) {
                out.reasoning.append(thinking)
                onReasoning(thinking)
            }
            val calls = message.optJSONArray("tool_calls")
            if (calls != null) {
                for (i in 0 until calls.length()) {
                    val tc = calls.optJSONObject(i) ?: continue
                    val fn = tc.optJSONObject("function") ?: tc
                    val name = fn.optTrim("name")
                    if (name.isEmpty()) continue
                    val rawArgs = fn.opt("arguments")
                    val args = when (rawArgs) {
                        is JSONObject -> rawArgs.toString()
                        is String -> rawArgs
                        else -> "{}"
                    }
                    out.toolCalls.add(
                        LlmToolCall(
                            id = tc.optTrim("id").ifBlank { "call_${UUID.randomUUID()}" },
                            name = name,
                            argumentsJson = args,
                        ),
                    )
                }
            }
        }
        if (root.optBoolean("done", false)) {
            out.stopReason = root.optTrim("done_reason").ifBlank { "stop" }
        }
    }

    // ---------------------------------------------------------------- stream plumbing

    private fun readSse(response: Response, onEvent: (String?, String) -> Unit) {
        val source = response.body?.source() ?: throw HarnessException("响应没有内容")
        var eventName: String? = null
        val data = StringBuilder()
        fun dispatch() {
            if (data.isNotEmpty()) {
                val payload = data.toString()
                data.setLength(0)
                val event = eventName
                eventName = null
                onEvent(event, payload)
            } else {
                eventName = null
            }
        }
        while (!source.exhausted()) {
            val line = source.readUtf8Line() ?: break
            when {
                line.isEmpty() -> dispatch()
                line.startsWith(":") -> Unit
                line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
                line.startsWith("data:") -> {
                    if (data.isNotEmpty()) data.append('\n')
                    data.append(line.removePrefix("data:").trimStart())
                }
            }
        }
        dispatch()
    }

    private fun readNdjson(response: Response, onLine: (String) -> Unit) {
        val source = response.body?.source() ?: throw HarnessException("响应没有内容")
        while (!source.exhausted()) {
            val line = source.readUtf8Line() ?: break
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) onLine(trimmed)
        }
    }

    private fun httpError(response: Response): String {
        val raw = try {
            response.body?.string().orEmpty()
        } catch (e: Exception) {
            ""
        }
        val message = if (raw.isNotBlank()) {
            try {
                val obj = JSONObject(raw)
                errorFromJson(obj) ?: obj.optTrim("message").ifBlank { raw.take(500) }
            } catch (e: Exception) {
                raw.take(500)
            }
        } else {
            response.message.ifBlank { "无响应内容" }
        }
        return "HTTP ${response.code}：$message"
    }

    private fun OutcomeBuffer.finish(provider: HarnessProvider): HarnessStreamOutcome {
        if (provider == HarnessProvider.OPENAI_CHAT || provider == HarnessProvider.COMPATIBLE ||
            provider == HarnessProvider.AZURE
        ) {
            chatToolBuilders.toSortedMap().values.forEach { builder ->
                if (builder.name.isNotBlank()) {
                    toolCalls.add(
                        LlmToolCall(
                            id = builder.id.ifBlank { "call_${UUID.randomUUID()}" },
                            name = builder.name,
                            argumentsJson = builder.args.toString().ifBlank { "{}" },
                        ),
                    )
                }
            }
        }
        if (provider == HarnessProvider.OPENAI_RESPONSES) {
            responsesToolBuilders.values.forEach { builder ->
                if (builder.name.isNotBlank()) {
                    toolCalls.add(
                        LlmToolCall(
                            id = builder.callId.ifBlank { builder.itemId.ifBlank { "call_${UUID.randomUUID()}" } },
                            name = builder.name,
                            argumentsJson = builder.args.toString().ifBlank { "{}" },
                        ),
                    )
                }
            }
        }
        if (provider == HarnessProvider.ANTHROPIC) {
            val rawBlocks = JSONArray()
            anthropicBlocks.toSortedMap().forEach { (_, block) ->
                when (block.type) {
                    "text" -> if (block.text.isNotEmpty()) {
                        rawBlocks.put(JSONObject().put("type", "text").put("text", block.text.toString()))
                    }
                    "thinking" -> if (block.thinking.isNotEmpty() || block.signature.isNotEmpty()) {
                        val obj = JSONObject().put("type", "thinking").put("thinking", block.thinking.toString())
                        if (block.signature.isNotEmpty()) obj.put("signature", block.signature.toString())
                        rawBlocks.put(obj)
                    }
                    "redacted_thinking" -> block.raw?.let { safeObject(it)?.let { o -> rawBlocks.put(o) } }
                    "tool_use" -> {
                        if (block.name.isNotBlank()) {
                            toolCalls.add(
                                LlmToolCall(
                                    id = block.id.ifBlank { "call_${UUID.randomUUID()}" },
                                    name = block.name,
                                    argumentsJson = block.args.toString().ifBlank { "{}" },
                                ),
                            )
                            rawBlocks.put(
                                JSONObject()
                                    .put("type", "tool_use")
                                    .put("id", block.id)
                                    .put("name", block.name)
                                    .put("input", parseJsonObjectOrEmpty(block.args.toString())),
                            )
                        }
                    }
                }
            }
            if (rawBlocks.length() > 0) rawAssistantContent = rawBlocks.toString()
        }
        return HarnessStreamOutcome(
            text = text.toString(),
            reasoning = reasoning.toString(),
            toolCalls = toolCalls.toList(),
            stopReason = stopReason,
            rawProvider = if (rawAssistantContent != null) provider.id else null,
            rawAssistantContent = rawAssistantContent,
        )
    }

    private fun chatUrl(base: String): String =
        if (base.contains("/chat/completions")) base else "$base/chat/completions"

    private fun responsesUrl(base: String): String =
        if (base.contains("/responses")) base else "$base/responses"

    private fun anthropicUrl(base: String): String = when {
        base.contains("/messages") -> base
        base.endsWith("/v1") -> "$base/messages"
        else -> "$base/v1/messages"
    }

    private fun geminiUrl(base: String, model: String): String {
        if (base.contains(":streamGenerateContent")) return base
        val normalized = model.removePrefix("models/")
        val encoded = URLEncoder.encode(normalized, "UTF-8").replace("+", "%20")
        val root = base.trimEnd('/')
        return if (root.endsWith("/models")) {
            "$root/$encoded:streamGenerateContent?alt=sse"
        } else {
            "$root/models/$encoded:streamGenerateContent?alt=sse"
        }
    }

    private fun openAiEffort(effort: ReasoningEffort): String =
        if (effort == ReasoningEffort.OFF) "none" else effort.wire

    private fun ollamaUrl(base: String): String = when {
        base.contains("/api/chat") -> base
        base.endsWith("/api") -> "$base/chat"
        else -> "$base/api/chat"
    }

    private fun azureUrl(base: String, profile: HarnessProfile): String {
        val version = URLEncoder.encode(profile.apiVersion.ifBlank { "2024-10-21" }, "UTF-8")
        if (base.contains("/chat/completions")) {
            return if (base.contains("api-version=")) base else "$base?api-version=$version"
        }
        val deployment = URLEncoder.encode(profile.model, "UTF-8").replace("+", "%20")
        return if (base.endsWith("/openai")) {
            "$base/deployments/$deployment/chat/completions?api-version=$version"
        } else {
            "$base/openai/deployments/$deployment/chat/completions?api-version=$version"
        }
    }

    private fun safeObject(raw: String): JSONObject? = try {
        JSONObject(raw)
    } catch (e: Exception) {
        null
    }

    private fun errorFromJson(root: JSONObject): String? {
        if (!root.has("error") || root.isNull("error")) return null
        return when (val err = root.opt("error")) {
            is JSONObject -> err.optTrim("message").ifBlank { err.toString() }
            is String -> err
            else -> err?.toString()
        }
    }

    private fun extractText(value: Any?): String? = when (value) {
        is String -> value
        is JSONArray -> buildString {
            for (i in 0 until value.length()) {
                when (val item = value.opt(i)) {
                    is String -> append(item)
                    is JSONObject -> append(item.optTrim("text").ifBlank { item.optTrim("content") })
                }
            }
        }
        else -> null
    }

    private fun parseJsonObjectOrEmpty(raw: String?): JSONObject = try {
        if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
    } catch (e: Exception) {
        JSONObject()
    }

    private class ToolBuilder {
        var id: String = ""
        var name: String = ""
        val args = StringBuilder()
    }

    private class ResponsesToolBuilder {
        var itemId: String = ""
        var callId: String = ""
        var name: String = ""
        var args = StringBuilder()
    }

    private class AnthropicBlock(val type: String) {
        var id: String = ""
        var name: String = ""
        val text = StringBuilder()
        val thinking = StringBuilder()
        val signature = StringBuilder()
        val args = StringBuilder()
        var raw: String? = null
    }

    private class OutcomeBuffer {
        val text = StringBuilder()
        val reasoning = StringBuilder()
        val toolCalls = mutableListOf<LlmToolCall>()
        var stopReason: String? = null
        var rawAssistantContent: String? = null
        val chatToolBuilders = TreeMap<Int, ToolBuilder>()
        val responsesToolBuilders = LinkedHashMap<String, ResponsesToolBuilder>()
        val anthropicBlocks = TreeMap<Int, AnthropicBlock>()
    }

    private companion object {
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

private fun JSONObject.optTrim(name: String): String =
    if (!has(name) || isNull(name)) "" else optString(name, "").trim()
