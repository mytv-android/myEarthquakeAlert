package com.github.mytv.myearthquakealert.ui.harness

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.harness.HarnessAgents
import com.github.mytv.myearthquakealert.harness.HarnessApproval
import com.github.mytv.myearthquakealert.harness.HarnessChatMessage
import com.github.mytv.myearthquakealert.harness.HarnessMessageRole
import com.github.mytv.myearthquakealert.harness.HarnessToolCard
import com.github.mytv.myearthquakealert.harness.HarnessToolStatus
import com.github.mytv.myearthquakealert.harness.HarnessToolRisk
import com.github.mytv.myearthquakealert.harness.HarnessUiState
import com.github.mytv.myearthquakealert.harness.HarnessViewModel
import com.github.mytv.myearthquakealert.ui.adaptive.LayoutKind
import com.github.mytv.myearthquakealert.ui.adaptive.LocalResolvedLayout
import com.github.mytv.myearthquakealert.ui.tv.TvColors
import com.github.mytv.myearthquakealert.ui.tv.tvText
import kotlinx.coroutines.delay

private enum class HarnessTab { CHAT, SETUP }

private val QUICK_PROMPTS = listOf(
    "后台监测现在有什么问题？",
    "最近哪路数据源最不稳定？",
    "最近 7 天有哪些预警记录？",
    "解释一下本地烈度是怎么估算的",
    "如果把提醒最低烈度改成 4 度，近 7 天记录会怎样变化？",
    "看看当前位置和离线地图状态",
)

@Composable
fun HarnessScreen(viewModel: HarnessViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val layout = LocalResolvedLayout.current
    val tv = layout.kind == LayoutKind.TV
    val palette = rememberHarnessPalette(tv)
    var tab by rememberSaveable { mutableStateOf(HarnessTab.CHAT) }
    var agentPicker by rememberSaveable { mutableStateOf(false) }
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(tv) {
        if (tv) {
            delay(160)
            runCatching { initialFocus.requestFocus() }
        }
    }

    BackHandler(enabled = tab == HarnessTab.SETUP && !agentPicker && state.pendingApproval == null) {
        tab = HarnessTab.CHAT
    }

    Box(
        modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(Modifier.fillMaxSize()) {
            HarnessHeader(
                state = state,
                tab = tab,
                palette = palette,
                tv = tv,
                onClose = onClose,
                onToggleTab = { tab = if (tab == HarnessTab.CHAT) HarnessTab.SETUP else HarnessTab.CHAT },
                onAgent = { agentPicker = true },
                onNewChat = viewModel::clearConversation,
                onUndo = viewModel::undoLastSettings,
                initialFocus = if (tv) initialFocus else null,
            )
            state.lastError?.let { error ->
                HarnessErrorBanner(
                    message = error,
                    palette = palette,
                    tv = tv,
                    onDismiss = viewModel::clearLastError,
                )
            }
            if (tab == HarnessTab.CHAT) {
                ChatPane(
                    state = state,
                    viewModel = viewModel,
                    palette = palette,
                    tv = tv,
                    onOpenSetup = { tab = HarnessTab.SETUP },
                )
            } else {
                HarnessConfigPane(state = state, viewModel = viewModel, palette = palette, tv = tv)
            }
        }
    }

    state.pendingApproval?.let { approval ->
        HarnessApprovalDialog(
            approval = approval,
            palette = palette,
            tv = tv,
            onDecision = viewModel::approvePending,
        )
    }
    if (agentPicker) {
        HarnessAgentPickerDialog(
            state = state,
            palette = palette,
            tv = tv,
            onSelect = {
                viewModel.selectAgent(it)
                agentPicker = false
            },
            onDismiss = { agentPicker = false },
        )
    }
}

