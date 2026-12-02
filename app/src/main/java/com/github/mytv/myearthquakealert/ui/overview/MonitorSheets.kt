package com.github.mytv.myearthquakealert.ui.overview

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.ui.components.SheetActions
import com.github.mytv.myearthquakealert.ui.components.SheetHeader
import com.github.mytv.myearthquakealert.ui.components.SheetOption
import com.github.mytv.myearthquakealert.ui.components.durationText
import com.github.mytv.myearthquakealert.ui.components.formatClock
import com.github.mytv.myearthquakealert.ui.components.requirementDescription
import com.github.mytv.myearthquakealert.ui.components.requirementTitle
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.components.untilText
import com.github.mytv.myearthquakealert.ui.main.SheetNote
import com.github.mytv.myearthquakealert.ui.main.SheetOptions
import com.github.mytv.myearthquakealert.ui.main.ShellSheet
import com.github.mytv.myearthquakealert.ui.theme.status
import java.util.Calendar

/**
 * Requirements the preflight lists on this device (redesign SHEETS.preflight): full-screen
 * intents only exist on 34+, the location only matters with 自动 location, 自启动 only shows
 * on systems that restrict it, and 勿扰权限 lives in 声音与操作.
 */
internal fun preflightRequirements(missing: Set<DeliveryRequirement>, locationAuto: Boolean = true): List<DeliveryRequirement> =
    DeliveryRequirement.entries.filter { r ->
        when (r) {
            DeliveryRequirement.FULL_SCREEN_INTENT -> Build.VERSION.SDK_INT >= 34
            DeliveryRequirement.LOCATION -> locationAuto
            DeliveryRequirement.AUTO_START -> r in missing
            DeliveryRequirement.DND_ACCESS -> false
            else -> true
        }
    }

/**
 * 开启后台监测 (redesign SHEETS.preflight): every requirement that decides whether alerts
 * arrive in time, each with a check or its fix button, then 开机自动启动 and a warning that
 * says how many are still missing. Missing items never block switching on.
 * With [alreadyOn] it is the 送达检查 of a running service (完成, no 取消).
 */
@Composable
fun PreflightSheet(
    missing: Set<DeliveryRequirement>,
    bootStart: Boolean,
    onFix: (DeliveryRequirement) -> Unit,
    onBootStartChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    alreadyOn: Boolean = false,
    locationAuto: Boolean = true,
) {
    val rows = preflightRequirements(missing, locationAuto)
    ShellSheet(onDismiss) {
        SheetHeader(
            stringResource(if (alreadyOn) R.string.ui_preflight_title_fix else R.string.ui_preflight_title),
            description = stringResource(R.string.ui_preflight_desc),
        )
        Column(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { i, r ->
                if (i > 0) RowDivider()
                RequirementRow(requirementTitle(r), requirementDescription(r)) {
                    if (r in missing) {
                        FilledTonalButton(
                            onClick = hapticClick { onFix(r) },
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.height(36.dp).tvFocusHighlight(RoundedCornerShape(18.dp)),
                        ) {
                            Text(stringResource(fixLabel(r)), style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
                        }
                    } else {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.ui_preflight_ok),
                            tint = MaterialTheme.status.ok,
                        )
                    }
                }
            }
            RowDivider()
            val bootLabel = stringResource(R.string.boot_start)
            RequirementRow(bootLabel, stringResource(R.string.boot_start_on_direct)) {
                Switch(
                    checked = bootStart,
                    onCheckedChange = hapticClick(onBootStartChange),
                    modifier = Modifier.tvFocusHighlight(RoundedCornerShape(16.dp)).semantics { contentDescription = bootLabel },
                    thumbContent = if (bootStart) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
            }
        }
        val missingRequired = rows.count { it in missing && it.required }
        val missingTotal = rows.count { it in missing }
        when {
            missingRequired > 0 -> SheetNote(stringResource(R.string.ui_preflight_missing_required, missingTotal), warning = true)
            missingTotal > 0 -> SheetNote(stringResource(R.string.ui_preflight_missing_optional, missingTotal), warning = true)
        }
        SheetActions(
            primary = stringResource(if (alreadyOn) R.string.ui_done else R.string.ui_turn_on),
            onPrimary = onConfirm,
            secondary = if (alreadyOn) null else stringResource(R.string.cancel),
            onSecondary = if (alreadyOn) null else onDismiss,
        )
    }
}

