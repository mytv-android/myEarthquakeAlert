package com.github.mytv.myearthquakealert.service

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.toArgb
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.theme.EeqLightColorScheme
import com.github.mytv.myearthquakealert.ui.theme.LightStatusColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The state words of every surface outside Compose — the ongoing notification, the quick
 * settings tile and the widget — taken from the same `ui_state_*` strings as the overview
 * (ui/components/MonitorUi.kt `monitorTexts`), so each phase reads the same everywhere:
 * 正在监测 / 正在连接 / 重连中 / 备用通道 / 受限运行 / 已暂停 / 监测已关闭, short 监测中 / 连接中 /
 * 重连中 / 备用通道 / 受限 / 暂停至 HH:mm / 已关闭. Times are always HH:mm.
 */
internal object PhaseWords {

    /** The big title (overview, notification title, widget 3 × 2). */
    fun title(res: Resources, phase: MonitorPhase): String = res.getString(
        when (phase) {
            MonitorPhase.MONITORING -> R.string.ui_state_on
            MonitorPhase.CONNECTING -> R.string.ui_state_connecting
            MonitorPhase.RECONNECTING -> R.string.ui_state_retry
            MonitorPhase.DEGRADED -> R.string.ui_state_degraded
            MonitorPhase.LIMITED -> R.string.ui_state_limited
            MonitorPhase.PAUSED -> R.string.ui_state_paused_title
            MonitorPhase.OFF -> R.string.ui_state_off
        }
    )

    /** The short label (tile subtitle, widget 1 × 1 / 2 × 1 / 4 × 1). */
    fun short(res: Resources, phase: MonitorPhase, pauseUntil: Long, now: Long): String = when (phase) {
        MonitorPhase.MONITORING -> res.getString(R.string.ui_state_on_short)
        MonitorPhase.CONNECTING -> res.getString(R.string.ui_state_connecting_short)
        MonitorPhase.RECONNECTING -> res.getString(R.string.ui_state_retry_short)
        MonitorPhase.DEGRADED -> res.getString(R.string.ui_state_degraded)
        MonitorPhase.LIMITED -> res.getString(R.string.ui_state_limited_short)
        MonitorPhase.PAUSED -> if (pauseUntil > now) {
            res.getString(R.string.ui_state_paused_short, until(res, pauseUntil, now))
        } else {
            res.getString(R.string.ui_state_paused_short_plain)
        }
        MonitorPhase.OFF -> res.getString(R.string.ui_state_off_short)
    }

    /** "到 11:12 自动恢复" — the paused subtitle; "已暂停" alone once the end is unknown. */
    fun pausedSub(res: Resources, pauseUntil: Long, now: Long): String =
        if (pauseUntil > now) res.getString(R.string.ui_state_paused_until_sub, until(res, pauseUntil, now))
        else res.getString(R.string.ui_state_paused_short_plain)

    /** "缺少通知权限、悬浮窗权限" — the required requirements still missing, or the generic line. */
    fun limitedSub(res: Resources, missing: Set<DeliveryRequirement>): String {
        val required = missing.filter { it.required }.sortedBy { it.ordinal }
        return if (required.isEmpty()) {
            res.getString(R.string.ui_state_limited_sub_generic)
        } else {
            res.getString(R.string.ui_state_limited_sub, requirementList(res, required))
        }
    }

    fun requirementList(res: Resources, requirements: List<DeliveryRequirement>): String =
        requirements.joinToString(res.getString(R.string.ui_list_separator)) { requirementShort(res, it) }

    /** Same short names as the overview's requirementShort(). */
    fun requirementShort(res: Resources, requirement: DeliveryRequirement): String = res.getString(
        when (requirement) {
            DeliveryRequirement.NOTIFICATIONS -> R.string.ui_req_notifications_short
            DeliveryRequirement.OVERLAY -> R.string.ui_req_overlay_short
            DeliveryRequirement.FULL_SCREEN_INTENT -> R.string.ui_req_full_screen_short
            DeliveryRequirement.LOCATION -> R.string.ui_req_location_short
            DeliveryRequirement.BATTERY_OPTIMIZATION -> R.string.ui_req_battery_short
            DeliveryRequirement.DND_ACCESS -> R.string.ui_req_dnd_short
            DeliveryRequirement.AUTO_START -> R.string.ui_req_auto_start_short
        }
    )

    /** "11:12", "明天 08:00" or "11月9日 08:00" (as untilText() on the overview). */
    fun until(res: Resources, time: Long, now: Long): String {
        val clock = SimpleDateFormat("HH:mm", Locale.US).format(Date(time))
        val target = Calendar.getInstance().apply { timeInMillis = time }
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val sameYear = target.get(Calendar.YEAR) == today.get(Calendar.YEAR)
        val dayDiff = if (sameYear) target.get(Calendar.DAY_OF_YEAR) - today.get(Calendar.DAY_OF_YEAR) else Int.MAX_VALUE
        return when (dayDiff) {
            0 -> clock
            1 -> res.getString(R.string.ui_tomorrow_time, clock)
            else -> res.getString(R.string.ui_date_time, target.get(Calendar.MONTH) + 1, target.get(Calendar.DAY_OF_MONTH), clock)
        }
    }

    /** The phase icon of the status shape (StatusShape / PhaseArt), as a notification-sized drawable. */
    @DrawableRes
    fun icon(phase: MonitorPhase): Int = when (phase) {
        MonitorPhase.MONITORING -> R.drawable.ic_rds_sensors
        MonitorPhase.CONNECTING, MonitorPhase.RECONNECTING -> R.drawable.ic_rds_sync
        MonitorPhase.DEGRADED -> R.drawable.ic_rds_swap
        MonitorPhase.LIMITED -> R.drawable.ic_rds_warning
        MonitorPhase.PAUSED -> R.drawable.ic_svc_pause
        MonitorPhase.OFF -> R.drawable.ic_rds_power
    }

    /** The phase colour (StatusShape's container colour, light scheme) as an ARGB int. */
    fun color(phase: MonitorPhase): Int = when (phase) {
        MonitorPhase.MONITORING -> LightStatusColors.ok
        MonitorPhase.CONNECTING -> EeqLightColorScheme.primary
        MonitorPhase.RECONNECTING, MonitorPhase.DEGRADED, MonitorPhase.PAUSED -> LightStatusColors.warn
        MonitorPhase.LIMITED -> EeqLightColorScheme.error
        MonitorPhase.OFF -> EeqLightColorScheme.outline
    }.toArgb()
}
