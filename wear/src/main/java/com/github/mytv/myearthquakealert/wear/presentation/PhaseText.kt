package com.github.mytv.myearthquakealert.wear.presentation

import android.content.Context
import android.text.format.DateUtils
import com.github.mytv.myearthquakealert.wear.R
import com.github.mytv.myearthquakealert.wear.data.StandaloneLink
import com.github.mytv.myearthquakealert.wear.data.StandaloneState
import com.github.mytv.myearthquakealert.wear.data.WatchPhase
import com.github.mytv.myearthquakealert.wear.data.WireQuake
import com.github.mytv.myearthquakealert.wear.data.WireStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The state word table of the watch (design 状态词表), shared by the app, the tile and the
 * complications. The seven phone phases use the phone's words; the three watch-only phases
 * sit next to them:
 *
 * | phase        | title      | short       | sub (example)          |
 * |--------------|------------|-------------|------------------------|
 * | MONITORING   | 正在监测   | 监测中      | 3 路数据源 · 手机已连接 |
 * | CONNECTING   | 正在连接   | 连接中      | 手机正在连接数据源      |
 * | RECONNECTING | 重连中     | 重连中      | 数据源断开，正在重连    |
 * | DEGRADED     | 备用通道   | 备用通道    | 实时通道断开，HTTP 查询中 |
 * | LIMITED      | 受限运行   | 受限        | 手机缺少必要权限        |
 * | PAUSED       | 已暂停     | 暂停至 HH:mm | 点「恢复」立即恢复监测  |
 * | OFF          | 监测已关闭 | 已关闭      | 手机端监测已关闭        |
 * | DISCONNECTED | 手机未连接 | 未连接      | 预警由手机转发          |
 * | STANDALONE   | 独立监测   | 独立        | 手表直连中国地震台网    |
 * | WAITING      | 等待同步   | 同步中      | 正在等待手机同步        |
 *
 * Shapes and colours of the same table are in ui/theme (WatchShapes.forPhase, StatusTones).
 */
object PhaseText {

    /** The big state (status screen). */
    fun title(context: Context, phase: WatchPhase): String = context.getString(
        when (phase) {
            WatchPhase.MONITORING -> R.string.title_monitoring
            WatchPhase.CONNECTING -> R.string.title_connecting
            WatchPhase.RECONNECTING -> R.string.title_reconnecting
            WatchPhase.DEGRADED -> R.string.title_degraded
            WatchPhase.LIMITED -> R.string.title_limited
            WatchPhase.PAUSED -> R.string.title_paused
            WatchPhase.OFF -> R.string.title_off
            WatchPhase.DISCONNECTED -> R.string.title_disconnected
            WatchPhase.STANDALONE -> R.string.title_standalone
            WatchPhase.WAITING -> R.string.title_waiting
        }
    )

    /** The short state (tile): 监测中 / 连接中 / 重连中 / 备用通道 / 受限 / 暂停至 HH:mm / 已关闭 / 未连接 / 独立 / 同步中. */
    fun short(context: Context, phase: WatchPhase, status: WireStatus?): String = when (phase) {
        WatchPhase.PAUSED -> {
            val until = status?.pauseUntil ?: 0L
            if (until > 0L) context.getString(R.string.phase_paused_until, time(until)) else context.getString(R.string.tiny_paused)
        }
        else -> tiny(context, phase)
    }

    /** A complication-sized state: the short label, with 已暂停 for a pause (no room for the time). */
    fun tiny(context: Context, phase: WatchPhase): String = context.getString(
        when (phase) {
            WatchPhase.MONITORING -> R.string.phase_monitoring
            WatchPhase.CONNECTING -> R.string.phase_connecting
            WatchPhase.RECONNECTING -> R.string.phase_reconnecting
            WatchPhase.DEGRADED -> R.string.phase_degraded
            WatchPhase.LIMITED -> R.string.phase_limited
            WatchPhase.PAUSED -> R.string.tiny_paused
            WatchPhase.OFF -> R.string.phase_off
            WatchPhase.DISCONNECTED -> R.string.phase_disconnected
            WatchPhase.STANDALONE -> R.string.phase_standalone
            WatchPhase.WAITING -> R.string.phase_waiting
        }
    )

