package com.github.mytv.myearthquakealert.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.service.BootStartRecord
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.service.LinkState
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.service.StartOrigin
import com.github.mytv.myearthquakealert.ui.components.effectivePhase
import com.github.mytv.myearthquakealert.ui.components.monitorTexts
import com.github.mytv.myearthquakealert.ui.settings.components.GroupHeading
import com.github.mytv.myearthquakealert.ui.settings.components.InfoNote
import com.github.mytv.myearthquakealert.ui.settings.components.MonitorCard
import com.github.mytv.myearthquakealert.ui.settings.components.NavSwitchRow
import com.github.mytv.myearthquakealert.ui.settings.components.NoteInset
import com.github.mytv.myearthquakealert.ui.settings.components.PageNote
import com.github.mytv.myearthquakealert.ui.settings.components.RowChevron
import com.github.mytv.myearthquakealert.ui.settings.components.RowFix
import com.github.mytv.myearthquakealert.ui.settings.components.RowIcon
import com.github.mytv.myearthquakealert.ui.settings.components.RowOk
import com.github.mytv.myearthquakealert.ui.settings.components.RowPill
import com.github.mytv.myearthquakealert.ui.settings.components.RowValue
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsPageScaffold
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.SwitchSettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.originIcon
import com.github.mytv.myearthquakealert.ui.settings.components.startHistory
import com.github.mytv.myearthquakealert.ui.theme.LightStatusColors
import com.github.mytv.myearthquakealert.ui.theme.Numerals
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.status
import com.github.mytv.myearthquakealert.util.AutoStartSettings
import java.util.Locale

/** Seconds from boot to the automatic start in this boot, from the service metrics or the record. */
@Composable
private fun rememberBootDelay(env: SettingsEnv): Long? {
    val context = LocalContext.current
    return remember(env.monitor.runningSince, env.metrics.bootStartDelaySec) {
        env.metrics.bootStartDelaySec ?: BootStartRecord.delaySecondsThisBoot(context)
    }
}

private fun manufacturerName(): String =
    Build.MANUFACTURER.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

/** Requirements listed under 送达检查, in the order of the start check. */
private fun deliveryItems(env: SettingsEnv): List<DeliveryRequirement> = buildList {
    add(DeliveryRequirement.NOTIFICATIONS)
    add(DeliveryRequirement.OVERLAY)
    if (Build.VERSION.SDK_INT >= 34) add(DeliveryRequirement.FULL_SCREEN_INTENT)
    add(DeliveryRequirement.BATTERY_OPTIMIZATION)
    if (env.settings.locationMode == LocationMode.AUTO) add(DeliveryRequirement.LOCATION)
    if (env.settings.alarmBypassDnd) add(DeliveryRequirement.DND_ACCESS)
}

/**
 * 设置 › 后台监测 (redesign VIEWS.monitor): the status card with its switch, 送达检查, 启动,
 * 暂停 (moved here from the settings root), 最近启动 and the way to 诊断.
 */