/** One requirement in the preflight list (redesign .sheet .reqs .srow): 60 dp, flat. */
@Composable
private fun RequirementRow(title: String, subtitle: String, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

private fun fixLabel(r: DeliveryRequirement): Int = when (r) {
    DeliveryRequirement.LOCATION -> R.string.ui_fix_grant
    DeliveryRequirement.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) R.string.ui_fix_grant else R.string.ui_fix_enable
    DeliveryRequirement.OVERLAY, DeliveryRequirement.FULL_SCREEN_INTENT -> R.string.ui_fix_enable
    else -> R.string.ui_fix_settings
}

private enum class PauseOption { HOUR, MORNING, OFF }

/** Next 08:00 in the device time zone (today if it is still before eight). */
internal fun nextMorning(now: Long, hour: Int = 8): Long {
    val c = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_MONTH, 1)
    return c.timeInMillis
}

private fun isSameDay(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

/**
 * Pause sheet (redesign SHEETS.pause2): 暂停 1 小时 ("11:12 自动恢复") and 暂停到今天 / 明天
 * 08:00 ("21 小时 48 分后自动恢复"), named by the actual date. While [pausedUntil] is in the
 * future it is 调整暂停 with 立即恢复 as the second action.
 *
 * With [onTurnOff] it is the answer to switching the hero switch off (SHEETS.pause, 暂停或
 * 关闭后台监测？): a third option 完全关闭, and the confirm button follows the choice.
 */
@Composable
fun PauseSheet(
    now: Long,
    onPause: (untilEpochMillis: Long) -> Unit,
    onDismiss: () -> Unit,
    pausedUntil: Long = 0L,
    onResume: (() -> Unit)? = null,
    onTurnOff: (() -> Unit)? = null,
) {
    var option by rememberSaveable { mutableStateOf(PauseOption.HOUR) }
    val hourUntil = now + 60 * 60_000L
    val morningUntil = nextMorning(now)
    val paused = pausedUntil > now
    ShellSheet(onDismiss) {
        SheetHeader(
            stringResource(
                when {
                    onTurnOff != null -> R.string.ui_pause_title
                    paused -> R.string.rd_pause_adjust
                    else -> R.string.rd_pause_title
                },
            ),
            description = if (paused) stringResource(R.string.rd_pause_current, untilText(pausedUntil, now)) else stringResource(R.string.ui_pause_desc),
        )
        SheetOptions {
            SheetOption(
                selected = option == PauseOption.HOUR,
                title = stringResource(R.string.ui_pause_hour),
                description = stringResource(R.string.ui_pause_resume_at, formatClock(hourUntil)),
                onClick = { option = PauseOption.HOUR },
            )
            SheetOption(
                selected = option == PauseOption.MORNING,
                title = stringResource(if (isSameDay(morningUntil, now)) R.string.ui_pause_morning_today else R.string.ui_pause_morning_tomorrow),
                description = stringResource(R.string.ui_pause_resume_in, durationText(morningUntil - now)),
                onClick = { option = PauseOption.MORNING },
            )
            if (onTurnOff != null) {
                SheetOption(
                    selected = option == PauseOption.OFF,
                    title = stringResource(R.string.ui_pause_off),
                    description = stringResource(R.string.ui_pause_off_desc),
                    onClick = { option = PauseOption.OFF },
                )
            }
        }
        val resume = if (paused) onResume else null
        SheetActions(
            primary = stringResource(if (option == PauseOption.OFF && onTurnOff != null) R.string.ui_pause_confirm_off else R.string.ui_pause_confirm),
            onPrimary = {
                when (option) {
                    PauseOption.HOUR -> onPause(hourUntil)
                    PauseOption.MORNING -> onPause(morningUntil)
                    PauseOption.OFF -> onTurnOff?.invoke() ?: onPause(hourUntil)
                }
            },
            secondary = stringResource(if (resume != null) R.string.ui_resume_now else R.string.cancel),
            onSecondary = resume ?: onDismiss,
        )
    }
}
