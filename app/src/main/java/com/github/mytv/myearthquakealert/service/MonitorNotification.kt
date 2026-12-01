package com.github.mytv.myearthquakealert.service

import android.app.Notification
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.navigation.Destination

/**
 * The ongoing monitoring notification (design 常驻通知): the title is the phase's state word
 * (正在监测 / 正在连接 / 重连中 / 备用通道 / 受限运行 / 已暂停 / 监测已关闭, as the overview), the
 * text says why or until when, the small icon and colour are the phase's, and the actions are
 * 暂停 1 小时 · 诊断 while running, 去授权 · 诊断 when limited, 恢复 · 诊断 when paused and 开启
 * when off. Uptime shows as a chronometer.
 *
 * Reposted only when its content changes (phase, connected sources, pause end …) and at
 * most once per [MIN_INTERVAL_MS]; link chatter never makes it flicker. Main thread only.
 */
internal class MonitorNotification(private val context: Context) {

    private data class Content(
        val phase: MonitorPhase,
        val title: String,
        val text: String,
        val since: Long?,
    )

    private val main = Handler(Looper.getMainLooper())
    private var posted: Content? = null
    /** What the last [build] call produced (it is handed to startForeground right after). */
    private var built: Content? = null
    private var pending: MonitorState? = null
    private var lastPostAt = 0L
    private val flush = Runnable { pending?.let { pending = null; post(it) } }

    /** The notification for [state], e.g. for startForeground. */
    fun build(state: MonitorState): Notification {
        val content = content(state)
        built = content
        return build(content)
    }

    /** Reposts the notification if [state] changes what it shows. */
    fun update(state: MonitorState) {
        val content = content(state)
        if (content == posted) return
        val wait = lastPostAt + MIN_INTERVAL_MS - SystemClock.elapsedRealtime()
        if (wait > 0 && content.phase == posted?.phase) {
            pending = state
            main.removeCallbacks(flush)
            main.postDelayed(flush, wait)
            return
        }
        post(state)
    }

    /**
     * The notification from the last [build] was just passed to startForeground. A (re)start
     * shows 正在连接 as a placeholder; when monitoring already runs in another phase ([state]),
     * the real phase is posted right away instead of waiting for its next change.
     */
    fun markPosted(state: MonitorState) {
        posted = built ?: content(state)
        built = null
        lastPostAt = SystemClock.elapsedRealtime()
        if (state.phase != MonitorPhase.OFF && content(state).phase != posted?.phase) post(state)
    }

    fun cancelPending() {
        main.removeCallbacks(flush)
        pending = null
        posted = null
    }

    private fun post(state: MonitorState) {
        val content = content(state)
        posted = content
        lastPostAt = SystemClock.elapsedRealtime()
        AppNotifications.notify(context, EewMonitorService.NOTIFICATION_ID, build(content))
    }

    private fun content(state: MonitorState): Content {
        val res = context.resources
        val phase = state.phase
        val sep = res.getString(R.string.ui_list_separator)
        val text = when (phase) {
            MonitorPhase.OFF -> res.getString(R.string.ui_state_off_sub)
            MonitorPhase.CONNECTING -> res.getString(R.string.svc_notif_connecting, state.sources.joinToString(sep) { it.source.label })
            MonitorPhase.MONITORING -> {
                val connected = state.sources.filter { it.link == LinkState.CONNECTED }.joinToString(sep) { it.source.label }
                val bootDelay = if (state.startOrigin == StartOrigin.BOOT) BootStartRecord.delaySecondsThisBoot(context) else null
                val base = res.getString(R.string.svc_notif_monitoring, connected)
                if (bootDelay != null) res.getString(R.string.svc_notif_boot, base, bootDelay) else base
            }
            MonitorPhase.RECONNECTING -> reconnectingText(state, sep)
            MonitorPhase.DEGRADED -> res.getString(R.string.rds_ntf_degraded)
            MonitorPhase.LIMITED -> limitedText(state.missing)
            MonitorPhase.PAUSED -> PhaseWords.pausedSub(res, state.pauseUntil, System.currentTimeMillis())
        }
        val since = if (phase == MonitorPhase.MONITORING || phase == MonitorPhase.DEGRADED) state.runningSince else null
        return Content(phase, PhaseWords.title(res, phase), text, since)
    }

