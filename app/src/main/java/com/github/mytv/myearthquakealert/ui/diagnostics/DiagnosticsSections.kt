package com.github.mytv.myearthquakealert.ui.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.diagnostics.Diagnostics
import com.github.mytv.myearthquakealert.diagnostics.FixAction
import com.github.mytv.myearthquakealert.diagnostics.HealthLevel
import com.github.mytv.myearthquakealert.diagnostics.LogEntry
import com.github.mytv.myearthquakealert.diagnostics.SelfTestRun
import com.github.mytv.myearthquakealert.diagnostics.SelfTestStep
import com.github.mytv.myearthquakealert.diagnostics.SelfTestStepResult
import com.github.mytv.myearthquakealert.diagnostics.StepStatus
import com.github.mytv.myearthquakealert.service.DeliveryChecks
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.ui.components.PageHeader
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.quakes.PillChip
import com.github.mytv.myearthquakealert.ui.settings.components.Formats
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.status

// ---------------------------------------------------------------- 端到端自检

@Composable
private fun stepTitle(step: SelfTestStep): String = stringResource(
    when (step) {
        SelfTestStep.NETWORK -> R.string.pg_step_network
        SelfTestStep.SOURCES -> R.string.pg_step_sources
        SelfTestStep.CLOCK -> R.string.pg_step_clock
        SelfTestStep.LOCATION -> R.string.pg_step_location
        SelfTestStep.PERMISSIONS -> R.string.pg_step_permissions
        SelfTestStep.SYSTEM_LIMITS -> R.string.pg_step_limits
        SelfTestStep.PIPELINE -> R.string.pg_step_pipeline
        SelfTestStep.PRESENTATION -> R.string.pg_step_presentation
    }
)

/**
 * Opens the screen behind a self-test fix. Returns false for [FixAction.LOCATION_PERMISSION],
 * which the caller requests as a runtime permission; [onError] gets the notice to show when
 * the system screen cannot be opened.
 */
internal fun openFix(context: Context, action: FixAction, onError: (Int) -> Unit): Boolean {
    fun requirement(r: DeliveryRequirement): Boolean {
        if (!DeliveryChecks.fix(context, r)) onError(R.string.pg_open_settings_failed)
        return true
    }
    fun intent(action: String): Boolean {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            onError(R.string.pg_open_settings_failed)
        }
        return true
    }
    return when (action) {
        FixAction.NOTIFICATION_SETTINGS -> requirement(DeliveryRequirement.NOTIFICATIONS)
        FixAction.OVERLAY_SETTINGS -> requirement(DeliveryRequirement.OVERLAY)
        FixAction.FULL_SCREEN_SETTINGS -> requirement(DeliveryRequirement.FULL_SCREEN_INTENT)
        FixAction.BATTERY_OPTIMIZATION -> requirement(DeliveryRequirement.BATTERY_OPTIMIZATION)
        FixAction.AUTO_START -> requirement(DeliveryRequirement.AUTO_START)
        FixAction.NETWORK_SETTINGS -> intent(Settings.ACTION_WIRELESS_SETTINGS)
        FixAction.DATE_SETTINGS -> intent(Settings.ACTION_DATE_SETTINGS)
        FixAction.LOCATION_PERMISSION -> false
    }
}

/** "3 分钟前 · 7 项通过，1 项警告", "第 3 / 8 步" while running, "尚未运行" before the first run. */
@Composable
private fun selfTestSummary(run: SelfTestRun?, formats: Formats, now: Long): String {
    if (run == null) return stringResource(R.string.pg_selftest_never)
    if (run.running) {
        val index = run.steps.indexOfFirst { it.status == StepStatus.RUNNING }.takeIf { it >= 0 }
            ?: run.steps.count { it.status != StepStatus.PENDING }.coerceAtMost(run.steps.size - 1)
        return stringResource(R.string.pg_selftest_step, index + 1, run.steps.size)
    }
    val parts = buildList {
        add(formats.ago(run.finishedAt ?: run.startedAt, now))
        add(stringResource(R.string.pg_selftest_pass, run.steps.count { it.status == StepStatus.PASS }))
        run.steps.count { it.status == StepStatus.WARN }.takeIf { it > 0 }?.let { add(stringResource(R.string.pg_selftest_warn, it)) }
        run.steps.count { it.status == StepStatus.FAIL }.takeIf { it > 0 }?.let { add(stringResource(R.string.pg_selftest_fail, it)) }
    }
    return parts.first() + " · " + parts.drop(1).joinToString(stringResource(R.string.pg_comma))
}

/**
 * 端到端自检 (redesign .stest): the last result and 运行自检; once run, the eight steps with
 * live status, a 修复 entry on every warning or failure, and 再次运行. Then the 事件日志 link.
 */
