package com.github.mytv.myearthquakealert.ui.diagnostics

import android.Manifest
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.repository.UserSettings
import com.github.mytv.myearthquakealert.data.source.EewSource
import com.github.mytv.myearthquakealert.diagnostics.AvailabilitySlot
import com.github.mytv.myearthquakealert.diagnostics.Diagnostics
import com.github.mytv.myearthquakealert.diagnostics.DiagnosticsExport
import com.github.mytv.myearthquakealert.diagnostics.HealthMetrics
import com.github.mytv.myearthquakealert.diagnostics.LogEntry
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.service.EewMonitorService
import com.github.mytv.myearthquakealert.service.LinkState
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.service.MonitorState
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.service.MonitorStatus
import com.github.mytv.myearthquakealert.service.SourceHealth
import com.github.mytv.myearthquakealert.service.StartOrigin
import com.github.mytv.myearthquakealert.ui.components.PageHeader
import com.github.mytv.myearthquakealert.ui.components.StatusShape
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.overview.ServiceCard
import com.github.mytv.myearthquakealert.ui.settings.components.Formats
import com.github.mytv.myearthquakealert.ui.settings.components.displayPhase
import com.github.mytv.myearthquakealert.ui.settings.components.pauseEnd
import com.github.mytv.myearthquakealert.ui.settings.components.rememberFormats
import com.github.mytv.myearthquakealert.ui.settings.components.rememberNow
import com.github.mytv.myearthquakealert.ui.settings.components.startHistory
import com.github.mytv.myearthquakealert.ui.settings.locationSourceLabel
import com.github.mytv.myearthquakealert.ui.theme.EeqNumerals
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import kotlinx.coroutines.launch
import java.util.Locale

/** Everything the diagnostics page renders, collected once. */
internal class DiagnosticsData(
    val settings: UserSettings?,
    val monitor: MonitorState,
    val metrics: HealthMetrics,
    val slots: List<AvailabilitySlot>,
    val phase: MonitorPhase,
    val pauseUntil: Long,
    val now: Long,
    val formats: Formats,
) {
    val enabledSources: Set<EewSource> get() = settings?.enabledSources ?: monitor.sources.map { it.source }.toSet()
    val active: Boolean get() = phase != MonitorPhase.OFF && phase != MonitorPhase.PAUSED
}

/** The two pages of 诊断: the overview and its 事件日志. */
private enum class DiagPage { MAIN, LOG }

/**
 * 诊断 (redesign VIEWS.diag): a sub-page with its own top bar — back arrow ([onBack], none
 * when null, e.g. on TV) and 导出诊断包 — then 诊断 with the conclusion, the 24 h availability
 * as one large number over its bar, 数据链路, every source, the ten metrics, the end-to-end
 * self test and the link to 事件日志 (VIEWS.log), which opens as a second page. Notices
 * (日志已复制 …) are snackbars.
 *
 * @param compact the compact 服务状态 card for side panes instead of the page.
 * @param onOpenFull shown as 查看完整诊断 under the compact card when non-null.
 */