@Composable
private fun HarnessHeader(
    state: HarnessUiState,
    tab: HarnessTab,
    palette: HarnessPalette,
    tv: Boolean,
    onClose: () -> Unit,
    onToggleTab: () -> Unit,
    onAgent: () -> Unit,
    onNewChat: () -> Unit,
    onUndo: () -> Unit,
    initialFocus: FocusRequester?,
) {
    val selectedAgent = HarnessAgents.byId(state.config.selectedAgentId) ?: HarnessAgents.companion()
    val profile = state.config.profileFor(selectedAgent.id)
    val subtitle = buildString {
        append(state.currentAgentLabel)
        append(" · ")
        append(profile?.let { "${it.provider.label} / ${it.model}" } ?: "尚未连接模型")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                start = if (tv) 48.dp else 16.dp,
                end = if (tv) 48.dp else 16.dp,
                top = if (tv) 22.dp else 10.dp,
                bottom = if (tv) 8.dp else 6.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(if (tv) 12.dp else 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HarnessButton(
                text = "返回",
                onClick = onClose,
                palette = palette,
                tv = tv,
                compact = !tv,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = "myHarness",
                    color = palette.ink,
                    style = if (tv) tvText(30f, FontWeight.Bold) else MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    color = palette.muted,
                    style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HarnessButton(
                text = if (tab == HarnessTab.CHAT) "连接与工具" else "返回对话",
                onClick = onToggleTab,
                palette = palette,
                tv = tv,
                compact = !tv,
                icon = if (tab == HarnessTab.CHAT) Icons.Filled.Settings else Icons.Filled.Info,
            )
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HarnessButton(
                text = "Agent：${state.currentAgentLabel}",
                onClick = onAgent,
                palette = palette,
                tv = tv,
                compact = true,
                icon = Icons.Filled.Person,
                modifier = if (initialFocus != null) Modifier.focusRequester(initialFocus) else Modifier,
            )
            if (state.undo != null) {
                HarnessButton(
                    text = "撤销上次修改",
                    onClick = onUndo,
                    enabled = !state.running,
                    palette = palette,
                    tv = tv,
                    compact = true,
                    icon = Icons.AutoMirrored.Filled.Undo,
                )
            }
            HarnessButton(
                text = "新对话",
                onClick = onNewChat,
                enabled = state.messages.isNotEmpty() || state.running || state.undo != null,
                palette = palette,
                tv = tv,
                compact = true,
                icon = Icons.Filled.Add,
            )
        }
    }
}

@Composable
private fun HarnessErrorBanner(
    message: String,
    palette: HarnessPalette,
    tv: Boolean,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = if (tv) 48.dp else 16.dp, vertical = 4.dp)
            .clip(shape)
            .background(palette.errorContainer, shape)
            .border(1.dp, palette.error.copy(alpha = 0.45f), shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Warning, null, tint = palette.onErrorContainer, modifier = Modifier.size(18.dp))
        Text(
            text = message,
            color = palette.onErrorContainer,
            style = if (tv) tvText(15f) else MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        HarnessButton(
            text = "关闭",
            onClick = onDismiss,
            palette = palette,
            tv = tv,
            compact = true,
        )
    }
}