    /** "四川地震局断开，第 2 次重连；其余 2 路仍在工作". */
    private fun reconnectingText(state: MonitorState, sep: String): String {
        val res = context.resources
        val down = state.sources.filter { it.link != LinkState.CONNECTED && it.link != LinkState.POLLING }
        val working = state.sources.size - down.size
        val attempt = state.sources.maxOfOrNull { it.reconnectAttempt } ?: 0
        val names = down.joinToString(sep) { it.source.label }
        return when {
            down.isEmpty() || attempt <= 0 -> res.getString(R.string.ui_state_retry_sub_generic)
            working > 0 -> res.getString(R.string.rds_ntf_retry, names, attempt, working)
            else -> res.getString(R.string.rds_ntf_retry_alone, names, attempt)
        }
    }

    /** "缺少全屏通知权限，锁屏时可能弹不出预警" — what the missing permission costs. */
    private fun limitedText(missing: Set<DeliveryRequirement>): String {
        val res = context.resources
        val required = missing.filter { it.required }.sortedBy { it.ordinal }
        val single = required.singleOrNull() ?: missing.singleOrNull()
        return when {
            required.size > 1 -> res.getString(R.string.svc_notif_limited, PhaseWords.requirementList(res, required))
            single == DeliveryRequirement.NOTIFICATIONS -> res.getString(R.string.rds_ntf_limited_notifications)
            single == DeliveryRequirement.OVERLAY -> res.getString(R.string.rds_ntf_limited_overlay)
            single == DeliveryRequirement.FULL_SCREEN_INTENT -> res.getString(R.string.rds_ntf_limited_full_screen)
            single != null -> res.getString(R.string.svc_notif_limited, PhaseWords.requirementShort(res, single))
            else -> res.getString(R.string.ui_state_limited_sub_generic)
        }
    }

    private fun build(content: Content): Notification {
        val builder = NotificationCompat.Builder(context, AppNotifications.CHANNEL_MONITOR)
            .setSmallIcon(PhaseWords.icon(content.phase))
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setColor(PhaseWords.color(content.phase))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(content.since != null)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(AppNotifications.openAppIntent(context, Destination.OVERVIEW))
        if (content.since != null) {
            builder.setWhen(content.since).setUsesChronometer(true)
        }
        if (content.text.length > SHORT_TEXT) builder.setStyle(NotificationCompat.BigTextStyle().bigText(content.text))
        when (content.phase) {
            // Off: the one way back is to switch monitoring on (诊断 has nothing to show).
            MonitorPhase.OFF -> {
                builder.addAction(
                    R.drawable.ic_rds_power, context.getString(R.string.rds_action_turn_on),
                    AppNotifications.startServiceIntent(context, REQUEST_START, StartOrigin.NOTIFICATION),
                )
                return builder.build()
            }
            MonitorPhase.PAUSED -> builder.addAction(
                R.drawable.ic_svc_play, context.getString(R.string.svc_action_resume),
                AppNotifications.serviceCommand(context, REQUEST_RESUME, EewMonitorService.commandIntent(context, EewMonitorService.ACTION_RESUME)),
            )
            // Pausing does not fix a missing permission: the action leads to 送达检查 instead.
            MonitorPhase.LIMITED -> builder.addAction(
                R.drawable.ic_rds_grant, context.getString(R.string.rds_action_grant),
                AppNotifications.openSettingsPage(context, AppNotifications.PAGE_MONITOR),
            )
            else -> builder.addAction(
                R.drawable.ic_svc_pause, context.getString(R.string.svc_action_pause_hour),
                AppNotifications.serviceCommand(
                    context, REQUEST_PAUSE,
                    EewMonitorService.commandIntent(context, EewMonitorService.ACTION_PAUSE)
                        .putExtra(EewMonitorService.EXTRA_PAUSE_DURATION, PAUSE_HOUR_MS),
                ),
            )
        }
        builder.addAction(
            R.drawable.ic_svc_diag, context.getString(R.string.svc_action_diagnostics),
            AppNotifications.openAppIntent(context, Destination.DIAGNOSTICS),
        )
        return builder.build()
    }

    companion object {
        private const val MIN_INTERVAL_MS = 2_000L
        private const val SHORT_TEXT = 40
        private const val REQUEST_PAUSE = 301
        private const val REQUEST_RESUME = 302
        private const val REQUEST_START = 303
        const val PAUSE_HOUR_MS = 3_600_000L
    }
}