@Composable
fun DiagnosticsScreen(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onOpenFull: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val app = context.applicationContext as MyEarthQuakeAlertApp
    val settings by app.settingsRepository.settings.collectAsStateWithLifecycle<UserSettings?>(initialValue = null)
    val monitor by MonitorStatus.state.collectAsStateWithLifecycle()
    val metrics by Diagnostics.metrics.collectAsStateWithLifecycle()
    val slots by Diagnostics.availability.collectAsStateWithLifecycle()
    val formats = rememberFormats()
    val now = rememberNow()
    val current = settings
    val phase = if (current != null) displayPhase(monitor, current, now) else monitor.phase
    val pauseUntil = if (current != null) pauseEnd(monitor, current) else monitor.pauseUntil
    val data = DiagnosticsData(current, monitor, metrics, slots, phase, pauseUntil, now, formats)

    if (compact) {
        // The overview's 服务状态 card; one card for every side pane.
        Column(modifier) {
            ServiceCard(phase, monitor, metrics, now, Modifier.fillMaxWidth())
            if (onOpenFull != null) {
                TextButton(onClick = hapticClick(onOpenFull), modifier = Modifier.align(Alignment.End).tvFocusHighlight(RoundedCornerShape(20.dp))) {
                    Text(stringResource(R.string.pg_diag_open_full))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
        return
    }

    var page by rememberSaveable { mutableStateOf(DiagPage.MAIN) }
    BackHandler(enabled = page == DiagPage.LOG) { page = DiagPage.MAIN }
    // Kept here so coming back from 事件日志 returns to the same place on the page.
    val mainList = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (Int) -> Unit = { id ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(context.getString(id))
        }
    }
    val export = { exportDiagnostics(context, notify) }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        when (page) {
            DiagPage.MAIN -> DiagnosticsPage(data, mainList, onBack, onOpenLog = { page = DiagPage.LOG }, onExport = export, notify = notify)
            DiagPage.LOG -> EventLogPage(formats, onBack = { page = DiagPage.MAIN }, onExport = export, notify = notify)
        }
        DiagSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** Shares the diagnostics bundle (system share sheet); [onError] gets the notice on failure. */
internal fun exportDiagnostics(context: Context, onError: (Int) -> Unit) {
    try {
        DiagnosticsExport.share(context)
    } catch (e: Exception) {
        Log.w("DiagnosticsScreen", "Diagnostics export failed", e)
        onError(R.string.pg_export_failed)
    }
}

/** Card colour on the page background (redesign --surface on --paper). */
@Composable
internal fun diagCardSurface(): Color {
    val c = MaterialTheme.colorScheme
    return if (c.surface.luminance() > 0.5f) c.surfaceContainerLowest else c.surfaceContainerLow
}

@Composable
private fun DiagnosticsPage(
    data: DiagnosticsData,
    listState: LazyListState,
    onBack: (() -> Unit)?,
    onOpenLog: () -> Unit,
    onExport: () -> Unit,
    notify: (Int) -> Unit,
) {
    val context = LocalContext.current
    val log by Diagnostics.log.collectAsStateWithLifecycle()
    val selfTest by Diagnostics.selfTest.collectAsStateWithLifecycle()
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    val bottomInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        DiagTopBar(onBack = onBack) {
            IconButton(onClick = hapticClick(onExport), modifier = Modifier.tvFocusHighlight(CircleShape)) {
                Icon(Icons.Outlined.IosShare, contentDescription = stringResource(R.string.pg_export))
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 28.dp + bottomInset),
        ) {
            item(key = "header") { PageHeader(stringResource(R.string.pg_diagnostics), Modifier.diagPageWidth()) }
            item(key = "health") { HealthSection(data, Modifier.diagPageWidth()) }
            item(key = "pipeline") { PipelineSection(data, Modifier.diagPageWidth()) }
            item(key = "sources") { SourcesSection(data, Modifier.diagPageWidth()) }
            item(key = "metrics") { MetricsSection(data, log, Modifier.diagPageWidth()) }
            item(key = "selftest") {
                SelfTestSection(
                    run = selfTest,
                    formats = data.formats,
                    now = data.now,
                    logCount = log.size,
                    onRun = { if (!EewMonitorService.selfTest(context)) notify(R.string.pg_command_failed) },
                    onFix = { action ->
                        if (!openFix(context, action, notify)) {
                            locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    },
                    onOpenLog = onOpenLog,
                    modifier = Modifier.diagPageWidth(),
                )
            }
        }
    }
}

@Composable
private fun healthTitle(phase: MonitorPhase): String = stringResource(
    when (phase) {
        MonitorPhase.MONITORING -> R.string.pg_diag_ok
        MonitorPhase.CONNECTING -> R.string.pg_diag_title_connecting
        MonitorPhase.RECONNECTING -> R.string.pg_diag_title_reconnecting
        MonitorPhase.DEGRADED -> R.string.pg_diag_title_degraded
        MonitorPhase.LIMITED -> R.string.pg_diag_title_limited
        MonitorPhase.PAUSED -> R.string.pg_diag_title_paused
        MonitorPhase.OFF -> R.string.pg_diag_title_off
    }
)

internal fun percent(ratio: Double): String = String.format(Locale.ROOT, "%.1f", ratio * 100)

/** Start of the 24 h bar: the first published cell, padded on the left to 96 cells. */
private fun availabilityStart(data: DiagnosticsData): Long =
    data.slots.takeLast(AvailabilitySlots).firstOrNull()?.start?.let {
        it - (AvailabilitySlots - minOf(AvailabilitySlots, data.slots.size)) * 15 * 60_000L
    } ?: (data.now - 24 * 3_600_000L)

/**
 * 健康头 (redesign .dg-st / .dg-big): status shape and conclusion, the 24 h availability as
 * one large number, what it is made of, the bar and its axis.
 */
@Composable
private fun HealthSection(data: DiagnosticsData, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val formats = data.formats
    val monitor = data.monitor
    val metrics = data.metrics
    val sub = when {
        data.active -> buildList {
            monitor.runningSince?.takeIf { it <= data.now }?.let { add(stringResource(R.string.pg_diag_running, formats.duration(data.now - it))) }
            monitor.startOrigin?.let { add(stringResource(R.string.pg_diag_origin, formats.originLabel(it))) }
        }.joinToString(" · ").ifEmpty { null }
        data.phase == MonitorPhase.PAUSED && data.pauseUntil > data.now ->
            stringResource(R.string.pg_diag_paused_until, formats.clockWithDay(data.pauseUntil, data.now))
        else -> stringResource(R.string.pg_diag_history)
    }
    val availability = metrics.availability24h
    val level = MetricThresholds.availability(availability)
    val caption = buildList {
        add(stringResource(R.string.rd_diag_availability_label))
        add(stringResource(R.string.pg_diag_reconnects, metrics.reconnects24h))
        if (metrics.longestOutageMs > 0) add(stringResource(R.string.pg_diag_longest, formats.duration(metrics.longestOutageMs)))
    }.joinToString(" · ")
    Column(modifier.padding(horizontal = Spacing.page)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusShape(data.phase, size = 32.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    healthTitle(data.phase),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium),
                    color = colors.onSurface,
                )
                if (sub != null) {
                    Text(sub, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp), color = colors.onSurfaceVariant)
                }
            }
        }
        Row(Modifier.padding(top = 8.dp).semantics(mergeDescendants = true) {}) {
            Text(
                availability?.let { percent(it) } ?: "—",
                style = EeqNumerals.big,
                color = levelValueColor(level),
                modifier = Modifier.alignByBaseline(),
            )
            if (availability != null) {
                Text(
                    "%",
                    style = EeqNumerals.big.copy(fontSize = 34.sp, lineHeight = 34.sp),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline().padding(start = 2.dp),
                )
            }
        }
        Text(caption, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp), color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        AvailabilityBar(
            data.slots,
            modifier = Modifier.padding(top = 22.dp),
            description = availability?.let { stringResource(R.string.pg_diag_availability, percent(it)) },
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val axis = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontFeatureSettings = "tnum")
            Text(formats.dayTime(availabilityStart(data), data.now, seconds = false), style = axis, color = colors.outline)
            Text(stringResource(R.string.rd_diag_axis_cell), style = axis, color = colors.outline)
            Text(stringResource(R.string.pg_now), style = axis, color = colors.outline)
        }
    }
}