@Composable
private fun ChatPane(
    state: HarnessUiState,
    viewModel: HarnessViewModel,
    palette: HarnessPalette,
    tv: Boolean,
    onOpenSetup: () -> Unit,
) {
    val selectedAgent = HarnessAgents.byId(state.config.selectedAgentId) ?: HarnessAgents.companion()
    val profile = state.config.profileFor(selectedAgent.id)
    if (profile == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (tv) 48.dp else 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HarnessCard(palette) {
                    Text(
                        "先连接你的模型",
                        color = palette.ink,
                        style = if (tv) tvText(24f, FontWeight.Bold) else MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "myHarness 使用你自己提供的 LLM 端点。连接后可在这里询问预警排障、震情记录、本地影响、位置/离线地图和预警策略，并在你确认后调整设置。",
                        color = palette.muted,
                        style = if (tv) tvText(16f) else MaterialTheme.typography.bodyMedium,
                    )
                    HarnessButton(
                        text = "配置模型连接",
                        onClick = onOpenSetup,
                        palette = palette,
                        tv = tv,
                        primary = true,
                        icon = Icons.Filled.Settings,
                    )
                }
                HarnessCard(palette) {
                    Text(
                        "支持的能力",
                        color = palette.ink,
                        style = if (tv) tvText(19f, FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "• 主流协议流式对话：OpenAI Chat / Responses、Anthropic Messages、Gemini、Ollama、Azure OpenAI 与 OpenAI 兼容端点。\n" +
                            "• 18 个应用内领域工具：监测状态、诊断指标/日志、端到端自检、设置查询与确认修改、后台监测开关、预警记录、地震目录、位置摘要、本地影响估算、策略模拟、数据源对比、离线地图与更新检查。\n" +
                            "• 5 个可协作 Agent 与 7 个按需加载的领域方法（Skills）。\n" +
                            "• 设置推理级别；不同模型不支持时端点会直接报错，不会静默降级。",
                        color = palette.muted,
                        style = if (tv) tvText(14.5f) else MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "API Key 只在本机通过 Android Keystore 加密保存，不写入日志或诊断导出。对话内容会发送到你选择的模型端点。",
                    color = palette.muted,
                    style = if (tv) tvText(13f) else MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        return
    }

    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val messages = state.messages
    val last = messages.lastOrNull()
    LaunchedEffect(
        messages.size,
        last?.text?.length,
        last?.reasoning?.length,
        last?.toolCards?.size,
        last?.toolCards?.map { it.status },
        state.statusLabel,
    ) {
        val count = messages.size + if (state.statusLabel != null) 1 else 0
        if (count > 0) {
            runCatching { listState.scrollToItem(count - 1) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty() && !state.running) {
                EmptyChat(
                    state = state,
                    profileName = profile.name,
                    palette = palette,
                    tv = tv,
                    onPrompt = viewModel::send,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = if (tv) 48.dp else 16.dp,
                        vertical = if (tv) 12.dp else 10.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (tv) 18.dp else 12.dp),
                ) {
                    items(messages, key = { it.id }) { message ->
                        HarnessMessageBubble(message = message, palette = palette, tv = tv)
                    }
                    state.statusLabel?.let { label ->
                        item(key = "harness-status") {
                            HarnessStatusRow(label, palette, tv)
                        }
                    }
                }
            }
        }
        HarnessComposer(
            input = input,
            onInput = { input = it },
            running = state.running,
            onSend = viewModel::send,
            onStop = viewModel::cancel,
            palette = palette,
            tv = tv,
        )
    }
}

@Composable
private fun EmptyChat(
    state: HarnessUiState,
    profileName: String,
    palette: HarnessPalette,
    tv: Boolean,
    onPrompt: (String) -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (tv) 48.dp else 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HarnessCard(palette) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Person, null, tint = palette.primary, modifier = Modifier.size(20.dp))
                    Text(
                        "已连接：${profileName.ifBlank { state.config.activeProfile?.provider?.label ?: "模型" }}",
                        color = palette.ink,
                        style = if (tv) tvText(19f, FontWeight.Medium) else MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    "简单问题会直接回答；需要本机事实或操作时才调用工具。当前 Agent：${state.currentAgentLabel}。",
                    color = palette.muted,
                    style = if (tv) tvText(14.5f) else MaterialTheme.typography.bodySmall,
                )
            }
            HarnessCard(palette) {
                Text(
                    "试试这样问",
                    color = palette.ink,
                    style = if (tv) tvText(19f, FontWeight.Bold) else MaterialTheme.typography.titleMedium,
                )
                QUICK_PROMPTS.forEach { prompt ->
                    HarnessQuickPrompt(prompt, onClick = { onPrompt(prompt) }, palette = palette, tv = tv)
                }
            }
            Text(
                "提示：修改设置、位置和开关后台监测都会弹窗显示差异并等待你确认；修改后还可以一步撤销。预警相关判断只基于应用内数据与公式估算，不预测地震。",
                color = palette.muted,
                style = if (tv) tvText(13f) else MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun HarnessQuickPrompt(
    text: String,
    onClick: () -> Unit,
    palette: HarnessPalette,
    tv: Boolean,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val bg = when {
        focused && tv -> TvColors.Focus
        else -> palette.surfaceHigh
    }
    val fg = when {
        focused && tv -> TvColors.OnFocus
        else -> palette.ink
    }
    Text(
        text = text,
        color = fg,
        style = if (tv) tvText(17f) else MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.primary else palette.border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = if (tv) 12.dp else 10.dp),
    )
}

@Composable
private fun HarnessStatusRow(label: String, palette: HarnessPalette, tv: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.primary)
        Text(
            text = label,
            color = palette.muted,
            style = if (tv) tvText(16f) else MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun HarnessMessageBubble(message: HarnessChatMessage, palette: HarnessPalette, tv: Boolean) {
    if (message.role == HarnessMessageRole.USER) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
            Text(
                text = message.text,
                color = palette.onPrimaryContainer,
                style = if (tv) tvText(20f) else MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .widthIn(max = if (tv) 780.dp else 560.dp)
                    .clip(shape)
                    .background(palette.primaryContainer, shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
        return
    }

    val shape = RoundedCornerShape(20.dp)
    val background = if (message.error) palette.errorContainer else palette.surface
    val contentColor = if (message.error) palette.onErrorContainer else palette.ink
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "myHarness",
                color = if (message.error) palette.error else palette.primary,
                style = if (tv) tvText(14f, FontWeight.Medium) else MaterialTheme.typography.labelMedium,
            )
            message.agentName?.let { name ->
                Text(
                    "· $name",
                    color = palette.muted,
                    style = if (tv) tvText(13f) else MaterialTheme.typography.labelSmall,
                )
            }
            if (message.streaming) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.8.dp, color = palette.primary)
            }
        }
        Column(
            Modifier
                .widthIn(max = if (tv) 1020.dp else 760.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(background, shape)
                .border(1.dp, palette.border, shape)
                .padding(if (tv) 16.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (message.reasoning.isNotBlank()) {
                var showReasoning by remember(message.id) { mutableStateOf(false) }
                HarnessButton(
                    text = if (showReasoning) "收起思考过程" else "查看思考过程",
                    onClick = { showReasoning = !showReasoning },
                    palette = palette,
                    tv = tv,
                    compact = true,
                    icon = if (showReasoning) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                )
                if (showReasoning) {
                    HarnessMarkdown(
                        text = message.reasoning,
                        color = palette.muted,
                        style = if (tv) tvText(15f) else MaterialTheme.typography.bodySmall,
                        palette = palette,
                        tv = tv,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceHigh, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                    )
                }
            }
            if (message.text.isNotBlank()) {
                if (message.error) {
                    Text(
                        text = message.text,
                        color = contentColor,
                        style = if (tv) tvText(20f) else MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    HarnessMarkdown(
                        text = message.text,
                        color = contentColor,
                        style = if (tv) tvText(20f) else MaterialTheme.typography.bodyLarge,
                        palette = palette,
                        tv = tv,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (message.streaming && message.toolCards.isEmpty()) {
                Text(
                    text = "正在生成…",
                    color = palette.muted,
                    style = if (tv) tvText(17f) else MaterialTheme.typography.bodyMedium,
                )
            }
            message.toolCards.forEach { card ->
                HarnessToolCardView(card = card, palette = palette, tv = tv)
            }
        }
    }
}

@Composable
private fun HarnessToolCardView(card: HarnessToolCard, palette: HarnessPalette, tv: Boolean) {
    var expanded by remember(card.id) { mutableStateOf(false) }
    val statusColor = when (card.status) {
        HarnessToolStatus.RUNNING -> palette.primary
        HarnessToolStatus.WAITING_APPROVAL -> palette.warn
        HarnessToolStatus.DONE -> palette.ok
        HarnessToolStatus.DENIED, HarnessToolStatus.ERROR -> palette.error
    }
    val statusText = when (card.status) {
        HarnessToolStatus.RUNNING -> "运行中"
        HarnessToolStatus.WAITING_APPROVAL -> "等待确认"
        HarnessToolStatus.DONE -> "完成"
        HarnessToolStatus.DENIED -> "已拒绝"
        HarnessToolStatus.ERROR -> "失败"
    }
    val icon: ImageVector = when (card.status) {
        HarnessToolStatus.RUNNING -> Icons.Filled.Refresh
        HarnessToolStatus.WAITING_APPROVAL -> Icons.Filled.Info
        HarnessToolStatus.DONE -> Icons.Filled.CheckCircle
        HarnessToolStatus.DENIED -> Icons.Filled.Close
        HarnessToolStatus.ERROR -> Icons.Filled.Warning
    }
    val shape = RoundedCornerShape(14.dp)
    val hasMore = !card.detail.isNullOrBlank() || !card.argumentsPreview.isNullOrBlank()
    var focused by remember(card.id) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surfaceHigh, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) palette.primary else palette.border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = hasMore) { expanded = !expanded }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(icon, null, tint = statusColor, modifier = Modifier.size(18.dp))
            Text(
                text = card.label,
                color = palette.ink,
                style = if (tv) tvText(17f, FontWeight.Medium) else MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HarnessRiskPill(card.risk, palette, tv)
            Text(
                text = statusText,
                color = statusColor,
                style = if (tv) tvText(13.5f, FontWeight.Medium) else MaterialTheme.typography.labelSmall,
            )
            if (hasMore) {
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "收起工具结果" else "展开工具结果",
                    tint = palette.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        card.summary?.takeIf { it.isNotBlank() }?.let { summary ->
            Text(
                text = summary,
                color = palette.muted,
                style = if (tv) tvText(14f) else MaterialTheme.typography.bodySmall,
            )
        }
        if (expanded) {
            card.argumentsPreview?.takeIf { it.isNotBlank() && it != "{}" }?.let { args ->
                Text(
                    text = "参数：$args",
                    color = palette.muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (tv) 14.sp else 12.sp,
                )
            }
            card.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                Text(
                    text = detail.take(4000),
                    color = palette.ink.copy(alpha = 0.9f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (tv) 14.sp else 12.sp,
                )
            }
        }
    }
}

@Composable
private fun HarnessComposer(
    input: String,
    onInput: (String) -> Unit,
    running: Boolean,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    palette: HarnessPalette,
    tv: Boolean,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                start = if (tv) 48.dp else 16.dp,
                end = if (tv) 48.dp else 16.dp,
                top = 4.dp,
                bottom = if (tv) 18.dp else 10.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HarnessField(
                value = input,
                onValueChange = onInput,
                label = "问 myHarness",
                placeholder = if (tv) "选择输入框后用遥控器输入问题" else "例如：最近哪路数据源不稳定？",
                palette = palette,
                tv = tv,
                modifier = Modifier.weight(1f),
                singleLine = false,
                maxLines = if (tv) 3 else 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (!running && input.isNotBlank()) {
                            val text = input
                            onInput("")
                            onSend(text)
                        }
                    },
                ),
            )
            if (running) {
                HarnessButton(
                    text = "停止",
                    onClick = onStop,
                    palette = palette,
                    tv = tv,
                    icon = Icons.Filled.Close,
                )
            } else {
                HarnessButton(
                    text = "发送",
                    onClick = {
                        if (input.isNotBlank()) {
                            val text = input
                            onInput("")
                            onSend(text)
                        }
                    },
                    enabled = input.isNotBlank(),
                    palette = palette,
                    tv = tv,
                    primary = true,
                    icon = Icons.AutoMirrored.Filled.Send,
                )
            }
        }
        Text(
            "内容会发送到你配置的模型端点。设置写入与后台监测开关始终先弹窗确认。",
            color = palette.muted,
            style = if (tv) tvText(12.5f) else MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun HarnessApprovalDialog(
    approval: HarnessApproval,
    palette: HarnessPalette,
    tv: Boolean,
    onDecision: (Boolean) -> Unit,
) {
    val cancelRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { cancelRequester.requestFocus() }
    }
    Dialog(
        onDismissRequest = { onDecision(false) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize().padding(if (tv) 80.dp else 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .heightIn(max = if (tv) 660.dp else 620.dp)
                    .clip(shape)
                    .background(palette.surface, shape)
                    .border(1.dp, palette.border, shape)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Warning, null, tint = palette.warn, modifier = Modifier.size(24.dp))
                    Text(
                        text = approval.title,
                        color = palette.ink,
                        style = if (tv) tvText(24f, FontWeight.Bold) else MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = approval.description,
                    color = palette.muted,
                    style = if (tv) tvText(16f) else MaterialTheme.typography.bodyMedium,
                )
                if (approval.lines.isNotEmpty()) {
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        approval.lines.forEach { line ->
                            val itemShape = RoundedCornerShape(14.dp)
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(itemShape)
                                    .background(palette.surfaceHigh, itemShape)
                                    .border(1.dp, palette.border, itemShape)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = line.label,
                                    color = palette.muted,
                                    style = if (tv) tvText(13.5f) else MaterialTheme.typography.labelMedium,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = line.oldValue,
                                        color = palette.muted,
                                        style = if (tv) tvText(17f) else MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = "→",
                                        color = palette.muted,
                                        style = if (tv) tvText(17f) else MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = line.newValue,
                                        color = palette.ink,
                                        style = if (tv) tvText(17f, FontWeight.Medium) else MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HarnessButton(
                        text = "取消",
                        onClick = { onDecision(false) },
                        palette = palette,
                        tv = tv,
                        modifier = Modifier.focusRequester(cancelRequester),
                    )
                    HarnessButton(
                        text = "确认执行",
                        onClick = { onDecision(true) },
                        palette = palette,
                        tv = tv,
                        primary = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun HarnessAgentPickerDialog(
    state: HarnessUiState,
    palette: HarnessPalette,
    tv: Boolean,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstRequester.requestFocus() }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize().padding(if (tv) 72.dp else 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .heightIn(max = if (tv) 700.dp else 640.dp)
                    .clip(shape)
                    .background(palette.surface, shape)
                    .border(1.dp, palette.border, shape)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "选择 Agent",
                        color = palette.ink,
                        style = if (tv) tvText(24f, FontWeight.Bold) else MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    HarnessButton(
                        text = "关闭",
                        onClick = onDismiss,
                        palette = palette,
                        tv = tv,
                        compact = true,
                    )
                }
                Text(
                    text = "由你指定主导 Agent，或让模型按问题自动选择。需要时可邀请其他专家 Agent 协作一层；没有固定流程，模型可自由组合工具与方法。",
                    color = palette.muted,
                    style = if (tv) tvText(14.5f) else MaterialTheme.typography.bodySmall,
                )
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HarnessAgentOption(
                        title = "自动选择",
                        subtitle = "模型决定是否邀请专家协作",
                        description = "默认由速报助手总控；根据问题和当前界面按需路由，最多协作一层。",
                        selected = state.config.selectedAgentId == null,
                        palette = palette,
                        tv = tv,
                        modifier = Modifier.focusRequester(firstRequester),
                        onClick = { onSelect(null) },
                    )
                    HarnessAgents.agents.forEach { agent ->
                        HarnessAgentOption(
                            title = agent.name,
                            subtitle = agent.tagline,
                            description = agent.description,
                            selected = state.config.selectedAgentId == agent.id,
                            palette = palette,
                            tv = tv,
                            onClick = { onSelect(agent.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HarnessAgentOption(
    title: String,
    subtitle: String,
    description: String,
    selected: Boolean,
    palette: HarnessPalette,
    tv: Boolean,
    modifier: Modifier = Modifier,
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
    val muted = when {
        focused && tv -> TvColors.OnFocusMuted
        selected -> palette.onPrimaryContainer.copy(alpha = 0.8f)
        else -> palette.muted
    }
    Column(
        modifier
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
                text = title,
                color = fg,
                style = if (tv) tvText(18f, FontWeight.Medium) else MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(Icons.Filled.Check, null, tint = fg, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            text = subtitle,
            color = muted,
            style = if (tv) tvText(14f, FontWeight.Medium) else MaterialTheme.typography.labelMedium,
        )
        Text(
            text = description,
            color = muted,
            style = if (tv) tvText(13.5f) else MaterialTheme.typography.bodySmall,
        )
    }
}