@Composable
internal fun MonitorPage(
    env: SettingsEnv,
    onBack: (() -> Unit)?,
    onOpenPage: (SettingsPage) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onShowDialog: (SettingsDialog) -> Unit,
) {
    val settings = env.settings
    val formats = env.formats
    val now = env.now
    val phase = effectivePhase(env.monitor, settings, now)
    val texts = monitorTexts(phase, env.monitor, settings, now)
    val bootDelay = rememberBootDelay(env)
    val restricted = remember { AutoStartSettings.isRestricted() }
    val starts = remember(env.log) { startHistory(env.log) }
    val delivery = deliveryItems(env)
    val pending = delivery.count { it in env.missing }
    val paused = env.pauseUntil > now

    SettingsPageScaffold(title = stringResource(R.string.pg_monitor_page), onBack = onBack) {
        item(key = "card") {
            MonitorCard(
                phase = phase,
                title = if (phase == MonitorPhase.PAUSED) formats.phaseTitle(phase, env.pauseUntil, now) else texts.title,
                subtitle = if (phase == MonitorPhase.PAUSED) stringResource(R.string.pg_sub_paused) else texts.subtitle,
                checked = settings.serviceEnabled,
                onCheckedChange = { env.onMonitorSwitch(it, onShowDialog) },
                pills = monitorPills(env, phase),
                note = stringResource(R.string.pg_monitor_off_note),
            )
        }
        item(key = "delivery") {
            SettingsGroup(
                title = stringResource(R.string.pg_group_delivery),
                headerTrailing = {
                    Text(
                        if (pending > 0) stringResource(R.string.pg_delivery_pending, pending) else stringResource(R.string.pg_delivery_all_ok),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                        color = if (pending > 0) MaterialTheme.colorScheme.error else MaterialTheme.status.ok,
                    )
                },
            ) {
                delivery.forEach { requirement ->
                    row {
                        SettingsRow(
                            title = formats.requirementLabel(requirement),
                            subtitle = formats.requirementDescription(requirement),
                            trailing = { RequirementStatus(requirement, requirement !in env.missing, env.actions::fix) },
                        )
                    }
                }
            }
        }
        item(key = "start") {
            SettingsGroup(stringResource(R.string.pg_group_start)) {
                row {
                    NavSwitchRow(
                        title = stringResource(R.string.boot_start),
                        subtitle = bootSubtitle(settings, bootDelay),
                        checked = settings.bootStart && settings.serviceEnabled,
                        onCheckedChange = { on -> env.actions.edit { updateBootStart(on) } },
                        onClick = { onOpenPage(SettingsPage.BOOT) },
                        switchEnabled = settings.serviceEnabled,
                    )
                }
                row {
                    SettingsRow(
                        title = stringResource(R.string.pg_direct_boot),
                        subtitle = stringResource(R.string.pg_direct_boot_desc),
                        trailing = { RowOk() },
                    )
                }
                row { AutoStartRow(env, restricted) }
            }
        }
        item(key = "pause") {
            SettingsGroup(stringResource(R.string.pg_pause)) {
                row {
                    SettingsRow(
                        title = stringResource(if (paused) R.string.pg_phase_paused else R.string.pg_pause),
                        subtitle = when {
                            !settings.serviceEnabled -> stringResource(R.string.boot_start_unavailable)
                            paused -> stringResource(
                                R.string.pg_pause_row_paused,
                                formats.clockWithDay(env.pauseUntil, now),
                                formats.duration(env.pauseUntil - now),
                            )
                            else -> stringResource(R.string.pg_pause_row_idle)
                        },
                        enabled = settings.serviceEnabled,
                        onClick = { onShowDialog(SettingsDialog.PAUSE) },
                        trailing = {
                            if (paused) {
                                RowFix(stringResource(R.string.pg_resume_now), env.actions::resume)
                            } else {
                                RowValue(stringResource(R.string.rs_pause_choose))
                            }
                        },
                    )
                }
            }
        }
        item(key = "starts") {
            SettingsGroup(stringResource(R.string.pg_group_recent_starts)) {
                if (starts.isEmpty()) {
                    row {
                        SettingsRow(
                            title = stringResource(R.string.pg_no_starts),
                            subtitle = stringResource(R.string.pg_no_starts_desc),
                            leading = { RowIcon(Icons.Filled.Schedule) },
                        )
                    }
                } else {
                    starts.forEach { record ->
                        row {
                            val time = formats.dayTime(record.time, now)
                            SettingsRow(
                                title = formats.originLabel(record.origin),
                                subtitle = if (record.detail.isNotBlank()) "$time · ${record.detail}" else time,
                                leading = { RowIcon(originIcon(record.origin)) },
                            )
                        }
                    }
                }
            }
        }
        item(key = "diagnostics") {
            SettingsGroup(null) {
                row {
                    SettingsRow(
                        title = stringResource(R.string.pg_open_diagnostics),
                        subtitle = stringResource(R.string.pg_open_diagnostics_desc),
                        onClick = onOpenDiagnostics,
                        trailing = { RowChevron() },
                    )
                }
            }
        }
        item(key = "note") { PageNote(stringResource(R.string.rs_monitor_note)) }
    }
}