    /** The line under the state (design: 3 路数据源 · 手机已连接). */
    fun sub(context: Context, phase: WatchPhase, status: WireStatus?, standalone: StandaloneState): String = when (phase) {
        WatchPhase.MONITORING -> context.getString(R.string.sub_monitoring, status?.connectedCount ?: 0)
        WatchPhase.CONNECTING -> context.getString(R.string.sub_connecting)
        WatchPhase.RECONNECTING -> context.getString(R.string.sub_reconnecting)
        WatchPhase.DEGRADED -> context.getString(R.string.sub_degraded)
        WatchPhase.LIMITED -> context.getString(R.string.sub_limited)
        WatchPhase.PAUSED -> context.getString(R.string.sub_paused)
        WatchPhase.OFF -> context.getString(R.string.sub_off)
        WatchPhase.DISCONNECTED -> when {
            standalone.running && standalone.link != StandaloneLink.IDLE -> context.getString(R.string.sub_standalone_connecting, standalone.source.label)
            standalone.enabled -> context.getString(R.string.sub_disconnected_standalone)
            else -> context.getString(R.string.sub_disconnected)
        }
        WatchPhase.STANDALONE -> if (standalone.hasLocation) {
            context.getString(R.string.sub_standalone, standalone.source.label)
        } else {
            context.getString(R.string.sub_standalone_no_location, standalone.source.label)
        }
        WatchPhase.WAITING -> context.getString(R.string.sub_waiting)
    }

    /** The icon inside the phase shape (same glyphs as the phone's StatusShape). */
    fun icon(phase: WatchPhase): Int = when (phase) {
        WatchPhase.MONITORING -> R.drawable.ic_sensors
        WatchPhase.STANDALONE -> R.drawable.ic_watch
        WatchPhase.CONNECTING, WatchPhase.RECONNECTING, WatchPhase.WAITING -> R.drawable.ic_sync
        WatchPhase.DEGRADED -> R.drawable.ic_swap_horiz
        WatchPhase.LIMITED -> R.drawable.ic_warning
        WatchPhase.PAUSED -> R.drawable.ic_pause
        WatchPhase.OFF -> R.drawable.ic_power
        WatchPhase.DISCONNECTED -> R.drawable.ic_phone_off
    }

    /**
     * Whether the shape shows [icon]: CONNECTING is the bare loading morph, as on the phone
     * (the other loading phases keep their sync icon).
     */
    fun showsIcon(phase: WatchPhase): Boolean = phase != WatchPhase.CONNECTING

    /** 「芦山 M6.0」: the place shortened to fit a chip. */
    fun quakeChip(quake: WireQuake): String = "${shortPlace(quake.place)} M${magnitude(quake.magnitude)}"

    /**
     * The most specific part of a Chinese place name (四川雅安市芦山县 → 芦山), else the place
     * cut to [max] characters.
     */
    fun shortPlace(place: String, max: Int = 6): String {
        val trimmed = place.trim()
        val county = Regex("([^省市区州盟]{2,4})[县区市旗]$").find(trimmed)?.groupValues?.get(1)
        val candidate = county?.takeIf { trimmed.length > it.length + 1 } ?: trimmed
        return if (candidate.length <= max) candidate else candidate.take(max - 1) + "…"
    }

    fun magnitude(m: Double): String = String.format(Locale.ROOT, "%.1f", m)

    fun distance(context: Context, km: Double): String = context.getString(R.string.distance_km, km.roundToInt())

    /** Clock time, always HH:mm (design: 时间统一 HH:mm). */
    fun time(epochMs: Long): String =
        if (epochMs <= 0L) "--:--" else SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(epochMs))

    /** 「3 分钟前」 / 「昨天」 style time of a quake. */
    fun ago(quake: WireQuake, now: Long): CharSequence {
        val at = if (quake.originTime > 0) quake.originTime else quake.receivedAt
        if (at <= 0L) return ""
        return DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
    }
}
