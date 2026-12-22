package com.github.mytv.myearthquakealert.ui.harness

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.mytv.myearthquakealert.harness.HarnessAgents
import com.github.mytv.myearthquakealert.harness.HarnessInfo
import com.github.mytv.myearthquakealert.harness.HarnessProfile
import com.github.mytv.myearthquakealert.harness.HarnessProvider
import com.github.mytv.myearthquakealert.harness.HarnessTestState
import com.github.mytv.myearthquakealert.harness.HarnessToolRisk
import com.github.mytv.myearthquakealert.harness.HarnessUiState
import com.github.mytv.myearthquakealert.harness.HarnessViewModel
import com.github.mytv.myearthquakealert.harness.ReasoningEffort
import com.github.mytv.myearthquakealert.ui.adaptive.LocalResolvedLayout
import com.github.mytv.myearthquakealert.ui.tv.TvColors
import com.github.mytv.myearthquakealert.ui.tv.tvText

@Composable
fun HarnessConfigPane(
    state: HarnessUiState,
    viewModel: HarnessViewModel,
    palette: HarnessPalette,
    tv: Boolean,
) {
    val layout = LocalResolvedLayout.current
    val wide = layout.widthDp >= 600
    var draft by remember { mutableStateOf<HarnessProfile?>(null) }
    var keyInput by rememberSaveable(draft?.id) { mutableStateOf("") }
    var confirmDelete by rememberSaveable(draft?.id) { mutableStateOf(false) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = if (tv) 1080.dp else 860.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (tv) 48.dp else 16.dp,
                    vertical = if (tv) 8.dp else 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val currentDraft = draft
            if (currentDraft == null) {
                HarnessCard(palette) {
                    Text(
                        "模型连接",
                        color = palette.ink,
                        style = if (tv) tvText(22f, FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "使用你自己的 LLM 端点。当前对话只使用标为「当前」的连接；API Key 只加密保存在本机。",
                        color = palette.muted,
                        style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
                    )
                    if (state.config.profiles.isEmpty()) {
                        Text(
                            "还没有连接。从下方选择协议新建连接。",
                            color = palette.muted,
                            style = if (tv) tvText(15f) else MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        state.config.profiles.forEach { profile ->
                            ProfileRow(
                                profile = profile,
                                selected = profile.id == state.config.activeProfileId,
                                hasKey = viewModel.hasApiKey(profile.id),
                                palette = palette,
                                tv = tv,
                                onClick = {
                                    viewModel.selectProfile(profile.id)
                                    draft = profile
                                    keyInput = ""
                                    confirmDelete = false
                                },
                            )
                        }
                    }
                }

                HarnessCard(palette) {
                    Text(
                        "添加连接",
                        color = palette.ink,
                        style = if (tv) tvText(20f, FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "支持主流协议与自定义 OpenAI 兼容端点。请求均使用流式，并发送 UA：${HarnessInfo.userAgent()}",
                        color = palette.muted,
                        style = if (tv) tvText(13.5f) else MaterialTheme.typography.bodySmall,
                    )
                    HarnessProvider.entries.chunked(if (wide) 2 else 1).forEach { rowProviders ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowProviders.forEach { provider ->
                                HarnessButton(
                                    text = provider.label,
                                    onClick = {
                                        draft = viewModel.newProfile(provider)
                                        keyInput = ""
                                        confirmDelete = false
                                    },
                                    palette = palette,
                                    tv = tv,
                                    icon = Icons.Filled.Add,
                                    compact = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowProviders.size == 1 && wide) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                ProfileEditor(
                    profile = currentDraft,
                    state = state,
                    viewModel = viewModel,
                    palette = palette,
                    tv = tv,
                    wide = wide,
                    keyInput = keyInput,
                    onKeyInput = { keyInput = it },
                    confirmDelete = confirmDelete,
                    onConfirmDeleteChange = { confirmDelete = it },
                    onDraftChange = { draft = it },
                    onBack = {
                        draft = null
                        keyInput = ""
                        confirmDelete = false
                    },
                )
            }
            if (currentDraft == null) {
                AgentProfilesCard(state, viewModel, palette, tv)
            }
            ToolPolicyCard(palette, tv)
        }
    }
}

@Composable
private fun ProfileRow(
    profile: HarnessProfile,
    selected: Boolean,
    hasKey: Boolean,
    palette: HarnessPalette,
    tv: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val bg = when {
        focused && tv -> TvColors.Focus
        selected -> palette.primaryContainer
        else -> palette.surfaceHigh
    }
    val fg = when {
        focused && tv -> TvColors.OnFocus
        selected -> palette.onPrimaryContainer
        else -> palette.ink
    }
    val sub = when {
        focused && tv -> TvColors.OnFocusMuted
        selected -> palette.onPrimaryContainer.copy(alpha = 0.8f)
        else -> palette.muted
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.primary else palette.border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                profile.name,
                color = fg,
                style = if (tv) tvText(18f, FontWeight.Medium) else MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (selected) {
                Text(
                    "当前",
                    color = palette.onPrimaryContainer,
                    style = if (tv) tvText(12f, FontWeight.Medium) else MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface.copy(alpha = 0.55f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
        Text(
            "${profile.provider.label} · ${profile.model}",
            color = sub,
            style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "推理 ${profile.reasoning.label} · 步数 ${profile.maxSteps} · " +
                when {
                    hasKey -> "Key 已加密保存"
                    profile.provider.needsKey -> "Key 未保存"
                    else -> "无需 Key"
                },
            color = sub,
            style = if (tv) tvText(13f) else MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ProfileEditor(
    profile: HarnessProfile,
    state: HarnessUiState,
    viewModel: HarnessViewModel,
    palette: HarnessPalette,
    tv: Boolean,
    wide: Boolean,
    keyInput: String,
    onKeyInput: (String) -> Unit,
    confirmDelete: Boolean,
    onConfirmDeleteChange: (Boolean) -> Unit,
    onDraftChange: (HarnessProfile) -> Unit,
    onBack: () -> Unit,
) {
    val savedProfile = state.config.profiles.firstOrNull { it.id == profile.id }
    val isActive = savedProfile != null && state.config.activeProfileId == profile.id
    val hasKey = viewModel.hasApiKey(profile.id)
    HarnessCard(palette) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (savedProfile == null) "新增连接" else "编辑连接",
                    color = palette.ink,
                    style = if (tv) tvText(22f, FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (isActive) "当前正在使用" else if (savedProfile == null) "尚未保存" else "保存后可设为当前使用",
                    color = palette.muted,
                    style = if (tv) tvText(13.5f) else MaterialTheme.typography.bodySmall,
                )
            }
            if (savedProfile != null && !isActive) {
                HarnessButton(
                    text = "设为当前",
                    onClick = { viewModel.selectProfile(profile.id) },
                    palette = palette,
                    tv = tv,
                    primary = true,
                    compact = true,
                )
            }
        }

        Text(
            "协议",
            color = palette.muted,
            style = if (tv) tvText(14f) else MaterialTheme.typography.labelMedium,
        )
        HarnessProvider.entries.chunked(if (wide) 2 else 1).forEach { rowProviders ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowProviders.forEach { provider ->
                    HarnessButton(
                        text = provider.label,
                        onClick = {
                            onDraftChange(
                                profile.copy(
                                    provider = provider,
                                    baseUrl = provider.defaultBaseUrl,
                                    model = provider.defaultModel,
                                ),
                            )
                        },
                        palette = palette,
                        tv = tv,
                        primary = profile.provider == provider,
                        compact = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowProviders.size == 1 && wide) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        HarnessField(
            value = profile.name,
            onValueChange = { onDraftChange(profile.copy(name = it)) },
            label = "连接名称",
            palette = palette,
            tv = tv,
            modifier = Modifier.fillMaxWidth(),
        )
        HarnessField(
            value = profile.baseUrl,
            onValueChange = { onDraftChange(profile.copy(baseUrl = it)) },
            label = "Base URL",
            placeholder = profile.provider.defaultBaseUrl,
            palette = palette,
            tv = tv,
            modifier = Modifier.fillMaxWidth(),
        )
        HarnessField(
            value = profile.model,
            onValueChange = { onDraftChange(profile.copy(model = it)) },
            label = if (profile.provider == HarnessProvider.AZURE) "部署名（deployment）" else "模型名称",
            placeholder = profile.provider.defaultModel,
            palette = palette,
            tv = tv,
            modifier = Modifier.fillMaxWidth(),
        )
        if (profile.provider == HarnessProvider.AZURE) {
            HarnessField(
                value = profile.apiVersion,
                onValueChange = { onDraftChange(profile.copy(apiVersion = it)) },
                label = "api-version",
                placeholder = "2024-10-21",
                palette = palette,
                tv = tv,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Text(
            "推理级别",
            color = palette.muted,
            style = if (tv) tvText(14f) else MaterialTheme.typography.labelMedium,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ReasoningEffort.entries.forEach { effort ->
                HarnessButton(
                    text = effort.label,
                    onClick = { onDraftChange(profile.copy(reasoning = effort)) },
                    palette = palette,
                    tv = tv,
                    primary = profile.reasoning == effort,
                    compact = true,
                )
            }
        }
        Text(
            "${profile.reasoning.label}：${profile.reasoning.hint}。不同模型/端点对档位的支持不同；不支持的档位会直接显示端点错误，不会静默降级。",
            color = palette.muted,
            style = if (tv) tvText(13f) else MaterialTheme.typography.bodySmall,
        )

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "最多推理步数",
                    color = palette.ink,
                    style = if (tv) tvText(16f) else MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "一次任务内工具调用与继续推理的轮数上限（2–16）",
                    color = palette.muted,
                    style = if (tv) tvText(12.5f) else MaterialTheme.typography.bodySmall,
                )
            }
            HarnessButton(
                text = "−",
                onClick = { onDraftChange(profile.copy(maxSteps = (profile.maxSteps - 1).coerceIn(2, 16))) },
                palette = palette,
                tv = tv,
                compact = true,
            )
            Text(
                profile.maxSteps.toString(),
                color = palette.ink,
                style = if (tv) tvText(18f, FontWeight.Medium) else MaterialTheme.typography.titleMedium,
            )
            HarnessButton(
                text = "+",
                onClick = { onDraftChange(profile.copy(maxSteps = (profile.maxSteps + 1).coerceIn(2, 16))) },
                palette = palette,
                tv = tv,
                compact = true,
            )
        }

        HarnessField(
            value = keyInput,
            onValueChange = onKeyInput,
            label = if (profile.provider.needsKey) "API Key（留空保持不变）" else "API Key（可选）",
            placeholder = when {
                hasKey -> "已加密保存；输入新值可替换"
                profile.provider.needsKey -> "输入 API Key"
                else -> "该协议通常不需要 Key"
            },
            palette = palette,
            tv = tv,
            password = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                when {
                    hasKey -> "API Key 已加密保存"
                    profile.provider.needsKey -> "API Key 尚未保存"
                    else -> "此协议可不填 API Key"
                },
                color = if (hasKey) palette.ok else palette.muted,
                style = if (tv) tvText(13.5f) else MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            if (hasKey) {
                HarnessButton(
                    text = "清除已保存密钥",
                    onClick = {
                        viewModel.clearApiKey(profile.id)
                        onKeyInput("")
                    },
                    palette = palette,
                    tv = tv,
                    compact = true,
                )
            }
        }
        Text(
            "Key 通过 Android Keystore AES-GCM 加密保存在本机；不会出现在日志、界面回显或诊断导出里。",
            color = palette.muted,
            style = if (tv) tvText(12.5f) else MaterialTheme.typography.bodySmall,
        )

        TestStateView(state.testState, palette, tv)

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HarnessButton(
                text = "保存连接",
                onClick = {
                    if (viewModel.saveProfile(profile, keyInput.takeIf { it.isNotBlank() })) {
                        onKeyInput("")
                    }
                },
                palette = palette,
                tv = tv,
                primary = true,
                modifier = Modifier.widthIn(min = 96.dp),
            )
            HarnessButton(
                text = "测试连接",
                onClick = { viewModel.testConnection(profile, keyInput.takeIf { it.isNotBlank() }) },
                palette = palette,
                tv = tv,
            )
            HarnessButton(
                text = "返回列表",
                onClick = onBack,
                palette = palette,
                tv = tv,
            )
            if (savedProfile != null) {
                HarnessButton(
                    text = if (confirmDelete) "再次点击确认删除" else "删除连接",
                    onClick = {
                        if (confirmDelete) {
                            viewModel.deleteProfile(profile.id)
                            onConfirmDeleteChange(false)
                            onBack()
                        } else {
                            onConfirmDeleteChange(true)
                        }
                    },
                    palette = palette,
                    tv = tv,
                    icon = Icons.Filled.Delete,
                    compact = true,
                )
            }
        }
    }
}

@Composable
private fun TestStateView(state: HarnessTestState, palette: HarnessPalette, tv: Boolean) {
    when (state) {
        HarnessTestState.Idle -> Unit
        HarnessTestState.Running -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.primary)
            Text(
                "正在测试流式响应…",
                color = palette.muted,
                style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
            )
        }
        is HarnessTestState.Success -> Text(
            "连接成功（${state.latencyMs} ms）：${state.text}",
            color = palette.ok,
            style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
        )
        is HarnessTestState.Failure -> Text(
            "连接失败：${state.message}",
            color = palette.error,
            style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun AgentProfilesCard(
    state: HarnessUiState,
    viewModel: HarnessViewModel,
    palette: HarnessPalette,
    tv: Boolean,
) {
    HarnessCard(palette) {
        Text(
            "Agent 模型与推理覆盖",
            color = palette.ink,
            style = if (tv) tvText(20f, FontWeight.Bold) else MaterialTheme.typography.titleMedium,
        )
        Text(
            "默认所有 Agent 继承「当前」连接的模型与推理级别；也可为单个 Agent 指定其他已保存连接。协同专家未指定时继承主导 Agent 的连接，不会悄悄切换。",
            color = palette.muted,
            style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
        )
        if (state.config.profiles.isEmpty()) {
            Text(
                "先在上方添加模型连接，再按需为 Agent 指定覆盖。",
                color = palette.muted,
                style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
            )
            return@HarnessCard
        }
        HarnessAgents.agents.forEach { agent ->
            val overrideId = state.config.agentProfileIds[agent.id]
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    agent.name,
                    color = palette.ink,
                    style = if (tv) tvText(16f, FontWeight.Medium) else MaterialTheme.typography.titleSmall,
                )
                Text(
                    agent.tagline,
                    color = palette.muted,
                    style = if (tv) tvText(13f) else MaterialTheme.typography.bodySmall,
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HarnessButton(
                        text = "继承当前" + state.config.activeProfile?.let { "（${it.name}）" }.orEmpty(),
                        onClick = { viewModel.setAgentProfile(agent.id, null) },
                        palette = palette,
                        tv = tv,
                        compact = true,
                        primary = overrideId == null,
                    )
                    state.config.profiles.forEach { profile ->
                        HarnessButton(
                            text = "${profile.name} · ${profile.reasoning.label}",
                            onClick = { viewModel.setAgentProfile(agent.id, profile.id) },
                            palette = palette,
                            tv = tv,
                            compact = true,
                            primary = overrideId == profile.id,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolPolicyCard(palette: HarnessPalette, tv: Boolean) {
    HarnessCard(palette) {
        Text(
            "工具与权限",
            color = palette.ink,
            style = if (tv) tvText(20f, FontWeight.Bold) else MaterialTheme.typography.titleMedium,
        )
        Text(
            "myHarness 只调用应用内的领域工具，不提供 shell、文件、SQL 或任意 Intent。所有工具参数按 JSON Schema 定义并限制在当前 Agent 的白名单内。",
            color = palette.muted,
            style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
        )
        PolicyLine(
            title = "只读",
            risk = HarnessToolRisk.READ,
            description = "应用上下文、监测状态、诊断指标/日志、设置查询、预警记录、地震目录、位置摘要（城市级）、更新检查、本地影响估算、预警策略模拟、数据源对比、离线地图状态、领域方法。",
            palette = palette,
            tv = tv,
        )
        PolicyLine(
            title = "本机检测",
            risk = HarnessToolRisk.RUN,
            description = "端到端 8 步自检，静默运行，不会发出警报声音或真实通知。",
            palette = palette,
            tv = tv,
        )
        PolicyLine(
            title = "需要确认",
            risk = HarnessToolRisk.WRITE,
            description = "修改白名单设置（弹窗展示差异，可撤销最近一次）、开关后台监测。未确认前不会执行，也不会被当作已生效。",
            palette = palette,
            tv = tv,
        )
        Text(
            "Agent 与协作：由你指定主导 Agent，或让模型自动选择；需要时最多邀请一位专家 Agent 协作一层（${HarnessAgents.agents.joinToString("、") { it.name }}）。方法（Skill）按需加载，是口径与工具建议，不是固定工作流。",
            color = palette.muted,
            style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
        )
        Text(
            "User-Agent：${HarnessInfo.userAgent()}",
            color = palette.muted,
            style = if (tv) tvText(13f) else MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun PolicyLine(
    title: String,
    risk: HarnessToolRisk,
    description: String,
    palette: HarnessPalette,
    tv: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HarnessRiskPill(risk, palette, tv)
            Text(
                title,
                color = palette.ink,
                style = if (tv) tvText(16f, FontWeight.Medium) else MaterialTheme.typography.titleSmall,
            )
        }
        Text(
            description,
            color = palette.muted,
            style = if (tv) tvText(13.5f) else MaterialTheme.typography.bodySmall,
        )
    }
}