/** 系统自启动权限: the vendor restriction with 去允许, or a check when there is none. */
@Composable
private fun AutoStartRow(env: SettingsEnv, restricted: Boolean) {
    SettingsRow(
        title = stringResource(R.string.pg_autostart_perm),
        subtitle = if (restricted) stringResource(R.string.rs_autostart_restricted, manufacturerName()) else stringResource(R.string.pg_autostart_ok),
        trailing = {
            if (restricted) {
                RowFix(stringResource(R.string.autostart_open)) { env.actions.fix(DeliveryRequirement.AUTO_START) }
            } else {
                RowOk()
            }
        },
    )
}

/** Text pills of the status card (redesign .pills): what is live right now in this phase. */
@Composable
private fun monitorPills(env: SettingsEnv, phase: MonitorPhase): List<String> {
    val formats = env.formats
    val metrics = env.metrics
    val now = env.now
    return when (phase) {
        MonitorPhase.OFF -> emptyList()
        MonitorPhase.MONITORING -> buildList {
            metrics.heartbeatAgeMs?.let { add(stringResource(R.string.pg_meta_heartbeat, formats.ago(now - it, now))) }
            metrics.latencyP50Ms?.let { add(stringResource(R.string.pg_meta_latency, formats.seconds(it))) }
            metrics.clockOffsetMs?.let { add(stringResource(R.string.pg_meta_clock, formats.signedSeconds(it))) }
        }
        MonitorPhase.PAUSED -> buildList {
            if (env.pauseUntil > now) add(stringResource(R.string.pg_meta_remaining, formats.duration(env.pauseUntil - now)))
            add(stringResource(R.string.pg_meta_resume_any))
        }
        MonitorPhase.CONNECTING, MonitorPhase.RECONNECTING ->
            listOf(env.settings.enabledSources.sortedBy { it.ordinal }.joinToString(" · ") { it.wsUrl.substringAfterLast('/') })
        MonitorPhase.DEGRADED -> {
            val polling = env.monitor.sources.filter { it.link == LinkState.POLLING }
            if (polling.isEmpty()) {
                emptyList()
            } else {
                listOf(stringResource(R.string.pg_meta_polling, polling.joinToString(stringResource(R.string.pg_list_separator)) { formats.sourceShortName(it.source) }))
            }
        }
        MonitorPhase.LIMITED -> {
            val count = env.missing.count { it.required }.coerceAtLeast(1)
            listOf(stringResource(R.string.pg_delivery_pending, count))
        }
    }
}

/** The five rows of 重启后 (design §3 开机自动启动). */
private enum class BootCase(val title: Int, val description: Int) {
    ON_ON(R.string.pg_boot_case_on_on, R.string.pg_boot_case_on_on_desc),
    ON_OFF(R.string.pg_boot_case_on_off, R.string.pg_boot_case_on_off_desc),
    PAUSED_ON(R.string.pg_boot_case_paused_on, R.string.pg_boot_case_paused_on_desc),
    PAUSED_OFF(R.string.pg_boot_case_paused_off, R.string.pg_boot_case_paused_off_desc),
    OFF(R.string.pg_boot_case_off, R.string.pg_boot_case_off_desc),
}

private fun bootCase(env: SettingsEnv): BootCase {
    val settings = env.settings
    val paused = env.pauseUntil > env.now
    return when {
        !settings.serviceEnabled -> BootCase.OFF
        paused && settings.bootStart -> BootCase.PAUSED_ON
        paused -> BootCase.PAUSED_OFF
        settings.bootStart -> BootCase.ON_ON
        else -> BootCase.ON_OFF
    }
}

