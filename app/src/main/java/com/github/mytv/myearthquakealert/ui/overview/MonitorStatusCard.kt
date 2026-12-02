package com.github.mytv.myearthquakealert.ui.overview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.repository.UserSettings
import com.github.mytv.myearthquakealert.diagnostics.HealthMetrics
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.service.LinkState
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.service.MonitorState
import com.github.mytv.myearthquakealert.ui.components.StatusShape
import com.github.mytv.myearthquakealert.ui.components.ageText
import com.github.mytv.myearthquakealert.ui.components.monitorTexts
import com.github.mytv.myearthquakealert.ui.components.rememberNow
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.status

/** Phases in which the service is detecting (the hero switch is on). */
val MonitorPhase.running: Boolean get() = this != MonitorPhase.OFF && this != MonitorPhase.PAUSED

/** Card surface on the page background (redesign --surface): white in light, raised in dark. */
@Composable
internal fun cardSurface(): Color {
    val c = MaterialTheme.colorScheme
    return if (c.surface.luminance() > 0.5f) c.surfaceContainerLowest else c.surfaceContainerLow
}

/**
 * The monitoring status as the page header (redesign hero()): phase shape and the 后台持续
 * 监测 switch on one row, the state word as a 40 sp display title, one subtitle, then one
 * health row — dot + summary + › (opens 诊断) while running, a red row with 去授权 when
 * LIMITED, 立即恢复监测 when PAUSED, and the explanation when OFF. Only the shape carries the
 * phase colour; there is no tinted card.
 */
@Composable
fun MonitorHero(
    phase: MonitorPhase,
    state: MonitorState,
    settings: UserSettings,
    metrics: HealthMetrics,
    onSwitch: (on: Boolean) -> Unit,
    onResume: () -> Unit,
    onDiagnostics: () -> Unit,
    onFix: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = Spacing.page, end = Spacing.page, top = 6.dp, bottom = Spacing.section),
    shapeSize: Dp = 76.dp,
) {
    val now = rememberNow(5_000L)
    val texts = monitorTexts(phase, state, settings, now)
    val switchLabel = stringResource(R.string.ui_monitor_switch)
    val on = phase.running
    Column(modifier.fillMaxWidth().padding(contentPadding)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            StatusShape(phase, size = shapeSize)
            Switch(
                checked = on,
                onCheckedChange = hapticClick(onSwitch),
                modifier = Modifier.tvFocusHighlight(RoundedCornerShape(16.dp)).semantics { contentDescription = switchLabel },
                thumbContent = if (on) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                } else {
                    null
                },
            )
        }
        Text(
            texts.title,
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.01).em),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 22.dp, bottom = 6.dp),
        )
        Text(
            texts.subtitle,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 22.sp, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HealthRow(phase, state, metrics, now, onResume, onDiagnostics, onFix)
    }
}

/** The one line under the hero title (redesign healthRow()). */
@Composable
private fun HealthRow(
    phase: MonitorPhase,
    state: MonitorState,
    metrics: HealthMetrics,
    now: Long,
    onResume: () -> Unit,
    onDiagnostics: () -> Unit,
    onFix: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val rowModifier = Modifier.padding(top = 22.dp).fillMaxWidth()
    when (phase) {
        MonitorPhase.OFF -> Text(
            stringResource(R.string.ui_state_off_note),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 25.sp),
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 18.dp),
        )
        MonitorPhase.PAUSED -> Surface(
            onClick = hapticClick(onResume),
            shape = shape,
            color = cardSurface(),
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = rowModifier.tvFocusHighlight(shape),
        ) {
            Row(
                Modifier.heightIn(min = 52.dp).padding(start = 18.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.primary)
                Text(
                    stringResource(R.string.rd_resume_monitoring),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = colors.primary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        MonitorPhase.LIMITED -> Row(
            rowModifier
                .clip(shape)
                .background(cardSurface())
                .border(1.dp, colors.outlineVariant, shape)
                .heightIn(min = 52.dp)
                .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HealthDot(colors.error)
            Text(
                limitedHealthText(state.missing),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = hapticClick(onFix),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(36.dp).tvFocusHighlight(RoundedCornerShape(18.dp)),
            ) {
                Text(stringResource(R.string.ui_fix_grant), style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
            }
        }
        else -> Surface(
            onClick = hapticClick(onDiagnostics),
            shape = shape,
            color = cardSurface(),
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = rowModifier.tvFocusHighlight(shape),
        ) {
            Row(
                Modifier.heightIn(min = 52.dp).padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HealthDot(if (phase == MonitorPhase.MONITORING) MaterialTheme.status.ok else MaterialTheme.status.warn)
                Text(
                    runningHealthText(phase, state, metrics, now),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp, fontFeatureSettings = "tnum"),
                    color = if (phase == MonitorPhase.MONITORING) colors.onSurfaceVariant else colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.outline)
            }
        }
    }
}

/** 10 dp dot with a 4 dp halo of its own colour (redesign .hd). */
@Composable
private fun HealthDot(color: Color) {
    Box(Modifier.size(18.dp).clip(CircleShape).background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    }
}

/** "连接正常 · 15 秒前收到心跳", "四川地震局断开，其余 2 路仍在工作", … */
@Composable
private fun runningHealthText(phase: MonitorPhase, state: MonitorState, metrics: HealthMetrics, now: Long): String = when (phase) {
    MonitorPhase.CONNECTING -> stringResource(R.string.rd_health_connecting)
    MonitorPhase.RECONNECTING -> {
        val down = state.sources.filter { it.link != LinkState.CONNECTED && it.link != LinkState.POLLING }
        val up = state.sources.size - down.size
        if (down.isNotEmpty() && up > 0) {
            stringResource(R.string.rd_health_reconnect_partial, down.sortedBy { it.source.ordinal }.joinToString(stringResource(R.string.ui_list_separator)) { it.source.label }, up)
        } else {
            stringResource(R.string.rd_health_reconnect_all)
        }
    }
    MonitorPhase.DEGRADED -> {
        val failures = state.sources.maxOfOrNull { it.consecutiveFailures } ?: 0
        if (failures > 0) stringResource(R.string.rd_health_degraded, failures) else stringResource(R.string.rd_health_degraded_generic)
    }
    else -> {
        val lastFrame = state.sources.mapNotNull { it.lastFrameAt }.maxOrNull()
        val age = lastFrame?.let { now - it } ?: metrics.heartbeatAgeMs
        if (age != null) stringResource(R.string.rd_health_ok_heartbeat, ageText(age)) else stringResource(R.string.rd_health_ok)
    }
}

/** What the most important missing requirement costs ("锁屏时可能弹不出全屏预警"). */
@Composable
private fun limitedHealthText(missing: Set<DeliveryRequirement>): String {
    val first = missing.sortedWith(compareBy({ !it.required }, { it.ordinal })).firstOrNull()
    return stringResource(
        when (first) {
            DeliveryRequirement.NOTIFICATIONS -> R.string.rd_health_lim_notifications
            DeliveryRequirement.OVERLAY -> R.string.rd_health_lim_overlay
            DeliveryRequirement.FULL_SCREEN_INTENT -> R.string.rd_health_lim_full_screen
            DeliveryRequirement.LOCATION -> R.string.rd_health_lim_location
            DeliveryRequirement.BATTERY_OPTIMIZATION -> R.string.rd_health_lim_battery
            DeliveryRequirement.DND_ACCESS -> R.string.rd_health_lim_dnd
            DeliveryRequirement.AUTO_START -> R.string.rd_health_lim_auto_start
            null -> R.string.rd_health_lim_generic
        },
    )
}
