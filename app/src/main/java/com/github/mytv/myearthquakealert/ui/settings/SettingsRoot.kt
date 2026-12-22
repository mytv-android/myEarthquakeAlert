package com.github.mytv.myearthquakealert.ui.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.BuildConfig
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.AlertSound
import com.github.mytv.myearthquakealert.data.repository.UserSettings
import com.github.mytv.myearthquakealert.map.offline.OfflineMapStatus
import com.github.mytv.myearthquakealert.service.BootStartRecord
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.ui.about.AboutViewModel
import com.github.mytv.myearthquakealert.ui.about.displayVersion
import com.github.mytv.myearthquakealert.ui.adaptive.SessionLayout
import com.github.mytv.myearthquakealert.ui.components.effectivePhase
import com.github.mytv.myearthquakealert.ui.components.monitorTexts
import com.github.mytv.myearthquakealert.ui.main.LocalShellNavigator
import com.github.mytv.myearthquakealert.ui.settings.components.NavSwitchRow
import com.github.mytv.myearthquakealert.ui.settings.components.RowActionIcon
import com.github.mytv.myearthquakealert.ui.settings.components.RowChevron
import com.github.mytv.myearthquakealert.ui.settings.components.RowPill
import com.github.mytv.myearthquakealert.ui.settings.components.RowValue
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsPageScaffold
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.SwitchSettingsRow

/** Requirements the 开启后台监测 check lists; turning monitoring on asks first when one is missing. */
internal val StartCheckRequirements = listOf(
    DeliveryRequirement.NOTIFICATIONS,
    DeliveryRequirement.OVERLAY,
    DeliveryRequirement.FULL_SCREEN_INTENT,
    DeliveryRequirement.BATTERY_OPTIMIZATION,
    DeliveryRequirement.LOCATION,
)

/** 后台持续监测 switch: on asks the start check when something is missing; off offers pause first. */
internal fun SettingsEnv.onMonitorSwitch(on: Boolean, onShowDialog: (SettingsDialog) -> Unit) {
    when {
        !on -> onShowDialog(SettingsDialog.PAUSE_OR_OFF)
        settings.serviceEnabled && pauseUntil > now -> actions.resume()
        StartCheckRequirements.any { it in missing } -> onShowDialog(SettingsDialog.START_CHECK)
        else -> actions.startMonitoring()
    }
}

/**
 * 设置 root (redesign VIEWS.settings): 监测 · 预警 · 显示 · 位置 · 工具 · 关于. Rows are 68 dp,
 * one line of subtitle; the trailing element says what a tap does.
 */
@Composable
internal fun SettingsRoot(
    env: SettingsEnv,
    selected: SettingsPage?,
    onOpen: (SettingsPage) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onShowDialog: (SettingsDialog) -> Unit,
) {
    val navigator = LocalShellNavigator.current
    SettingsPageScaffold(title = stringResource(R.string.tab_settings), onBack = null) {
        item(key = "monitor") { MonitorGroup(env, selected, onOpen, onShowDialog) }
        item(key = "alerts") { AlertGroup(env.settings, selected, onOpen) }
        item(key = "display") { DisplayGroup(env, selected, onOpen, onShowDialog) }
        item(key = "location") {
            SettingsGroup(stringResource(R.string.pg_group_location)) {
                row {
                    SettingsRow(
                        title = stringResource(R.string.pg_location_source),
                        subtitle = locationSummary(env.settings, env.metrics),
                        onClick = { onOpen(SettingsPage.LOCATION) },
                        selected = selected == SettingsPage.LOCATION,
                        singleLine = true,
                        trailing = { RowChevron() },
                    )
                }
            }
        }
        item(key = "harness") {
            SettingsGroup(stringResource(R.string.harness_settings_title)) {
                row {
                    SettingsRow(
                        title = stringResource(R.string.harness_settings_title),
                        subtitle = stringResource(R.string.harness_settings_summary),
                        onClick = navigator.openHarness,
                        singleLine = true,
                        trailing = { RowChevron() },
                    )
                }
            }
        }
        item(key = "tools") { ToolsGroup(env, onOpenDiagnostics) }
        item(key = "about") { AboutGroup(env, selected, onOpen) }
    }
}