/**
 * 设置 › 开机自动启动 (redesign VIEWS.boot): the switch, this boot, what the lock screen shows
 * after a reboot (drawn like the real notification), the five 重启后 cases with the current
 * one marked, and the system limits.
 */
@Composable
internal fun BootPage(env: SettingsEnv, onBack: (() -> Unit)?) {
    val settings = env.settings
    val formats = env.formats
    val bootDelay = rememberBootDelay(env)
    val restricted = remember { AutoStartSettings.isRestricted() }
    val case = bootCase(env)

    SettingsPageScaffold(
        title = stringResource(R.string.pg_boot_page),
        subtitle = stringResource(R.string.rs_boot_desc),
        onBack = onBack,
    ) {
        item(key = "switch") {
            SettingsGroup(null) {
                row {
                    SwitchSettingsRow(
                        title = stringResource(R.string.boot_start),
                        subtitle = bootSubtitle(settings, bootDelay),
                        checked = settings.bootStart && settings.serviceEnabled,
                        onCheckedChange = { on -> env.actions.edit { updateBootStart(on) } },
                        enabled = settings.serviceEnabled,
                    )
                }
                row {
                    val origin = env.monitor.startOrigin
                    val blocked = bootDelay == null && settings.serviceEnabled && settings.bootStart && restricted
                    SettingsRow(
                        title = stringResource(R.string.pg_boot_this_boot),
                        subtitle = when {
                            bootDelay != null -> stringResource(R.string.pg_boot_this_auto, bootDelay)
                            blocked -> stringResource(R.string.pg_boot_this_blocked)
                            env.monitor.runningSince != null && origin != null && origin != StartOrigin.BOOT ->
                                stringResource(R.string.pg_boot_this_running, formats.originLabel(origin))
                            else -> stringResource(R.string.pg_boot_this_none)
                        },
                        trailing = when {
                            blocked -> ({ RowFix(stringResource(R.string.autostart_open)) { env.actions.fix(DeliveryRequirement.AUTO_START) } })
                            bootDelay != null -> ({ RowOk() })
                            else -> null
                        },
                    )
                }
            }
        }
        item(key = "lock") {
            Column(Modifier.fillMaxWidth().padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)) {
                GroupHeading(stringResource(R.string.pg_lock_preview))
                LockScreenPreview(env, case, bootDelay)
            }
        }
        item(key = "cases") {
            SettingsGroup(stringResource(R.string.pg_group_reboot)) {
                BootCase.entries.forEach { entry ->
                    row {
                        val current = entry == case
                        SettingsRow(
                            title = stringResource(entry.title),
                            subtitle = stringResource(entry.description),
                            current = current,
                            trailing = if (current) {
                                { RowPill(stringResource(R.string.pg_current), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
        item(key = "limits") {
            SettingsGroup(stringResource(R.string.pg_group_system_limits)) {
                row {
                    SettingsRow(
                        title = stringResource(R.string.pg_autostart_perm),
                        subtitle = if (restricted) stringResource(R.string.autostart_hint) else stringResource(R.string.pg_autostart_ok),
                        trailing = {
                            if (restricted) {
                                RowFix(stringResource(R.string.autostart_open)) { env.actions.fix(DeliveryRequirement.AUTO_START) }
                            } else {
                                RowOk()
                            }
                        },
                    )
                }
                row {
                    val requirement = DeliveryRequirement.BATTERY_OPTIMIZATION
                    SettingsRow(
                        title = formats.requirementLabel(requirement),
                        subtitle = formats.requirementDescription(requirement),
                        trailing = { RequirementStatus(requirement, requirement !in env.missing, env.actions::fix) },
                    )
                }
            }
        }
        item(key = "watchdog") { InfoNote(stringResource(R.string.pg_watchdog_note), NoteInset, icon = Icons.Filled.HealthAndSafety) }
        item(key = "update") { InfoNote(stringResource(R.string.pg_update_resume_note), NoteInset, icon = Icons.Filled.SystemUpdate) }
    }
}

/** What the lock screen shows right after a reboot, before the first unlock (redesign .lockm). */
@Composable
private fun LockScreenPreview(env: SettingsEnv, case: BootCase, bootDelay: Long?) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF23364C), Color(0xFF0E1620), Color(0xFF0E1620))))
            .padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
        Text(
            env.formats.clock(env.now),
            color = Color.White,
            style = MaterialTheme.typography.displayMedium.copy(fontFamily = Numerals, fontSize = 58.sp, lineHeight = 58.sp, fontWeight = FontWeight.Light),
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            stringResource(R.string.pg_lock_preview_caption),
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            modifier = Modifier.padding(top = 4.dp),
        )
        val formats = env.formats
        when (case) {
            BootCase.OFF -> LockNone(stringResource(R.string.pg_lock_off))
            BootCase.ON_ON -> NotificationPreview(
                icon = Icons.Filled.Sensors,
                iconTint = LightStatusColors.ok,
                app = stringResource(R.string.pg_lock_app_monitor, stringResource(R.string.app_name)),
                title = if (bootDelay != null) stringResource(R.string.pg_lock_on_title, bootDelay) else stringResource(R.string.pg_lock_on_title_generic),
                body = stringResource(R.string.pg_lock_on_body, env.settings.enabledSources.size),
            )
            BootCase.PAUSED_ON -> NotificationPreview(
                icon = Icons.Filled.Pause,
                iconTint = LightStatusColors.warn,
                app = stringResource(R.string.pg_lock_app_monitor, stringResource(R.string.app_name)),
                title = stringResource(R.string.pg_lock_paused_title, formats.clockWithDay(env.pauseUntil, env.now)),
                body = stringResource(R.string.pg_lock_paused_body),
            )
            BootCase.ON_OFF, BootCase.PAUSED_OFF -> NotificationPreview(
                icon = Icons.Filled.Warning,
                iconTint = LightStatusColors.warn,
                app = stringResource(R.string.app_name),
                title = stringResource(R.string.boot_notice_title),
                body = stringResource(R.string.boot_notice_text),
                actions = listOf(
                    stringResource(R.string.boot_notice_start) to null,
                    stringResource(R.string.tab_settings) to Icons.Filled.Settings,
                ),
            )
        }
    }
}

/**
 * A notification as the system draws it on the lock screen (redesign .ntf): app line with the
 * small icon, title, text and action chips, on the translucent light card of a lock screen.
 */
@Composable
private fun NotificationPreview(
    icon: ImageVector,
    iconTint: Color,
    app: String,
    title: String,
    body: String,
    actions: List<Pair<String, ImageVector?>> = emptyList(),
) {
    val ink = Color(0xFF151A1F)
    val muted = Color(0xFF525C66)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.94f))
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
            Text(app, color = ink, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium))
        }
        Text(
            title,
            color = ink,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            body,
            color = muted,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
            modifier = Modifier.padding(top = 2.dp),
        )
        if (actions.isNotEmpty()) {
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                actions.forEach { (label, actionIcon) ->
                    Row(
                        Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFFE9EDF1))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (actionIcon != null) Icon(actionIcon, contentDescription = null, tint = Color(0xFF0F5FA6), modifier = Modifier.size(16.dp))
                        Text(label, color = Color(0xFF0F5FA6), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp))
                    }
                }
            }
        }
    }
}

/** 后台监测已关闭：nothing is posted after a reboot (redesign .lockm .none). */
@Composable
private fun LockNone(text: String) {
    val dash = Color.White.copy(alpha = 0.3f)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .drawBehind {
                drawRoundRect(
                    color = dash,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                    cornerRadius = CornerRadius(20.dp.toPx()),
                )
            }
            .padding(16.dp),
    ) {
        Text(
            text,
            color = Color(0xFFC5CDD5),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 20.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