@Composable
internal fun SelfTestSection(
    run: SelfTestRun?,
    formats: Formats,
    now: Long,
    logCount: Int,
    onRun: () -> Unit,
    onFix: (FixAction) -> Unit,
    onOpenLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val running = run?.running == true
    val shape = RoundedCornerShape(22.dp)
    val summary = selfTestSummary(run, formats, now)
    Column(modifier.padding(horizontal = Spacing.page)) {
        DiagSectionTitle(stringResource(R.string.pg_diag_selftest))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(diagCardSurface())
                .border(1.dp, colors.outlineVariant, shape)
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            if (run != null) {
                Column(Modifier.padding(bottom = 14.dp)) {
                    run.steps.forEach { StepRow(it, onFix) }
                }
            }
            Text(
                if (running) summary else stringResource(R.string.rd_diag_selftest_last, summary),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 21.sp, fontFeatureSettings = "tnum"),
                color = colors.onSurfaceVariant,
            )
            if (!running) {
                FilledTonalButton(
                    onClick = hapticClick(onRun),
                    modifier = Modifier.padding(top = 14.dp).fillMaxWidth().height(48.dp).tvFocusHighlight(RoundedCornerShape(24.dp)),
                ) {
                    Text(
                        stringResource(if (run == null) R.string.pg_selftest_run else R.string.rd_diag_selftest_again),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                    )
                }
            }
        }
        DiagRowLink(
            icon = Icons.Outlined.History,
            title = stringResource(R.string.pg_diag_log),
            value = stringResource(R.string.rd_diag_log_count, logCount),
            onClick = onOpenLog,
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}