@Composable
private fun MonitorGroup(env: SettingsEnv, selected: SettingsPage?, onOpen: (SettingsPage) -> Unit, onShowDialog: (SettingsDialog) -> Unit) {
    val settings = env.settings
    val context = LocalContext.current
    val phase = effectivePhase(env.monitor, settings, env.now)
    val texts = monitorTexts(phase, env.monitor, settings, env.now)
    val bootDelay = remember(env.monitor.runningSince, env.metrics.bootStartDelaySec) {
        env.metrics.bootStartDelaySec ?: BootStartRecord.delaySecondsThisBoot(context)
    }
    SettingsGroup(stringResource(R.string.pg_group_monitor)) {
        row {
            NavSwitchRow(
                title = stringResource(R.string.pg_monitor),
                subtitle = stringResource(R.string.rs_root_monitor_sub, texts.short, settings.enabledSources.size),
                checked = settings.serviceEnabled,
                onCheckedChange = { env.onMonitorSwitch(it, onShowDialog) },
                onClick = { onOpen(SettingsPage.MONITOR) },
                selected = selected == SettingsPage.MONITOR,
                singleLine = true,
            )
        }
        row {
            NavSwitchRow(
                title = stringResource(R.string.boot_start),
                subtitle = bootSubtitle(settings, bootDelay),
                checked = settings.bootStart && settings.serviceEnabled,
                onCheckedChange = { on -> env.actions.edit { updateBootStart(on) } },
                onClick = { onOpen(SettingsPage.BOOT) },
                selected = selected == SettingsPage.BOOT,
                switchEnabled = settings.serviceEnabled,
                singleLine = true,
            )
        }
        row {
            SettingsRow(
                title = stringResource(R.string.pg_sources),
                subtitle = env.formats.sourcesSummary(settings.enabledSources),
                onClick = { onOpen(SettingsPage.SOURCES) },
                selected = selected == SettingsPage.SOURCES,
                singleLine = true,
                trailing = { RowChevron() },
            )
        }
    }
}

/** "≥ 3 度提醒 · ≥ 5 度全屏" (redesign remindLbl). */
@Composable
internal fun thresholdsSummary(settings: UserSettings): String {
    val remind = if (settings.actionMinIntensity <= 0) {
        stringResource(R.string.rs_thr_remind_any)
    } else {
        stringResource(R.string.rs_thr_remind_min, settings.actionMinIntensity)
    }
    return stringResource(R.string.rs_thr_summary, remind, settings.intenseThreshold)
}

/** "预置警报音 · 语音播报 · 越过勿扰". */
@Composable
internal fun soundSummary(settings: UserSettings): String = buildList {
    add(stringResource(if (settings.alertSound == AlertSound.SYSTEM) R.string.pg_alert_sound_system else R.string.pg_alert_sound_preset))
    if (settings.ttsEnabled) add(stringResource(R.string.pg_tts))
    if (settings.alarmBypassDnd) add(stringResource(R.string.rs_sound_dnd))
}.joinToString(" · ")

@Composable
private fun AlertGroup(settings: UserSettings, selected: SettingsPage?, onOpen: (SettingsPage) -> Unit) {
    SettingsGroup(stringResource(R.string.pg_group_alerts)) {
        row {
            SettingsRow(
                title = stringResource(R.string.rs_thresholds),
                subtitle = thresholdsSummary(settings),
                onClick = { onOpen(SettingsPage.THRESHOLDS) },
                selected = selected == SettingsPage.THRESHOLDS,
                singleLine = true,
                trailing = { RowChevron() },
            )
        }
        row {
            SettingsRow(
                title = stringResource(R.string.pg_group_sound),
                subtitle = soundSummary(settings),
                onClick = { onOpen(SettingsPage.SOUND) },
                selected = selected == SettingsPage.SOUND,
                singleLine = true,
                trailing = { RowChevron() },
            )
        }
    }
}

@Composable
private fun DisplayGroup(env: SettingsEnv, selected: SettingsPage?, onOpen: (SettingsPage) -> Unit, onShowDialog: (SettingsDialog) -> Unit) {
    val settings = env.settings
    val session by SessionLayout.override.collectAsStateWithLifecycle()
    val offline = rememberOfflineMapState()
    SettingsGroup(stringResource(R.string.pg_group_display)) {
        row {
            SettingsRow(
                title = stringResource(R.string.pg_theme),
                onClick = { onShowDialog(SettingsDialog.THEME) },
                trailing = { RowValue(themeLabel(settings.themeMode)) },
            )
        }
        row {
            SwitchSettingsRow(
                title = stringResource(R.string.pg_touch_feedback),
                subtitle = stringResource(R.string.pg_touch_feedback_desc),
                checked = settings.touchFeedbackEnabled,
                onCheckedChange = { on -> env.actions.edit { updateTouchFeedbackEnabled(on) } },
            )
        }
        row {
            SettingsRow(
                title = stringResource(R.string.pg_layout),
                subtitle = layoutSummary(settings, env.layout, session),
                onClick = { onOpen(SettingsPage.LAYOUT) },
                selected = selected == SettingsPage.LAYOUT,
                singleLine = true,
                trailing = { RowChevron() },
            )
        }
        row {
            SettingsRow(
                title = stringResource(R.string.rs_mapset),
                subtitle = mapSettingsSummary(env, offline.status),
                onClick = { onOpen(SettingsPage.MAPSET) },
                selected = selected == SettingsPage.MAPSET,
                singleLine = true,
                trailing = { RowChevron() },
            )
        }
    }
}

