package com.github.mytv.myearthquakealert.harness

import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import com.github.mytv.myearthquakealert.wear.WireHarnessAsk
import com.github.mytv.myearthquakealert.wear.WireHarnessReply
import com.github.mytv.myearthquakealert.wear.WireHarnessTool
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Headless phone-side runner for myHarness questions sent from the Wear OS app. The watch
 * never holds API keys or conversations: the phone uses its configured profile/tools and
 * returns only a short answer and tool receipts. Write tools are refused here because
 * approval must happen in the phone's myHarness UI.
 */
object HarnessWearRelay {

    private const val MAX_REPLY_CHARS = 1400
    private const val MAX_QUESTION_CHARS = 1000
    private const val MAX_TOOL_CALLS = 16

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
    private val client: HarnessLlmClient by lazy { HarnessLlmClient(httpClient) }

    suspend fun answer(
        app: MyEarthQuakeAlertApp,
        ask: WireHarnessAsk,
        send: (WireHarnessReply) -> Unit,
    ): WireHarnessReply {
        val question = ask.question.trim()
        val requestId = ask.requestId.ifBlank { "watch_${System.currentTimeMillis()}" }
        var lastReply: WireHarnessReply? = null
        fun publish(
            state: String,
            text: String = "",
            toolCalls: List<WireHarnessTool> = emptyList(),
            error: String? = null,
        ): WireHarnessReply {
            val reply = WireHarnessReply(
                requestId = requestId,
                state = state,
                text = clip(text),
                toolCalls = toolCalls.takeLast(8),
                error = error,
                sentAt = System.currentTimeMillis(),
            )
            lastReply = reply
            send(reply)
            return reply
        }

        if (question.isBlank()) {
            return publish(WireHarnessReply.STATE_ERROR, error = "问题不能为空。")
        }
        if (question.length > MAX_QUESTION_CHARS) {
            return publish(WireHarnessReply.STATE_ERROR, error = "问题太长，请缩短后在手表上重试，或到手机 myHarness 提问。")
        }

        val config = HarnessStore(app).load()
        val agent = ask.agentId?.let(HarnessAgents::byId)
            ?: config.selectedAgentId?.let(HarnessAgents::byId)
            ?: HarnessAgents.companion()
        val profile = config.profileFor(agent.id)
            ?: return publish(
                WireHarnessReply.STATE_ERROR,
                error = "请先在手机 myHarness 中配置模型连接。",
            )
        val apiKey = HarnessSecrets(app).get(profile.id).orEmpty()
        if (profile.provider.needsKey && apiKey.isBlank()) {
            return publish(
                WireHarnessReply.STATE_ERROR,
                error = "请先在手机 myHarness 中填写 ${profile.provider.label} 的 API Key。",
            )
        }

        publish(WireHarnessReply.STATE_RUNNING, text = "${agent.name} 正在手机端回答…")

        val tools = HarnessTools(
            app = app,
            quakesState = { QuakesViewModel.UiState() },
            navigate = {},
            currentScreen = { "手表 myHarness" },
        )
        val toolStates = mutableListOf<WireHarnessTool>()

        fun publishProgress(text: String) {
            publish(
                WireHarnessReply.STATE_RUNNING,
                text = text,
                toolCalls = toolStates.toList(),
            )
        }

        return try {
            val answer = runLoop(
                profile = profile,
                apiKey = apiKey,
                agent = agent,
                question = question,
                tools = tools,
                depth = 0,
                onToolStart = { call ->
                    toolStates.add(
                        WireHarnessTool(
                            name = call.name,
                            label = toolLabel(call.name),
                            risk = tools.riskOf(call.name).name,
                            status = HarnessToolStatus.RUNNING.name,
                        ),
                    )
                    publishProgress("正在${toolLabel(call.name)}…")
                    toolStates.lastIndex
                },
                onToolEnd = { index, result ->
                    toolStates[index] = toolStates[index].copy(
                        status = when {
                            result.denied -> HarnessToolStatus.DENIED.name
                            result.isError -> HarnessToolStatus.ERROR.name
                            else -> HarnessToolStatus.DONE.name
                        },
                        summary = result.summary ?: if (result.isError) "工具失败" else "完成",
                    )
                    publishProgress("")
                },
            )
            publish(
                WireHarnessReply.STATE_DONE,
                text = answer,
                toolCalls = toolStates.toList(),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            publish(
                WireHarnessReply.STATE_ERROR,
                toolCalls = toolStates.toList(),
                error = e.message?.take(360) ?: e.javaClass.simpleName,
            )
        }
    }

    private suspend fun runLoop(
        profile: HarnessProfile,
        apiKey: String,
        agent: HarnessAgent,
        question: String,
        tools: HarnessTools,
        depth: Int,
        onToolStart: (LlmToolCall) -> Int,
        onToolEnd: (Int, HarnessToolResult) -> Unit,
    ): String {
        val history = mutableListOf(LlmTurn.user(question))
        val maxSteps = profile.maxSteps.coerceIn(2, 16)
        var toolCallsUsed = 0
        var lastText = ""
        val allowedTools = HarnessAgents.toolsFor(agent, tools.definitions)
            .filter { def ->
                def.name != "app.open_page" &&
                    !(depth > 0 && def.name == "agent.ask")
            }
        val basePrompt = HarnessAgents.buildSystemPrompt(agent, profile, "手表 myHarness")
        val systemPrompt = buildString {
            append(basePrompt)
            appendLine()
            appendLine("## 手表端回答约束")
            appendLine("- 你正在回复手表用户，请用简洁的中文短段落（尽量不超过 180 字），避免长表格和长列表。")
            appendLine("- app.open_page 在手表端不可用；不要声称已在手机上打开页面。")
            appendLine("- 任何修改设置或开关后台监测的操作都必须在手机 myHarness 中由用户确认；工具被拒绝时如实说明，不要绕过。")
            if (depth > 0) {
                appendLine("- 你正在作为专家 Agent 协助主控 Agent。只回答交给你的子问题，不要再调用 agent.ask。")
            }
        }.trim()

        for (step in 0 until maxSteps) {
            val outcome = client.stream(
                profile = profile,
                apiKey = apiKey,
                turns = history.toList(),
                systemPrompt = systemPrompt,
                tools = allowedTools,
            )
            history.add(
                LlmTurn.assistant(
                    text = outcome.text,
                    reasoning = outcome.reasoning,
                    toolCalls = outcome.toolCalls,
                    rawProvider = outcome.rawProvider,
                    rawAssistantContent = outcome.rawAssistantContent,
                ),
            )
            if (outcome.text.isNotBlank()) lastText = outcome.text
            if (outcome.toolCalls.isEmpty()) {
                if (outcome.text.isBlank()) {
                    throw HarnessException(
                        "模型没有返回回答文本。可能是推理预算/输出上限被耗尽，或端点返回了空响应。",
                    )
                }
                return outcome.text
            }
            if (toolCallsUsed + outcome.toolCalls.size > MAX_TOOL_CALLS) {
                throw HarnessException("单次任务的工具调用超过上限（$MAX_TOOL_CALLS 次），已停止。")
            }
            for (call in outcome.toolCalls) {
                toolCallsUsed++
                val toolIndex = onToolStart(call)
                val result = executeToolCall(
                    call = call,
                    agent = agent,
                    profile = profile,
                    apiKey = apiKey,
                    depth = depth,
                    tools = tools,
                )
                if (toolIndex >= 0) onToolEnd(toolIndex, result)
                history.add(LlmTurn.tool(call, result.content, result.isError))
            }
        }
        throw HarnessException(
            "已达到最大推理步数（$maxSteps），已停止。" +
                if (lastText.isNotBlank()) "已收到的部分内容：${lastText.take(240)}" else "请在手机 myHarness 设置中调高步数或简化问题。",
        )
    }

    private suspend fun executeToolCall(
        call: LlmToolCall,
        agent: HarnessAgent,
        profile: HarnessProfile,
        apiKey: String,
        depth: Int,
        tools: HarnessTools,
    ): HarnessToolResult {
        if (!HarnessAgents.hasTool(agent, call.name) || call.name == "app.open_page" || (depth > 0 && call.name == "agent.ask")) {
            return HarnessToolResult(
                content = errorJson("工具 ${call.name} 不在手表端的允许范围内。"),
                isError = true,
                summary = "手表端不允许调用 ${call.name}",
            )
        }
        if (call.name == "agent.ask") {
            return delegateToAgent(call, agent, profile, apiKey, depth, tools)
        }
        if (tools.isWrite(call.name)) {
            return HarnessToolResult(
                content = errorJson(
                    "手表端不能确认写操作，未做任何修改。请让用户在手机上打开 myHarness，查看差异并确认后再执行。",
                ),
                isError = true,
                summary = "需要在手机 myHarness 中确认",
                detail = "手表端已拒绝 ${call.name}，未修改任何设置或位置。",
                denied = true,
            )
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
        tools: HarnessTools,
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
            return HarnessToolResult(
                content = errorJson("agent.ask 参数不是有效 JSON 对象"),
                isError = true,
                summary = "agent.ask 参数无效",
            )
        }
        val targetId = jsonTrim(root, "agent")
        val question = jsonTrim(root, "question")
        val context = jsonTrim(root, "context")
        val target = HarnessAgents.byId(targetId)
            ?.takeIf { it.id != HarnessAgents.COMPANION }
            ?: return HarnessToolResult(
                content = errorJson("未知专家 Agent：$targetId。"),
                isError = true,
                summary = "未知专家 Agent：$targetId",
            )
        if (target.id == callerAgent.id) {
            return HarnessToolResult(
                content = errorJson("${target.name} 已经是当前主导 Agent，无需再邀请自己。"),
                isError = true,
                summary = "无需邀请当前 Agent 自己",
            )
        }
        if (question.isBlank()) {
            return HarnessToolResult(
                content = errorJson("agent.ask 需要 question"),
                isError = true,
                summary = "缺少子问题",
            )
        }
        val prompt = buildString {
            if (context.isNotBlank()) {
                appendLine("主控提供的相关上下文：")
                appendLine(context)
                appendLine()
            }
            append(question)
        }
        return try {
            val answer = runLoop(
                profile = profile,
                apiKey = apiKey,
                agent = target,
                question = prompt,
                tools = tools,
                depth = depth + 1,
                onToolStart = { -1 },
                onToolEnd = { _, _ -> },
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

    private fun clip(text: String): String {
        val trimmed = text.trim()
        if (trimmed.length <= MAX_REPLY_CHARS) return trimmed
        return trimmed.take(MAX_REPLY_CHARS).trimEnd() + "\n…完整内容请在手机 myHarness 查看。"
    }

    private fun errorJson(message: String): String = JSONObject().put("error", message).toString()

    private fun jsonTrim(obj: JSONObject, key: String): String =
        if (!obj.has(key) || obj.isNull(key)) "" else obj.optString(key, "").trim()

    private fun toolLabel(name: String): String = TOOL_LABELS[name] ?: name

    private val TOOL_LABELS = mapOf(
        "app.get_context" to "读取应用上下文",
        "app.open_page" to "打开页面",
        "monitor.get_status" to "读取监测状态",
        "diagnostics.get_metrics" to "读取诊断指标",
        "diagnostics.run_checks" to "运行端到端自检",
        "diagnostics.query_events" to "筛选诊断日志",
        "diagnostics.read_app_log" to "读取应用日志",
        "settings.query" to "读取设置",
        "settings.apply_patch" to "修改设置",
        "monitor.set_enabled" to "切换后台监测",
        "quake_history.query" to "查询预警记录",
        "quakes.search" to "搜索地震目录",
        "quakes.get" to "读取地震详情",
        "location.resolve" to "读取位置摘要",
        "location.get_config" to "读取位置配置",
        "location.find_preset" to "查询内置城市预设",
        "location.set_manual" to "设置手动位置",
        "location.set_auto" to "切换自动定位",
        "updates.check" to "检查更新",
        "impact.explain" to "估算本地影响",
        "alert_policy.simulate" to "模拟预警策略",
        "sources.compare" to "比较数据源",
        "offline_map.get_status" to "读取离线地图状态",
        "agent.ask" to "邀请专家 Agent",
        "skill.load" to "加载领域方法",
    )
}
