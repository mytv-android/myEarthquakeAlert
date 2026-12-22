package com.github.mytv.myearthquakealert.harness

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

class HarnessViewModel(
    private val app: MyEarthQuakeAlertApp,
    private val quakesVm: QuakesViewModel,
) : ViewModel() {

    private val store = HarnessStore(app)
    private val secrets = HarnessSecrets(app)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val client = HarnessLlmClient(httpClient)

    @Volatile
    var currentScreen: String = "设置"

    private val _uiState = MutableStateFlow(
        store.load().let { config ->
            HarnessUiState(
                config = config,
                currentAgentLabel = HarnessAgents.byId(config.selectedAgentId)?.name ?: HarnessAgents.companion().name,
            )
        },
    )
    val uiState: StateFlow<HarnessUiState> = _uiState.asStateFlow()

    private val _navigation = MutableSharedFlow<HarnessNavRequest>(extraBufferCapacity = 4)
    val navigation: SharedFlow<HarnessNavRequest> = _navigation.asSharedFlow()

    private val tools = HarnessTools(
        app = app,
        quakesState = { quakesVm.state.value },
        navigate = { request -> _navigation.tryEmit(request) },
        currentScreen = { currentScreen },
    )

    private var history: MutableList<LlmTurn> = mutableListOf()
    private var sendJob: Job? = null
    private var testJob: Job? = null
    private var approvalDeferred: CompletableDeferred<Boolean>? = null
    private var turnSeq = 0L
    private var activeTurnId = 0L

    // ---------------------------------------------------------------- public commands

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _uiState.value.running) return
        val current = _uiState.value
        val agent = HarnessAgents.byId(current.config.selectedAgentId) ?: HarnessAgents.companion()
        val profile = current.config.profileFor(agent.id)
        if (profile == null) {
            _uiState.update { it.copy(lastError = "请先在 myHarness 设置中配置模型连接。") }
            return
        }
        val apiKey = secrets.get(profile.id).orEmpty()
        if (profile.provider.needsKey && apiKey.isBlank()) {
            _uiState.update { it.copy(lastError = "请先在 myHarness 设置中填写 ${profile.provider.label} 的 API Key。") }
            return
        }
        val sessionHistory = history
        sessionHistory.add(LlmTurn.user(trimmed))
        _uiState.update {
            it.copy(
                messages = it.messages + HarnessChatMessage(role = HarnessMessageRole.USER, text = trimmed),
                running = true,
                statusLabel = "正在思考…",
                pendingApproval = null,
                lastError = null,
                currentAgentLabel = agent.name,
            )
        }
        sendJob?.cancel()
        val turnId = ++turnSeq
        activeTurnId = turnId
        sendJob = viewModelScope.launch {
            try {
                runAgentLoop(
                    profile = profile,
                    apiKey = apiKey,
                    agent = agent,
                    llmHistory = sessionHistory,
                    depth = 0,
                    uiVisible = true,
                )
                if (activeTurnId == turnId) {
                    _uiState.update { it.copy(running = false, statusLabel = null, pendingApproval = null) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (activeTurnId == turnId) {
                    val message = e.message ?: e.javaClass.simpleName
                    _uiState.update { state ->
                        val cleaned = state.messages
                            .filterNot { it.streaming && it.text.isBlank() && it.reasoning.isBlank() && it.toolCards.isEmpty() }
                            .map { if (it.streaming) it.copy(streaming = false) else it }
                        state.copy(
                            running = false,
                            statusLabel = null,
                            pendingApproval = null,
                            lastError = message,
                            messages = cleaned + HarnessChatMessage(
                                role = HarnessMessageRole.ASSISTANT,
                                text = "请求失败：$message",
                                error = true,
                            ),
                        )
                    }
                }
            } finally {
                if (activeTurnId == turnId) {
                    approvalDeferred?.cancel()
                    approvalDeferred = null
                    _uiState.update { state ->
                        state.copy(
                            running = false,
                            statusLabel = null,
                            pendingApproval = null,
                            messages = state.messages.map { if (it.streaming) it.copy(streaming = false) else it },
                        )
                    }
                }
            }
        }
    }

    fun cancel() {
        activeTurnId = ++turnSeq
        sendJob?.cancel()
        approvalDeferred?.cancel()
        approvalDeferred = null
        _uiState.update { state ->
            state.copy(
                running = false,
                statusLabel = null,
                pendingApproval = null,
                messages = state.messages.map { if (it.streaming) it.copy(streaming = false) else it },
            )
        }
    }

    fun clearConversation() {
        activeTurnId = ++turnSeq
        sendJob?.cancel()
        approvalDeferred?.cancel()
        approvalDeferred = null
        history = mutableListOf()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                running = false,
                statusLabel = null,
                pendingApproval = null,
                undo = null,
                lastError = null,
            )
        }
    }

    fun approvePending(approved: Boolean) {
        val deferred = approvalDeferred ?: return
        _uiState.update {
            it.copy(
                pendingApproval = null,
                statusLabel = if (approved) "已确认，执行中…" else "已拒绝，返回模型…",
            )
        }
        deferred.complete(approved)
    }

    fun clearLastError() {
        _uiState.update { it.copy(lastError = null) }
    }

    fun selectAgent(agentId: String?) {
        val id = agentId?.let { HarnessAgents.byId(it)?.id }
        val config = _uiState.value.config.copy(selectedAgentId = id)
        store.save(config)
        _uiState.update {
            it.copy(
                config = config,
                currentAgentLabel = HarnessAgents.byId(id)?.name ?: HarnessAgents.companion().name,
            )
        }
    }

    fun setAgentProfile(agentId: String, profileId: String?) {
        if (HarnessAgents.byId(agentId) == null) return
        val config = _uiState.value.config
        val map = config.agentProfileIds.toMutableMap()
        if (profileId == null || config.profiles.none { it.id == profileId }) {
            map.remove(agentId)
        } else {
            map[agentId] = profileId
        }
        val next = config.copy(agentProfileIds = map)
        store.save(next)
        _uiState.update { it.copy(config = next) }
    }

    fun newProfile(provider: HarnessProvider): HarnessProfile = HarnessProfile(
        id = "profile_${UUID.randomUUID().toString().take(8)}",
        name = provider.label,
        provider = provider,
        baseUrl = provider.defaultBaseUrl,
        model = provider.defaultModel,
    )

    fun saveProfile(profile: HarnessProfile, apiKeyInput: String?): Boolean {
        if (apiKeyInput != null) {
            if (!secrets.save(profile.id, apiKeyInput)) {
                _uiState.update { it.copy(lastError = "无法把 API Key 加密保存到系统密钥库（Android Keystore）。") }
                return false
            }
        }
        val config = _uiState.value.config.withProfile(profile)
        store.save(config)
        testJob?.cancel()
        _uiState.update {
            it.copy(
                config = config,
                lastError = null,
                testState = HarnessTestState.Idle,
                secretsVersion = it.secretsVersion + if (apiKeyInput != null) 1 else 0,
            )
        }
        return true
    }

    fun selectProfile(profileId: String) {
        val config = _uiState.value.config
        if (config.profiles.none { it.id == profileId }) return
        val next = config.copy(activeProfileId = profileId)
        store.save(next)
        testJob?.cancel()
        _uiState.update { it.copy(config = next, testState = HarnessTestState.Idle) }
    }

    fun deleteProfile(profileId: String) {
        val config = _uiState.value.config
        val remaining = config.profiles.filterNot { it.id == profileId }
        val next = config.copy(
            profiles = remaining,
            activeProfileId = if (config.activeProfileId == profileId) remaining.firstOrNull()?.id else config.activeProfileId,
            agentProfileIds = config.agentProfileIds.filterValues { it != profileId },
        )
        secrets.delete(profileId)
        store.save(next)
        testJob?.cancel()
        _uiState.update {
            it.copy(
                config = next,
                testState = HarnessTestState.Idle,
                secretsVersion = it.secretsVersion + 1,
            )
        }
    }

    fun clearApiKey(profileId: String) {
        secrets.delete(profileId)
        testJob?.cancel()
        _uiState.update { it.copy(testState = HarnessTestState.Idle, secretsVersion = it.secretsVersion + 1) }
    }

    fun hasApiKey(profileId: String): Boolean = secrets.has(profileId)

    fun testConnection(profile: HarnessProfile, apiKeyInput: String?) {
        val key = apiKeyInput?.takeIf { apiKeyInput.isNotBlank() } ?: secrets.get(profile.id).orEmpty()
        if (profile.provider.needsKey && key.isBlank()) {
            _uiState.update { it.copy(testState = HarnessTestState.Failure("请先填写 API Key 再测试。")) }
            return
        }
        testJob?.cancel()
        _uiState.update { it.copy(testState = HarnessTestState.Running) }
        testJob = viewModelScope.launch {
            val started = SystemClock.elapsedRealtime()
            try {
                val outcome = client.stream(
                    profile = profile,
                    apiKey = key,
                    turns = listOf(LlmTurn.user("请只回复 OK")),
                    systemPrompt = "这是连接测试。只回复 OK。",
                    tools = emptyList(),
                )
                val latency = SystemClock.elapsedRealtime() - started
                val preview = outcome.text.trim().take(240).ifBlank { "（连接成功，但端到端返回了空文本）" }
                _uiState.update { it.copy(testState = HarnessTestState.Success(preview, latency)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update { it.copy(testState = HarnessTestState.Failure(e.message ?: e.javaClass.simpleName)) }
            }
        }
    }

    fun undoLastSettings() {
        val undo = _uiState.value.undo ?: return
        if (_uiState.value.running) {
            _uiState.update { it.copy(lastError = "请等当前任务结束或先停止生成，再撤销上次修改。") }
            return
        }
        _uiState.update { it.copy(running = true, statusLabel = "正在撤销上次修改…", lastError = null) }
        viewModelScope.launch {
            try {
                val result = tools.undo(undo)
                history.add(
                    LlmTurn.user(
                        "系统事件：用户已在应用界面中撤销了最近一次修改（${undo.toolName}）。" +
                            "此前关于设置或位置的结论可能已过时；回答当前设置或位置相关问题前，请重新调用 settings.query、location.get_config 或 location.resolve 确认。",
                    ),
                )
                history.add(
                    LlmTurn.assistant(
                        "已记录：用户撤销了最近的修改，之前关于设置或位置的结论可能已过时；需要时会重新读取当前状态。",
                    ),
                )
                _uiState.update { state ->
                    state.copy(
                        running = false,
                        statusLabel = null,
                        undo = null,
                        messages = state.messages + HarnessChatMessage(
                            role = HarnessMessageRole.ASSISTANT,
                            text = result.summary ?: "已撤销上次修改",
                            toolCards = listOf(
                                HarnessToolCard(
                                    id = UUID.randomUUID().toString(),
                                    name = undo.toolName,
                                    label = "撤销上次修改",
                                    risk = HarnessToolRisk.WRITE,
                                    status = HarnessToolStatus.DONE,
                                    summary = result.summary,
                                    detail = result.detail,
                                ),
                            ),
                        ),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        running = false,
                        statusLabel = null,
                        lastError = e.message ?: "撤销失败",
                    )
                }
            }
        }
    }

    override fun onCleared() {
        sendJob?.cancel()
        testJob?.cancel()
        approvalDeferred?.cancel()
        super.onCleared()
    }

    // ---------------------------------------------------------------- agent loop

    private suspend fun runAgentLoop(
        profile: HarnessProfile,
        apiKey: String,
        agent: HarnessAgent,
        llmHistory: MutableList<LlmTurn>,
        depth: Int,
        uiVisible: Boolean,
    ): String {
        val maxSteps = profile.maxSteps.coerceIn(2, 16)
        val maxToolCalls = 16
        var toolCallsUsed = 0
        var lastText = ""
        for (step in 0 until maxSteps) {
            currentCoroutineContext().ensureActive()
            val assistantUiId = if (uiVisible) UUID.randomUUID().toString() else null
            if (assistantUiId != null) {
                _uiState.update { state ->
                    state.copy(
                        running = true,
                        statusLabel = if (step == 0) "正在思考…" else "继续处理…",
                        messages = state.messages + HarnessChatMessage(
                            id = assistantUiId,
                            role = HarnessMessageRole.ASSISTANT,
                            streaming = true,
                            agentName = agent.name,
                        ),
                    )
                }
            }
            val allowedTools = HarnessAgents.toolsFor(agent, tools.definitions)
                .filter { name -> !(depth > 0 && name.name == "agent.ask") }
            val systemPrompt = HarnessAgents.buildSystemPrompt(agent, profile, currentScreen) +
                if (depth > 0) {
                    "\n\n你正在作为专家 Agent 协助主控 Agent。只回答交给你的子问题，不要再调用 agent.ask。"
                } else {
                    ""
                }
            val outcome = client.stream(
                profile = profile,
                apiKey = apiKey,
                turns = llmHistory.toList(),
                systemPrompt = systemPrompt,
                tools = allowedTools,
                onText = { delta -> if (assistantUiId != null) appendText(assistantUiId, delta) },
                onReasoning = { delta -> if (assistantUiId != null) appendReasoning(assistantUiId, delta) },
            )
            llmHistory.add(
                LlmTurn.assistant(
                    text = outcome.text,
                    reasoning = outcome.reasoning,
                    toolCalls = outcome.toolCalls,
                    rawProvider = outcome.rawProvider,
                    rawAssistantContent = outcome.rawAssistantContent,
                ),
            )
            if (assistantUiId != null) {
                _uiState.update { state ->
                    state.copy(messages = state.messages.map { message ->
                        if (message.id == assistantUiId) {
                            message.copy(
                                text = outcome.text,
                                reasoning = outcome.reasoning,
                                streaming = false,
                            )
                        } else {
                            message
                        }
                    })
                }
            }
            if (outcome.text.isNotBlank()) lastText = outcome.text
            if (outcome.toolCalls.isEmpty()) {
                if (outcome.text.isBlank()) {
                    throw HarnessException(
                        "模型没有返回回答文本。可能是推理预算/输出上限被耗尽，或端点返回了空响应；请降低推理级别或检查模型配置后重试。",
                    )
                }
                return outcome.text
            }
            if (toolCallsUsed + outcome.toolCalls.size > maxToolCalls) {
                throw HarnessException("单次任务的工具调用超过上限（$maxToolCalls 次），已停止。")
            }
            for (call in outcome.toolCalls) {
                currentCoroutineContext().ensureActive()
                toolCallsUsed++
                val cardId = UUID.randomUUID().toString()
                if (assistantUiId != null) {
                    addToolCard(
                        assistantUiId,
                        HarnessToolCard(
                            id = cardId,
                            name = call.name,
                            label = toolLabel(call.name),
                            risk = tools.riskOf(call.name),
                            status = HarnessToolStatus.RUNNING,
                            argumentsPreview = call.argumentsJson.take(600),
                        ),
                    )
                    _uiState.update { it.copy(statusLabel = "执行工具：${toolLabel(call.name)}") }
                }
                val result = executeToolCall(
                    call = call,
                    agent = agent,
                    profile = profile,
                    apiKey = apiKey,
                    depth = depth,
                    assistantUiId = assistantUiId,
                    cardId = cardId,
                )
                llmHistory.add(LlmTurn.tool(call, result.content, result.isError))
                if (assistantUiId != null) {
                    val status = when {
                        result.denied -> HarnessToolStatus.DENIED
                        result.isError -> HarnessToolStatus.ERROR
                        else -> HarnessToolStatus.DONE
                    }
                    updateToolCard(assistantUiId, cardId) { card ->
                        card.copy(
                            status = status,
                            summary = result.summary ?: if (result.isError) "工具失败" else "完成",
                            detail = result.detail ?: result.content,
                        )
                    }
                }
                if (result.undo != null) {
                    _uiState.update { it.copy(undo = result.undo) }
                }
            }
        }
        throw HarnessException(
            "已达到最大推理步数（$maxSteps），已停止。" +
                if (lastText.isNotBlank()) "已收到的最后文本：$lastText" else "可在 myHarness 设置中调高步数或简化问题后重试。",
        )
    }

    private suspend fun executeToolCall(
        call: LlmToolCall,
        agent: HarnessAgent,
        profile: HarnessProfile,
        apiKey: String,
        depth: Int,
        assistantUiId: String?,
        cardId: String,
    ): HarnessToolResult {
        if (!HarnessAgents.hasTool(agent, call.name) || (depth > 0 && call.name == "agent.ask")) {
            return HarnessToolResult(
                content = errorJson("工具 ${call.name} 不在当前 Agent（${agent.name}）的允许范围内。"),
                isError = true,
                summary = "当前 Agent 不允许调用 ${call.name}",
            )
        }
        if (call.name == "agent.ask") {
            return delegateToAgent(call, agent, profile, apiKey, depth, assistantUiId, cardId)
        }
        if (tools.isWrite(call.name)) {
            val approval = try {
                tools.previewApproval(call)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                val message = e.message ?: "工具参数无效"
                return HarnessToolResult(
                    content = errorJson(message),
                    isError = true,
                    summary = message,
                    detail = message,
                )
            }
            if (assistantUiId != null) {
                updateToolCard(assistantUiId, cardId) {
                    it.copy(status = HarnessToolStatus.WAITING_APPROVAL, summary = approval.title)
                }
            }
            val deferred = CompletableDeferred<Boolean>()
            approvalDeferred = deferred
            _uiState.update { it.copy(pendingApproval = approval, statusLabel = "等待确认：${approval.title}") }
            val decision = try {
                deferred.await()
            } finally {
                if (approvalDeferred === deferred) approvalDeferred = null
                _uiState.update { state ->
                    if (state.pendingApproval?.id == approval.id) state.copy(pendingApproval = null) else state
                }
            }
            if (!decision) {
                return HarnessToolResult(
                    content = errorJson("用户拒绝了该操作，没有做任何修改。不要声称已执行；可以询问用户是否希望采用其他方案。"),
                    isError = true,
                    summary = "用户拒绝了操作，未做任何修改",
                    detail = "未执行 ${call.name}",
                    denied = true,
                )
            }
            if (assistantUiId != null) {
                updateToolCard(assistantUiId, cardId) {
                    it.copy(status = HarnessToolStatus.RUNNING, summary = "已确认，执行中…")
                }
            }
            _uiState.update { it.copy(statusLabel = "执行工具：${toolLabel(call.name)}") }
        }
        return try {
            tools.execute(call)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            val message = e.message ?: "工具执行失败"
            HarnessToolResult(
                content = errorJson(message),
                isError = true,
                summary = message,
                detail = message,
            )
        }
    }

    private suspend fun delegateToAgent(
        call: LlmToolCall,
        callerAgent: HarnessAgent,
        profile: HarnessProfile,
        apiKey: String,
        depth: Int,
        assistantUiId: String?,
        cardId: String,
    ): HarnessToolResult {
        if (depth > 0) {
            return HarnessToolResult(
                content = errorJson("专家 Agent 不能再次调用 agent.ask；最多协作一层。"),
                isError = true,
                summary = "专家 Agent 不能再次邀请专家",
            )
        }
        val root = try {
            JSONObject(call.argumentsJson)
        } catch (e: Exception) {
            return HarnessToolResult(errorJson("agent.ask 参数不是有效 JSON 对象"), isError = true, summary = "agent.ask 参数无效")
        }
        val targetId = jsonTrim(root, "agent")
        val question = jsonTrim(root, "question")
        val context = jsonTrim(root, "context")
        val target = HarnessAgents.byId(targetId)
            ?.takeIf { it.id != HarnessAgents.COMPANION }
            ?: return HarnessToolResult(
                errorJson("未知专家 Agent：$targetId。可用：alert_reliability、seismic_analyst、place_context、alert_policy"),
                isError = true,
                summary = "未知专家 Agent：$targetId",
            )
        if (target.id == callerAgent.id) {
            return HarnessToolResult(
                errorJson("${target.name} 已经是当前主导 Agent，无需再邀请自己。"),
                isError = true,
                summary = "无需邀请当前 Agent 自己",
            )
        }
        if (question.isBlank()) {
            return HarnessToolResult(errorJson("agent.ask 需要 question"), isError = true, summary = "缺少子问题")
        }
        if (assistantUiId != null) {
            updateToolCard(assistantUiId, cardId) { it.copy(summary = "邀请 ${target.name} 协作…") }
        }
        _uiState.update { it.copy(statusLabel = "邀请 ${target.name} 协作…") }
        val prompt = buildString {
            if (context.isNotBlank()) {
                appendLine("主控提供的相关上下文：")
                appendLine(context)
                appendLine()
            }
            append(question)
        }
        val subHistory = mutableListOf(LlmTurn.user(prompt))
        val targetProfile = _uiState.value.config.agentProfileIds[target.id]
            ?.let { profileId -> _uiState.value.config.profiles.firstOrNull { it.id == profileId } }
            ?: profile
        val targetKey = if (targetProfile.id == profile.id) apiKey else secrets.get(targetProfile.id).orEmpty()
        if (targetProfile.provider.needsKey && targetKey.isBlank()) {
            return HarnessToolResult(
                content = errorJson("${target.name} 的覆盖连接（${targetProfile.provider.label}）缺少 API Key，请先在 myHarness 设置中填写或改为继承。"),
                isError = true,
                summary = "${target.name} 的覆盖连接缺少 API Key",
            )
        }
        return try {
            val answer = runAgentLoop(
                profile = targetProfile,
                apiKey = targetKey,
                agent = target,
                llmHistory = subHistory,
                depth = depth + 1,
                uiVisible = false,
            )
            val data = JSONObject()
                .put("agent", target.id)
                .put("agent_name", target.name)
                .put("answer", answer)
            HarnessToolResult(
                content = data.toString(),
                summary = "${target.name} 已返回意见",
                detail = answer,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            val message = e.message ?: "专家 Agent 执行失败"
            HarnessToolResult(
                content = errorJson(message),
                isError = true,
                summary = "邀请 ${target.name} 失败：$message",
                detail = message,
            )
        }
    }

    // ---------------------------------------------------------------- UI message helpers

    private fun appendText(messageId: String, delta: String) {
        if (delta.isEmpty()) return
        _uiState.update { state ->
            state.copy(messages = state.messages.map { message ->
                if (message.id == messageId) message.copy(text = message.text + delta, streaming = true) else message
            })
        }
    }

    private fun appendReasoning(messageId: String, delta: String) {
        if (delta.isEmpty()) return
        _uiState.update { state ->
            state.copy(messages = state.messages.map { message ->
                if (message.id == messageId) message.copy(reasoning = message.reasoning + delta, streaming = true) else message
            })
        }
    }

    private fun addToolCard(messageId: String, card: HarnessToolCard) {
        _uiState.update { state ->
            state.copy(messages = state.messages.map { message ->
                if (message.id == messageId) message.copy(toolCards = message.toolCards + card) else message
            })
        }
    }

    private fun updateToolCard(messageId: String, cardId: String, transform: (HarnessToolCard) -> HarnessToolCard) {
        _uiState.update { state ->
            state.copy(messages = state.messages.map { message ->
                if (message.id == messageId) {
                    message.copy(toolCards = message.toolCards.map { card -> if (card.id == cardId) transform(card) else card })
                } else {
                    message
                }
            })
        }
    }

    private fun toolLabel(name: String): String = TOOL_LABELS[name] ?: name

    private fun errorJson(message: String): String = JSONObject().put("error", message).toString()

    private fun jsonTrim(obj: JSONObject, key: String): String =
        if (!obj.has(key) || obj.isNull(key)) "" else obj.optString(key, "").trim()

    companion object {
        fun Factory(app: MyEarthQuakeAlertApp, quakesVm: QuakesViewModel): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(HarnessViewModel::class.java)) {
                        return HarnessViewModel(app, quakesVm) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }

        private val TOOL_LABELS = mapOf(
            "app.get_context" to "读取应用上下文",
            "app.open_page" to "打开页面",
            "monitor.get_status" to "读取监测状态",
            "diagnostics.get_metrics" to "读取诊断指标",
            "diagnostics.run_checks" to "运行端到端自检",
            "diagnostics.query_events" to "筛选诊断日志",
            "settings.query" to "读取设置",
            "settings.apply_patch" to "修改设置",
            "monitor.set_enabled" to "切换后台监测",
            "quake_history.query" to "查询预警记录",
            "quakes.search" to "搜索地震目录",
            "quakes.get" to "读取地震详情",
            "location.resolve" to "读取位置摘要",
            "updates.check" to "检查更新",
            "impact.explain" to "估算本地影响",
            "alert_policy.simulate" to "模拟预警策略",
            "sources.compare" to "比较数据源",
            "offline_map.get_status" to "读取离线地图状态",
            "agent.ask" to "邀请专家 Agent",
            "skill.load" to "加载领域方法",
        )
    }
}