/** "高德标准 · 已缓存 7.6 MB" (redesign 地图与离线地图 row). */
@Composable
private fun mapSettingsSummary(env: SettingsEnv, status: OfflineMapStatus?): String {
    val context = LocalContext.current
    val offline = when (status) {
        null -> null
        OfflineMapStatus.Unsupported -> stringResource(R.string.rs_map_sum_osm)
        is OfflineMapStatus.Running -> stringResource(R.string.rs_map_sum_running)
        OfflineMapStatus.Waiting -> stringResource(R.string.rs_map_sum_waiting)
        is OfflineMapStatus.Cached -> stringResource(R.string.rs_map_sum_cached, Formatter.formatShortFileSize(context, status.area.bytes))
        is OfflineMapStatus.NotCached -> stringResource(R.string.rs_map_sum_none)
    }
    val style = mapStyleLabel(env.settings.mapStyle)
    return if (offline != null) "$style · $offline" else style
}

@Composable
private fun ToolsGroup(env: SettingsEnv, onOpenDiagnostics: () -> Unit) {
    val navigator = LocalShellNavigator.current
    val phase = effectivePhase(env.monitor, env.settings, env.now)
    val texts = monitorTexts(phase, env.monitor, env.settings, env.now)
    SettingsGroup(stringResource(R.string.pg_group_tools)) {
        row {
            SettingsRow(
                title = stringResource(R.string.pg_drill_title),
                subtitle = stringResource(R.string.pg_drill_summary),
                onClick = navigator.openDrill,
                singleLine = true,
                trailing = { RowActionIcon(Icons.Filled.PlayArrow) },
            )
        }
        row {
            SettingsRow(
                title = stringResource(R.string.pg_diagnostics),
                subtitle = if (phase == MonitorPhase.MONITORING) stringResource(R.string.pg_diag_ok) else texts.title,
                onClick = onOpenDiagnostics,
                singleLine = true,
                trailing = { RowChevron() },
            )
        }
        row {
            SettingsRow(
                title = stringResource(R.string.pg_export),
                subtitle = stringResource(R.string.pg_export_desc),
                onClick = env.actions::exportDiagnostics,
                singleLine = true,
                trailing = { RowActionIcon(Icons.Filled.IosShare) },
            )
        }
    }
}

@Composable
private fun AboutGroup(env: SettingsEnv, selected: SettingsPage?, onOpen: (SettingsPage) -> Unit) {
    val state by env.updateViewModel.updateState.collectAsStateWithLifecycle()
    val known by env.updateViewModel.knownUpdate.collectAsStateWithLifecycle()
    val newVersion = (state as? AboutViewModel.UpdateState.Available)?.updateInfo?.let { displayVersion(it.versionName, it.versionCode) }
        ?: known?.let { displayVersion(it.versionName, it.versionCode) }
    val currentVersion = displayVersion(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())
    SettingsGroup(stringResource(R.string.pg_group_about)) {
        row {
            SettingsRow(
                title = stringResource(R.string.pg_about_update),
                subtitle = if (newVersion != null) {
                    stringResource(R.string.pg_about_version_new, currentVersion, newVersion)
                } else {
                    stringResource(R.string.rs_about_version_latest, currentVersion)
                },
                onClick = { onOpen(SettingsPage.UPDATE) },
                selected = selected == SettingsPage.UPDATE,
                singleLine = true,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (newVersion != null) {
                            RowPill(stringResource(R.string.pg_update_badge), MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)
                        }
                        RowChevron()
                    }
                },
            )
        }
        row {
            SettingsRow(
                title = stringResource(R.string.pg_about_licenses_sources),
                subtitle = stringResource(R.string.pg_about_licenses_desc),
                onClick = { onOpen(SettingsPage.ABOUT) },
                selected = selected == SettingsPage.ABOUT,
                singleLine = true,
                trailing = { RowChevron() },
            )
        }
    }
}