/** One step (redesign .steps li): status icon and name; warnings and failures add the detail and 修复. */
@Composable
private fun StepRow(result: SelfTestStepResult, onFix: (FixAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val problem = result.status == StepStatus.WARN || result.status == StepStatus.FAIL
    Row(
        Modifier.fillMaxWidth().heightIn(min = 34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StepStatusIcon(result.status)
        Column(Modifier.weight(1f).padding(vertical = if (problem) 4.dp else 0.dp)) {
            Text(stepTitle(result.step), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 20.sp), color = colors.onSurface)
            if (problem && result.detail.isNotBlank()) {
                Text(result.detail, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp), color = colors.onSurfaceVariant)
            }
        }
        val fix = result.fix
        if (problem && fix != null) {
            TextButton(onClick = hapticClick { onFix(fix) }, modifier = Modifier.height(36.dp).tvFocusHighlight(RoundedCornerShape(18.dp))) {
                Text(stringResource(R.string.pg_selftest_fix), style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepStatusIcon(status: StepStatus) {
    val size = Modifier.size(20.dp)
    when (status) {
        StepStatus.RUNNING -> LoadingIndicator(modifier = size, color = MaterialTheme.colorScheme.primary)
        StepStatus.PENDING -> Icon(Icons.Outlined.RadioButtonUnchecked, contentDescription = stringResource(R.string.pg_selftest_waiting), tint = MaterialTheme.colorScheme.outline, modifier = size)
        StepStatus.PASS -> Icon(Icons.Outlined.CheckCircle, contentDescription = stringResource(R.string.pg_selftest_passed), tint = MaterialTheme.status.ok, modifier = size)
        StepStatus.WARN -> Icon(Icons.Outlined.Warning, contentDescription = stringResource(R.string.pg_level_warn), tint = MaterialTheme.status.warn, modifier = size)
        StepStatus.FAIL -> Icon(Icons.Outlined.Error, contentDescription = stringResource(R.string.pg_selftest_failed), tint = MaterialTheme.colorScheme.error, modifier = size)
    }
}

// ---------------------------------------------------------------- 事件日志

private const val LOG_PAGE = 80

@Composable
private fun healthLevelLabel(level: HealthLevel): String = stringResource(
    when (level) {
        HealthLevel.OK -> R.string.pg_log_ok
        HealthLevel.INFO -> R.string.pg_log_info
        HealthLevel.WARN -> R.string.pg_log_warn
        HealthLevel.ERROR -> R.string.pg_log_error
    }
)

private fun logLine(entry: LogEntry, formats: Formats): String =
    "${formats.clockMillis(entry.time)} ${entry.tag} ${entry.message}"

/**
 * 事件日志 (redesign VIEWS.log): its own page under 诊断. Level chips are multi-select (all on
 * at first), module tags single-select; monospace only in the log body, times bold. 复制 and
 * 导出 sit in the top bar; 显示更早的 N 条 pages further back.
 */
@Composable
internal fun EventLogPage(
    formats: Formats,
    onBack: () -> Unit,
    onExport: () -> Unit,
    notify: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val log by Diagnostics.log.collectAsStateWithLifecycle()
    // Levels switched off; every level shows at first.
    var hidden by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    var limit by rememberSaveable { mutableIntStateOf(LOG_PAGE) }
    val tags = remember(log) { log.groupingBy { it.tag }.eachCount().entries.sortedByDescending { it.value }.take(6).map { it.key } }
    val filtered = remember(log, hidden, tag) {
        log.asReversed().filter { entry -> entry.level.name !in hidden && (tag == null || entry.tag == tag) }
    }
    val bottomInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()

    Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        DiagTopBar(onBack = onBack) {
            TextButton(
                onClick = hapticClick {
                    val text = filtered.joinToString("\n") { logLine(it, formats) }
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("log", text))
                    notify(R.string.pg_log_copied)
                },
                enabled = filtered.isNotEmpty(),
                modifier = Modifier.tvFocusHighlight(RoundedCornerShape(20.dp)),
            ) {
                Text(stringResource(R.string.pg_log_copy), style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
            }
            IconButton(onClick = hapticClick(onExport), modifier = Modifier.tvFocusHighlight(CircleShape)) {
                Icon(Icons.Outlined.IosShare, contentDescription = stringResource(R.string.pg_export))
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 28.dp + bottomInset),
        ) {
            item(key = "header") {
                PageHeader(
                    stringResource(R.string.pg_diag_log),
                    subtitle = stringResource(R.string.rd_diag_log_sub, log.size),
                    modifier = Modifier.diagPageWidth(),
                )
            }
            item(key = "chips") {
                Row(
                    Modifier
                        .diagPageWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = Spacing.page, end = Spacing.page, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HealthLevel.entries.forEach { level ->
                        val on = level.name !in hidden
                        PillChip(
                            selected = on,
                            label = healthLevelLabel(level),
                            role = Role.Checkbox,
                            onClick = {
                                hidden = if (on) hidden + level.name else hidden - level.name
                                limit = LOG_PAGE
                            },
                        )
                    }
                    if (tags.isNotEmpty()) {
                        Box(Modifier.size(width = 1.dp, height = 28.dp).background(colors.outline.copy(alpha = 0.5f)))
                    }
                    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tags.forEach { t ->
                            PillChip(
                                selected = tag == t,
                                label = t,
                                mono = true,
                                onClick = {
                                    tag = if (tag == t) null else t
                                    limit = LOG_PAGE
                                },
                            )
                        }
                    }
                }
            }
            item(key = "log") { LogBox(log.isEmpty(), filtered, limit, formats, Modifier.diagPageWidth()) }
            if (filtered.size > limit) {
                item(key = "more") {
                    TextButton(
                        onClick = hapticClick { limit += LOG_PAGE * 3 },
                        modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp).tvFocusHighlight(RoundedCornerShape(24.dp)),
                    ) {
                        Text(stringResource(R.string.pg_log_more, filtered.size - limit), style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
                    }
                }
            }
        }
    }
}

/** The monospace log body (redesign .logbox): time bold, tag in its level colour. */
@Composable
private fun LogBox(empty: Boolean, entries: List<LogEntry>, limit: Int, formats: Formats, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val okColor = MaterialTheme.status.ok
    val warnColor = MaterialTheme.status.warn
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .clip(shape)
            .background(diagCardSurface())
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (entries.isEmpty()) {
            Text(
                stringResource(if (empty) R.string.pg_log_empty else R.string.pg_log_no_match),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
                color = colors.onSurfaceVariant,
            )
        } else {
            val shown = entries.take(limit)
            val pad = shown.maxOf { it.tag.length }.coerceAtMost(10)
            SelectionContainer {
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    shown.forEach { entry ->
                        val levelColor = when (entry.level) {
                            HealthLevel.OK -> okColor
                            HealthLevel.WARN -> warnColor
                            HealthLevel.ERROR -> colors.error
                            HealthLevel.INFO -> colors.primary
                        }
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)) { append(formats.clockMillis(entry.time)) }
                                append(' ')
                                withStyle(SpanStyle(color = levelColor, fontWeight = FontWeight.SemiBold)) { append(entry.tag.padEnd(pad)) }
                                append(' ')
                                append(entry.message)
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp,
                            lineHeight = 25.sp,
                            color = colors.onSurfaceVariant,
                            softWrap = false,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Content column of the diagnostics pages: full width on phones, 720 dp centred on wide windows. */
internal fun Modifier.diagPageWidth(): Modifier = widthIn(max = 720.dp).fillMaxWidth()