/** 数据链路: 数据源 → 连接 → 解析 → 评估 → 呈现, and the end-to-end time under it. */
@Composable
private fun PipelineSection(data: DiagnosticsData, modifier: Modifier = Modifier) {
    val metrics = data.metrics
    val monitor = data.monitor
    val running = data.active
    val total = data.enabledSources.size
    val connected = monitor.connectedCount
    val requiredMissing = monitor.missing.any { it.required }
    val fullScreenMissing = DeliveryRequirement.FULL_SCREEN_INTENT in monitor.missing
    val dash = "—"
    val nodes = listOf(
        PipeNode(stringResource(R.string.pg_pipe_source), "Wolfx", if (running) MetricLevel.GOOD else MetricLevel.UNKNOWN),
        PipeNode(
            stringResource(R.string.pg_pipe_link),
            if (running) stringResource(R.string.pg_pipe_link_value, connected, total) else dash,
            when {
                !running -> MetricLevel.UNKNOWN
                connected >= total && total > 0 -> MetricLevel.GOOD
                connected > 0 -> MetricLevel.WARN
                else -> MetricLevel.BAD
            },
        ),
        PipeNode(
            stringResource(R.string.pg_pipe_parse),
            metrics.pipelineParseMs?.let { stringResource(R.string.pg_ms, it) } ?: dash,
            if (metrics.pipelineParseMs != null) MetricLevel.GOOD else MetricLevel.UNKNOWN,
        ),
        PipeNode(
            stringResource(R.string.pg_pipe_evaluate),
            metrics.pipelineEvaluateMs?.let { stringResource(R.string.pg_ms, it) } ?: dash,
            if (metrics.pipelineEvaluateMs != null) MetricLevel.GOOD else MetricLevel.UNKNOWN,
        ),
        PipeNode(
            stringResource(R.string.pg_pipe_present),
            when {
                !running -> stringResource(R.string.pg_pipe_idle)
                requiredMissing -> stringResource(R.string.pg_phase_limited)
                fullScreenMissing -> stringResource(R.string.pg_pipe_partial)
                else -> stringResource(R.string.pg_pipe_ready)
            },
            when {
                !running -> MetricLevel.UNKNOWN
                requiredMissing -> MetricLevel.BAD
                fullScreenMissing -> MetricLevel.WARN
                else -> MetricLevel.GOOD
            },
        ),
    )
    Column(modifier.padding(horizontal = Spacing.page)) {
        DiagSectionTitle(stringResource(R.string.pg_diag_pipeline))
        PipelineStrip(nodes)
        metrics.endToEndMs?.let { ms ->
            Text(
                stringResource(R.string.rd_diag_end_to_end, data.formats.seconds(ms)),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

/** 数据源 (redesign .mx.srcs): dot, name, feed code and state, latency on the right. */
@Composable
private fun SourcesSection(data: DiagnosticsData, modifier: Modifier = Modifier) {
    val monitor = data.monitor
    val rows = if (monitor.sources.isNotEmpty()) {
        monitor.sources.sortedBy { it.source.ordinal }
    } else {
        data.enabledSources.sortedBy { it.ordinal }.map { SourceHealth(it) }
    }
    Column(modifier.padding(horizontal = Spacing.page)) {
        DiagSectionTitle(
            stringResource(R.string.pg_sources),
            note = if (data.active) stringResource(R.string.pg_diag_sources_connected, monitor.connectedCount, rows.size) else null,
        )
        rows.forEach { SourceRow(it, data) }
    }
}

@Composable
private fun SourceRow(health: SourceHealth, data: DiagnosticsData) {
    val colors = MaterialTheme.colorScheme
    val formats = data.formats
    val now = data.now
    val running = data.active
    val dot = when {
        !running -> colors.outline
        health.link == LinkState.CONNECTED -> levelAccent(MetricLevel.GOOD)
        health.link == LinkState.POLLING || health.link == LinkState.RECONNECTING || health.link == LinkState.CONNECTING -> levelAccent(MetricLevel.WARN)
        else -> colors.error
    }
    val others = (data.monitor.connectedCount - if (health.link == LinkState.CONNECTED || health.link == LinkState.POLLING) 1 else 0).coerceAtLeast(0)
    val detail = when {
        !running -> stringResource(R.string.pg_src_idle)
        health.link == LinkState.CONNECTED -> {
            val report = health.lastReport
            val reportAt = health.lastReportAt
            when {
                report != null && reportAt != null -> stringResource(
                    R.string.pg_src_last_report,
                    "${report.hypocenter} M${String.format(Locale.ROOT, "%.1f", report.magnitude)}",
                    formats.ago(reportAt, now),
                )
                health.lastFrameAt != null -> stringResource(R.string.pg_meta_heartbeat, formats.ago(health.lastFrameAt, now))
                else -> stringResource(R.string.pg_link_connected)
            }
        }
        health.link == LinkState.POLLING -> stringResource(R.string.pg_src_polling, health.consecutiveFailures)
        health.link == LinkState.RECONNECTING -> {
            val retry = health.nextRetryAt
            if (retry != null) {
                stringResource(R.string.pg_src_reconnecting, health.reconnectAttempt, ((retry - now + 999) / 1000).coerceAtLeast(0L), others)
            } else {
                stringResource(R.string.pg_link_reconnecting)
            }
        }
        health.link == LinkState.CONNECTING -> stringResource(R.string.pg_src_connecting)
        else -> stringResource(R.string.pg_link_disconnected)
    }
    val latency = health.lastLatencyMs?.takeIf { running }
    val code = health.source.wsUrl.substringAfterLast('/')
    DiagRow {
        StatusDot(dot)
        Column(Modifier.weight(1f)) {
            Text(
                formats.sourceName(health.source),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = colors.outline)) { append(code) }
                    append(" · ")
                    append(detail)
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.onSurfaceVariant,
            )
        }
        if (latency != null) {
            Text(
                stringResource(R.string.pg_seconds_value, formats.seconds(latency)),
                style = EeqNumerals.small.copy(fontSize = 18.sp, lineHeight = 22.sp),
                color = levelValueColor(MetricThresholds.latencyP95(latency)),
            )
        }
    }
}

private class MetricSpec(
    val label: String,
    val detail: String,
    val value: String,
    val level: MetricLevel,
)

@Composable
private fun levelLabel(level: MetricLevel): String = stringResource(
    when (level) {
        MetricLevel.GOOD -> R.string.pg_level_good
        MetricLevel.WARN -> R.string.pg_level_warn
        MetricLevel.BAD -> R.string.pg_level_bad
        MetricLevel.UNKNOWN -> R.string.pg_level_unknown
    }
)

/** "15 s", "+0.02 s", "3 次" — the value of a metric row with its unit. */
private fun withUnit(value: String?, unit: String?): String = when {
    value == null -> "—"
    unit.isNullOrEmpty() -> value
    else -> "$value $unit"
}

/** 指标: the ten metrics as rows, value and status dot on the right (redesign .mx). */
@Composable
private fun MetricsSection(data: DiagnosticsData, log: List<LogEntry>, modifier: Modifier = Modifier) {
    val m = data.metrics
    val formats = data.formats
    val now = data.now
    val noData = stringResource(R.string.pg_no_data)
    val settings = data.settings
    val restarted = remember(log, now / 60_000L) {
        startHistory(log, limit = 50).any { it.origin == StartOrigin.WATCHDOG && now - it.time < 24 * 3_600_000L }
    }
    val bootEnabled = settings?.let { it.serviceEnabled && it.bootStart } ?: false
    val bootWall = remember(now / 60_000L) { System.currentTimeMillis() - SystemClock.elapsedRealtime() }

    val rows = listOf(
        MetricSpec(
            stringResource(R.string.pg_metric_heartbeat),
            if (m.heartbeatAgeMs != null) stringResource(R.string.pg_metric_heartbeat_expect) else noData,
            withUnit(m.heartbeatAgeMs?.let { (it / 1000).toString() }, "s"),
            MetricThresholds.heartbeat(m.heartbeatAgeMs),
        ),
        MetricSpec(
            stringResource(R.string.pg_metric_latency),
            m.latencyP95Ms?.let { stringResource(R.string.pg_metric_latency_detail, formats.seconds(it), m.reportsToday) }
                ?: stringResource(R.string.pg_metric_reports_today, m.reportsToday),
            withUnit(m.latencyP50Ms?.let { formats.seconds(it) }, stringResource(R.string.pg_unit_s_p50)),
            MetricThresholds.latencyP95(m.latencyP95Ms),
        ),
        MetricSpec(
            stringResource(R.string.pg_metric_clock),
            m.clockCheckedAt?.let { stringResource(R.string.pg_metric_clock_detail, formats.clockSeconds(it)) } ?: noData,
            withUnit(m.clockOffsetMs?.let { formats.signedSeconds(it) }, "s"),
            MetricThresholds.clockOffset(m.clockOffsetMs),
        ),
        MetricSpec(
            stringResource(R.string.pg_metric_location),
            buildList {
                m.locationAccuracyM?.let { add(stringResource(R.string.pg_loc_accuracy, it.toInt())) }
                m.locationAgeMs?.let { add(formats.ago(now - it, now)) }
            }.joinToString(" · ").ifEmpty { if (m.locationSource != null) "" else noData },
            if (m.locationSource != null) locationSourceLabel(m.locationSource) else "—",
            MetricThresholds.location(m.locationSource, m.locationAgeMs),
        ),
        MetricSpec(
            stringResource(R.string.pg_metric_system),
            buildList {
                m.standbyBucket?.let { add(stringResource(R.string.pg_metric_bucket, it)) }
                m.dataSaverOn?.let { add(stringResource(if (it) R.string.pg_metric_data_saver_on else R.string.pg_metric_data_saver_off)) }
            }.joinToString(" · ").ifEmpty { noData },
            when (m.batteryOptimizationExempt) {
                true -> stringResource(R.string.pg_metric_exempt)
                false -> stringResource(R.string.pg_metric_not_exempt)
                null -> "—"
            },
            MetricThresholds.systemLimits(m.batteryOptimizationExempt, m.standbyBucket),
        ),
        MetricSpec(
            stringResource(R.string.pg_metric_watchdog),
            when {
                restarted -> stringResource(R.string.pg_metric_watchdog_restarted)
                m.watchdogNextRunAt != null -> stringResource(R.string.pg_metric_watchdog_next, formats.clockWithDay(m.watchdogNextRunAt, now))
                else -> noData
            },
            m.watchdogLastRunAt?.let { formats.clock(it) } ?: "—",
            MetricThresholds.watchdog(m.watchdogLastRunAt, m.watchdogNextRunAt, now, restarted),
        ),
        MetricSpec(
            stringResource(R.string.boot_start),
            when {
                !bootEnabled -> stringResource(R.string.boot_start_off)
                m.bootStartDelaySec != null -> stringResource(R.string.pg_metric_boot_detail, formats.dayTime(bootWall, now, seconds = false))
                else -> stringResource(R.string.pg_boot_this_none)
            },
            when {
                !bootEnabled -> stringResource(R.string.pg_short_off)
                m.bootStartDelaySec != null -> withUnit(m.bootStartDelaySec.toString(), "s")
                else -> "—"
            },
            MetricThresholds.bootStart(m.bootStartDelaySec, bootEnabled, data.active),
        ),
        MetricSpec(
            stringResource(R.string.pg_metric_process),
            data.monitor.detectorProcessStartedAt?.let { stringResource(R.string.pg_metric_process_detail, formats.duration(now - it)) }
                ?: stringResource(R.string.pg_src_idle),
            if (data.monitor.detectorProcessStartedAt != null) stringResource(R.string.pg_metric_process_value) else "—",
            if (data.monitor.detectorProcessStartedAt != null && data.active) MetricLevel.GOOD else MetricLevel.UNKNOWN,
        ),
        MetricSpec(
            stringResource(R.string.pg_metric_availability),
            if (m.longestOutageMs > 0) stringResource(R.string.pg_diag_longest, formats.duration(m.longestOutageMs)) else stringResource(R.string.pg_metric_24h),
            withUnit(m.availability24h?.let { percent(it) }, "%"),
            MetricThresholds.availability(m.availability24h),
        ),
        MetricSpec(
            stringResource(R.string.pg_metric_reconnects),
            stringResource(R.string.pg_metric_24h),
            withUnit(m.reconnects24h.toString(), stringResource(R.string.pg_unit_times)),
            if (data.active || m.reconnects24h > 0) MetricThresholds.reconnects(m.reconnects24h) else MetricLevel.UNKNOWN,
        ),
    )
    Column(modifier.padding(horizontal = Spacing.page)) {
        DiagSectionTitle(stringResource(R.string.pg_diag_metrics))
        rows.forEach { MetricRow(it) }
    }
}

@Composable
private fun MetricRow(spec: MetricSpec) {
    val colors = MaterialTheme.colorScheme
    val state = levelLabel(spec.level)
    DiagRow(Modifier.semantics(mergeDescendants = true) { contentDescription = "${spec.label} ${spec.value} $state" }) {
        Column(Modifier.weight(1f)) {
            Text(
                spec.label,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
                color = colors.onSurface,
            )
            if (spec.detail.isNotEmpty()) {
                Text(spec.detail, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp), color = colors.onSurfaceVariant)
            }
        }
        Text(spec.value, style = EeqNumerals.small, color = levelValueColor(spec.level), maxLines = 1)
        StatusDot(levelAccent(spec.level), size = 8.dp)
    }
}
