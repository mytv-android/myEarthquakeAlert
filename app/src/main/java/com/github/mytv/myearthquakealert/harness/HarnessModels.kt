package com.github.mytv.myearthquakealert.harness

import org.json.JSONObject
import java.util.UUID

enum class HarnessProvider(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val needsKey: Boolean = true,
) {
    OPENAI_CHAT("openai_chat", "OpenAI Chat Completions", "https://api.openai.com/v1", "gpt-4.1-mini"),
    OPENAI_RESPONSES("openai_responses", "OpenAI Responses", "https://api.openai.com/v1", "gpt-4.1-mini"),
    ANTHROPIC("anthropic", "Anthropic Messages", "https://api.anthropic.com", "claude-opus-5-5"),
    GEMINI("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-pro"),
    OLLAMA("ollama", "Ollama", "http://localhost:11434", "qwen3:8b", needsKey = false),
    AZURE("azure", "Azure OpenAI", "https://your-resource.openai.azure.com", "deployment-name"),
    COMPATIBLE("compatible", "OpenAI 兼容", "https://api.openai.com/v1", "gpt-4.1-mini", needsKey = false);

    companion object {
        fun fromId(id: String?): HarnessProvider = entries.firstOrNull { it.id == id } ?: OPENAI_CHAT
    }
}

enum class ReasoningEffort(val id: String, val label: String, val hint: String) {
    AUTO("auto", "自动", "不发送推理级别，由端点默认值决定"),
    OFF("off", "关闭", "显式关闭思考；模型不支持时会直接报错"),
    MINIMAL("minimal", "极低", "尽量少的推理"),
    LOW("low", "低", "轻量推理"),
    MEDIUM("medium", "中", "均衡"),
    HIGH("high", "高", "更充分的推理"),
    XHIGH("xhigh", "很高", "更高推理预算，模型可能不支持"),
    MAX("max", "最高", "最高推理预算，模型可能不支持");

    val wire: String get() = id

    companion object {
        fun fromId(id: String?): ReasoningEffort = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class HarnessToolRisk(val label: String) {
    READ("只读"),
    RUN("本机检测"),
    WRITE("需要确认"),
}

enum class HarnessToolStatus { RUNNING, WAITING_APPROVAL, DONE, DENIED, ERROR }

data class LlmToolCall(
    val id: String = "call_${UUID.randomUUID()}",
    val name: String,
    val argumentsJson: String = "{}",
)

data class LlmTurn(
    val role: String,
    val text: String = "",
    val reasoning: String = "",
    val toolCalls: List<LlmToolCall> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null,
    val isError: Boolean = false,
    /** Provider id whose raw assistant content is preserved below. */
    val rawProvider: String? = null,
    /** Anthropic content blocks / OpenAI Responses output items, replayed verbatim when possible. */
    val rawAssistantContent: String? = null,
) {
    companion object {
        fun user(text: String) = LlmTurn(role = "user", text = text)
        fun assistant(
            text: String,
            reasoning: String = "",
            toolCalls: List<LlmToolCall> = emptyList(),
            rawProvider: String? = null,
            rawAssistantContent: String? = null,
        ) = LlmTurn(
            role = "assistant",
            text = text,
            reasoning = reasoning,
            toolCalls = toolCalls,
            rawProvider = rawProvider,
            rawAssistantContent = rawAssistantContent,
        )
        fun tool(call: LlmToolCall, text: String, isError: Boolean = false) =
            LlmTurn(role = "tool", text = text, toolCallId = call.id, toolName = call.name, isError = isError)
    }
}

data class HarnessToolDefinition(
    val name: String,
    val description: String,
    val parameters: JSONObject,
)

data class HarnessProfile(
    val id: String,
    val name: String,
    val provider: HarnessProvider = HarnessProvider.OPENAI_CHAT,
    val baseUrl: String = provider.defaultBaseUrl,
    val model: String = provider.defaultModel,
    val apiVersion: String = "2024-10-21",
    val reasoning: ReasoningEffort = ReasoningEffort.AUTO,
    val maxSteps: Int = 8,
)

data class HarnessConfig(
    val profiles: List<HarnessProfile> = emptyList(),
    val activeProfileId: String? = null,
    /** null = 自动选择 Agent. */
    val selectedAgentId: String? = null,
    /** Optional per-agent profile override (agent id → profile id); absent inherits the active profile. */
    val agentProfileIds: Map<String, String> = emptyMap(),
) {
    val activeProfile: HarnessProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()

    fun profileFor(agentId: String?): HarnessProfile? {
        val overrideId = agentId?.let { agentProfileIds[it] }
        return overrideId?.let { id -> profiles.firstOrNull { it.id == id } } ?: activeProfile
    }

    fun withProfile(profile: HarnessProfile): HarnessConfig {
        val exists = profiles.any { it.id == profile.id }
        return copy(
            profiles = if (exists) profiles.map { if (it.id == profile.id) profile else it } else profiles + profile,
            activeProfileId = profile.id,
        )
    }
}

data class HarnessToolCard(
    val id: String,
    val name: String,
    val label: String,
    val risk: HarnessToolRisk,
    val status: HarnessToolStatus,
    val summary: String? = null,
    val detail: String? = null,
    val argumentsPreview: String? = null,
)

data class HarnessChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: HarnessMessageRole,
    val text: String = "",
    val reasoning: String = "",
    val toolCards: List<HarnessToolCard> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val streaming: Boolean = false,
    val error: Boolean = false,
    val agentName: String? = null,
)

enum class HarnessMessageRole { USER, ASSISTANT }

data class SettingsChange(
    val key: String,
    val label: String,
    val oldValue: String,
    val newValue: String,
)

data class HarnessApprovalLine(
    val label: String,
    val oldValue: String,
    val newValue: String,
)

data class HarnessApproval(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val lines: List<HarnessApprovalLine> = emptyList(),
    val risk: HarnessToolRisk = HarnessToolRisk.WRITE,
)

data class HarnessManualLocationSnapshot(
    val locationMode: String,
    val latitude: Double?,
    val longitude: Double?,
    val name: String,
)

data class HarnessUndo(
    val label: String,
    val changes: List<SettingsChange>,
    val toolName: String,
    val previousLocation: HarnessManualLocationSnapshot? = null,
)

sealed interface HarnessTestState {
    data object Idle : HarnessTestState
    data object Running : HarnessTestState
    data class Success(val text: String, val latencyMs: Long) : HarnessTestState
    data class Failure(val message: String) : HarnessTestState
}

data class HarnessUiState(
    val config: HarnessConfig = HarnessConfig(),
    val messages: List<HarnessChatMessage> = emptyList(),
    val running: Boolean = false,
    val statusLabel: String? = null,
    val pendingApproval: HarnessApproval? = null,
    val testState: HarnessTestState = HarnessTestState.Idle,
    val secretsVersion: Int = 0,
    val undo: HarnessUndo? = null,
    val lastError: String? = null,
    val currentAgentLabel: String = "速报助手",
)

/** A navigation request emitted by the app.open_page tool, handled by the shell. */
data class HarnessNavRequest(
    val route: String,
    val page: String? = null,
)
