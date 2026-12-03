@file:OptIn(ExperimentalComposeUiApi::class)

package com.github.mytv.myearthquakealert.ui.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.service.AlertData
import com.github.mytv.myearthquakealert.ui.adaptive.Posture
import com.github.mytv.myearthquakealert.ui.adaptive.ResolvedLayout
import com.github.mytv.myearthquakealert.ui.adaptive.requestFocusSettled
import com.github.mytv.myearthquakealert.ui.components.IntensityBadge
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.map.EewMapStyle
import com.github.mytv.myearthquakealert.ui.settings.components.rememberFormats
import kotlin.math.min

/** Callbacks and state shared by every full-screen arrangement. */
internal class AlertActions(
    val muted: Boolean,
    /** 返回键关闭预警: decides the TV hint (按 OK 或返回键关闭 / 按 OK 关闭). */
    val allowBack: Boolean,
    val onSafe: () -> Unit,
    val onMute: () -> Unit,
    val onClose: () -> Unit,
    val onDetails: () -> Unit,
    /** Set on TV and keyboard devices: 我已安全 (on TV the whole countdown side) takes the initial focus. */
    val focus: FocusRequester?,
)

private enum class FullScreenArrangement { SUMMARY, TV, TABLETOP, HINGE, WIDE, PHONE }

/** Size of 我已安全 and the secondary buttons (prototype `.a-safe`, `.a-row button`). */
private val SafeHeight = 58.dp
private val RowHeight = 52.dp

/** Readable white text over the map (tabletop posture). */
private val MapTextShadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 2f), blurRadius = 10f)

/**
 * Full-screen alert (STRONG tier, lock screen, AlertActivity and wide overlay windows),
 * fixed dark palette (redesign 预警). One large condensed countdown, local intensity and
 * distance side by side, 我已安全 as the single primary action. Arrangement follows the
 * device: phone portrait (KINDS.alert), landscape / tablet (KINDS.wide), a vertical hinge
 * in book posture or on a dual screen (KINDS.foldbook / dual: map | countdown at the hinge),
 * tabletop (KINDS.foldtable: red header strip, map and countdown above the hinge, 72dp
 * buttons below) and TV (KINDS.tvstrong: OK closes). Sixty seconds after the S wave
 * arrived it turns into the summary (KINDS.alertsum).
 */
@Composable
internal fun AlertFullScreen(
    alert: AlertData,
    timeline: AlertTimeline,
    muted: Boolean,
    layout: ResolvedLayout,
    mapStyle: EewMapStyle,
    intenseThreshold: Int,
    tabletopSplit: Boolean,
    onSafe: () -> Unit,
    onMute: () -> Unit,
    onClose: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
    allowBackDismiss: Boolean = true,
) {
    val wantsFocus = layout.isTelevision || !layout.isTouch
    val focus = remember { FocusRequester() }
    val actions = AlertActions(muted, allowBackDismiss, onSafe, onMute, onClose, onDetails, if (wantsFocus) focus else null)
    val title = stringResource(R.string.pg_alert_card_title)
    var userInteracted by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(AlertColors.Deep)
            .onPreviewKeyEvent {
                userInteracted = true
                false
            }
            .semantics { paneTitle = title },
    ) {
        val arrangement = when {
            timeline.summaryDue -> FullScreenArrangement.SUMMARY
            layout.isTelevision -> FullScreenArrangement.TV
            layout.posture == Posture.TABLETOP && tabletopSplit && !layout.hingeIsVertical -> FullScreenArrangement.TABLETOP
            layout.hingeBounds != null && layout.hingeIsVertical -> FullScreenArrangement.HINGE
            maxWidth > maxHeight -> FullScreenArrangement.WIDE
            else -> FullScreenArrangement.PHONE
        }
        when (arrangement) {
            FullScreenArrangement.SUMMARY -> AlertSummary(alert, timeline, actions, layout.isTelevision)
            FullScreenArrangement.TV -> TvAlert(alert, timeline, actions, mapStyle, intenseThreshold)
            FullScreenArrangement.TABLETOP -> TabletopAlert(alert, timeline, actions, mapStyle, intenseThreshold, layout)
            FullScreenArrangement.HINGE -> HingeAlert(alert, timeline, actions, mapStyle, intenseThreshold, layout)
            FullScreenArrangement.WIDE -> WideAlert(alert, timeline, actions, mapStyle, intenseThreshold)
            FullScreenArrangement.PHONE -> PhoneAlert(alert, timeline, actions, mapStyle, intenseThreshold)
        }
        if (wantsFocus) {
            LaunchedEffect(arrangement) {
                // Every arrangement attaches the requester (我已安全, or the TV countdown side).
                // Retry while the remote is idle; never pull focus back after the user navigates.
                userInteracted = false
                focus.requestFocusSettled(isFocused = { userInteracted })
            }
        }
    }
}

// ---------------------------------------------------------------- shared pieces

/** 我已安全 (58dp, full width) over 静音 · 关闭 in equal halves (prototype `.al-acts`). */
@Composable
private fun AlertActionStack(actions: AlertActions, modifier: Modifier = Modifier, scale: Float = 1f) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp * scale)) {
        SafeButton(
            onClick = actions.onSafe,
            modifier = Modifier.fillMaxWidth(),
            height = SafeHeight * scale,
            fontSize = 17.sp * scale,
            focusRequester = actions.focus,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp * scale)) {
            MuteAlertButton(
                muted = actions.muted,
                onClick = actions.onMute,
                modifier = Modifier.weight(1f),
                height = RowHeight * scale,
                fontSize = 15.sp * scale,
            )
            SoftAlertButton(
                label = stringResource(R.string.pg_alert_close),
                onClick = actions.onClose,
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.Close,
                height = RowHeight * scale,
                fontSize = 15.sp * scale,
            )
        }
    }
}

/**
 * Ring size for a column that also holds the head, facts and actions: the frame size when
 * it fits, smaller (down to 156dp) when it does not. [fixed] is everything else in the
 * column at font scale 1; [textShare] the part of it that grows with the font scale.
 */
@Composable
private fun ringFor(available: Dp, fixed: Dp, textShare: Dp, max: Dp): Dp {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    return (available - fixed - textShare * (fontScale - 1f)).coerceIn(156.dp, max)
}

// ---------------------------------------------------------------- phone portrait

/**
 * KINDS.alert: head, place and parameters, the ring centered, intensity | distance, the
 * map in whatever height is left, and the actions in the thumb zone.
 */
@Composable
private fun PhoneAlert(
    alert: AlertData,
    timeline: AlertTimeline,
    actions: AlertActions,
    mapStyle: EewMapStyle,
    intenseThreshold: Int,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Prototype .al: padding 6 + 16; head 40 + 12 + 31 + 2 + 20; ring margin 18;
        // facts 18 + 12 + 17 + 6 + 46; actions 14 + 58 + 10 + 52.
        val fixed = 22.dp + 105.dp + 18.dp + 99.dp + 134.dp
        val ringMax = if (maxHeight >= 1000.dp && maxWidth >= 480.dp) 280.dp else 228.dp
        val ring = ringFor(maxHeight, fixed, textShare = 90.dp, max = ringMax)
        val showMap = maxHeight - fixed - ring >= 16.dp + 72.dp
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 16.dp),
        ) {
            AlertTop(alert)
            AlertPlace(alert)
            CountdownRing(
                timeline,
                ring,
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 18.dp),
            )
            AlertFacts(alert, Modifier.padding(top = 18.dp))
            if (showMap) {
                AlertMap(
                    alert = alert,
                    timeline = timeline,
                    style = mapStyle,
                    intenseThreshold = intenseThreshold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 16.dp),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            AlertActionStack(actions, Modifier.padding(top = 14.dp))
        }
    }
}

// ---------------------------------------------------------------- landscape / tablet

/**
 * KINDS.wide: head, facts and map on the left; ring and actions on the right. The frame is
 * the TV split zoomed 1.3× on a tablet, so sizes scale with the window (0.9 – 1.3).
 */
@Composable
private fun WideAlert(
    alert: AlertData,
    timeline: AlertTimeline,
    actions: AlertActions,
    mapStyle: EewMapStyle,
    intenseThreshold: Int,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val s = min(maxWidth / 1009.dp, maxHeight / 620.dp).coerceIn(0.9f, 1.3f)
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = 40.dp * s, end = 40.dp * s, top = 20.dp * s, bottom = 24.dp * s),
            horizontalArrangement = Arrangement.spacedBy(40.dp * s),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                AlertTop(alert, scale = s)
                AlertPlace(alert, scale = s)
                AlertFacts(alert, Modifier.padding(top = 18.dp * s), scale = s)
                AlertMap(
                    alert = alert,
                    timeline = timeline,
                    style = mapStyle,
                    intenseThreshold = intenseThreshold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 20.dp * s),
                    shape = RoundedCornerShape(20.dp * s),
                    legend = true,
                    fitPaddingDp = 56,
                )
            }
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                val buttons = s.coerceAtLeast(1f)
                val actionsHeight = (SafeHeight + 10.dp + RowHeight) * buttons + 22.dp * s
                val ring = (maxHeight - actionsHeight).coerceIn(140.dp, 280.dp * s).coerceAtMost(maxWidth)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CountdownRing(timeline, ring)
                    AlertActionStack(actions, Modifier.padding(top = 22.dp * s), scale = buttons)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- vertical hinge (book, dual screen)

/**
 * KINDS.foldbook / KINDS.dual: the map fills the first pane with the head over it; the
 * second pane holds the ring, facts and actions. The split sits exactly at the hinge.
 */
@Composable
private fun HingeAlert(
    alert: AlertData,
    timeline: AlertTimeline,
    actions: AlertActions,
    mapStyle: EewMapStyle,
    intenseThreshold: Int,
    layout: ResolvedLayout,
) {
    val density = LocalDensity.current
    val hinge = layout.hingeBounds ?: return
    Row(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .width(with(density) { hinge.left.toDp() })
                .fillMaxHeight(),
        ) {
            AlertMap(
                alert = alert,
                timeline = timeline,
                style = mapStyle,
                intenseThreshold = intenseThreshold,
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                legend = true,
                fitPaddingDp = 64,
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to AlertColors.Deep.copy(alpha = 0.94f),
                            0.6f to AlertColors.Deep.copy(alpha = 0.72f),
                            1f to Color.Transparent,
                        ),
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                    .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 36.dp),
            ) {
                AlertTop(alert)
                AlertPlace(alert)
            }
        }
        Spacer(Modifier.width(with(density) { hinge.width.toDp() }))
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom)),
        ) {
            // Prototype pane: padding 20 + 22; ring margin 18; facts 99; actions 14 + 120.
            val ring = ringFor(maxHeight, 42.dp + 18.dp + 99.dp + 134.dp, textShare = 30.dp, max = 250.dp)
                .coerceAtMost(maxWidth - 64.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 22.dp),
            ) {
                CountdownRing(
                    timeline,
                    ring,
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 18.dp),
                )
                AlertFacts(alert, Modifier.padding(top = 18.dp))
                Spacer(Modifier.weight(1f))
                AlertActionStack(actions, Modifier.padding(top = 14.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- tabletop

/**
 * KINDS.foldtable: above the hinge the red header strip, the map with place and parameters
 * over it and the 112sp countdown bottom right; below it intensity | distance and the 72dp
 * buttons (我已安全 twice as wide as 静音 and 关闭).
 */
@Composable
private fun TabletopAlert(
    alert: AlertData,
    timeline: AlertTimeline,
    actions: AlertActions,
    mapStyle: EewMapStyle,
    intenseThreshold: Int,
    layout: ResolvedLayout,
) {
    val density = LocalDensity.current
    val hinge = layout.hingeBounds?.takeIf { !layout.hingeIsVertical }
    Column(Modifier.fillMaxSize()) {
        val upper = if (hinge != null) Modifier.height(with(density) { hinge.top.toDp() }) else Modifier.weight(1f)
        BoxWithConstraints(upper.fillMaxWidth()) {
            AlertMap(
                alert = alert,
                timeline = timeline,
                style = mapStyle,
                intenseThreshold = intenseThreshold,
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                fitPaddingDp = 48,
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.55f)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, AlertColors.Deep.copy(alpha = 0.9f)))),
            )
            Column(Modifier.fillMaxWidth()) {
                // Red header strip (落地清单: 桌面姿态补红色标头).
                AlertTop(
                    alert,
                    Modifier
                        .background(AlertColors.Red)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 28.dp, vertical = 2.dp),
                    color = Color.White,
                    secondary = Color.White.copy(alpha = 0.88f),
                )
                AlertPlace(
                    alert,
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(AlertColors.Deep.copy(alpha = 0.85f), Color.Transparent)))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(start = 28.dp, end = 28.dp, bottom = 32.dp),
                    shadow = MapTextShadow,
                )
            }
            TabletopCountdown(
                timeline,
                numberSize = (maxHeight * 0.3f).coerceIn(64.dp, 112.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                    .padding(end = 28.dp, bottom = 26.dp),
            )
        }
        if (hinge != null) Spacer(Modifier.height(with(density) { hinge.height.toDp() }))

        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(start = 36.dp, end = 36.dp, top = 28.dp, bottom = 24.dp),
            ) {
                AlertFacts(alert)
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SafeButton(
                        onClick = actions.onSafe,
                        modifier = Modifier.weight(2f),
                        height = 72.dp,
                        fontSize = 19.sp,
                        focusRequester = actions.focus,
                    )
                    MuteAlertButton(actions.muted, actions.onMute, Modifier.weight(1f), height = 72.dp, fontSize = 16.sp)
                    SoftAlertButton(
                        label = stringResource(R.string.pg_alert_close),
                        onClick = actions.onClose,
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Close,
                        height = 72.dp,
                        fontSize = 16.sp,
                    )
                }
            }
        }
    }
}

/** Right-aligned countdown over the map (prototype foldtable `[data-r=cd]`, 112 / 16). */
@Composable
private fun TabletopCountdown(timeline: AlertTimeline, numberSize: Dp, modifier: Modifier = Modifier) {
    val description = countdownDescription(timeline)
    val k = numberSize / 112.dp
    Column(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.End,
    ) {
        if (timeline.sArrived) {
            val big = fixedSp(56.dp * k)
            Text(
                stringResource(R.string.pg_alert_arrived),
                color = Color.White,
                fontSize = big,
                lineHeight = big * 1.1f,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = LocalTextStyle.current.copy(shadow = MapTextShadow),
            )
            Text(guideLine(), color = AlertColors.Soft, fontSize = 16.sp, maxLines = 1)
        } else {
            Text(
                timeline.sCountdown.toString(),
                color = Color.White,
                style = fixedNumerals(numberSize).copy(letterSpacing = (-0.03).em, shadow = MapTextShadow),
                maxLines = 1,
                softWrap = false,
            )
            Text(stringResource(R.string.rd_alert_cd_label), color = Color.White, fontSize = 16.sp, maxLines = 1)
            pWaveLine(timeline)?.let {
                Text(
                    it,
                    color = if (timeline.pArrived) AlertColors.Yellow else AlertColors.Muted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- TV

/**
 * KINDS.tvstrong: head, facts and map on the left; the 300dp ring and the key hint on the
 * right. There are no buttons: the countdown side holds focus and OK closes the alert (as
 * 我已安全); Back closes it when 返回键关闭预警 is on. 已静音 shows next to the report.
 */
@Composable
private fun TvAlert(
    alert: AlertData,
    timeline: AlertTimeline,
    actions: AlertActions,
    mapStyle: EewMapStyle,
    intenseThreshold: Int,
) {
    // 10-foot type, as EeqTvTypography.
    val t = 1.12f
    val hint = stringResource(if (actions.allowBack) R.string.pg_alert_tv_keys_back else R.string.rd_alert_tv_ok_close)
    Row(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 48.dp, end = 48.dp, top = 34.dp, bottom = 30.dp),
        horizontalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            AlertTop(alert, scale = t, muted = actions.muted)
            AlertPlace(alert, scale = t)
            AlertFacts(alert, Modifier.padding(top = 18.dp), scale = t)
            AlertMap(
                alert = alert,
                timeline = timeline,
                style = mapStyle,
                intenseThreshold = intenseThreshold,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 20.dp),
                legend = true,
                fitPaddingDp = 40,
            )
        }
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .optionalFocusRequester(actions.focus)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.pg_alert_safe),
                    onClick = hapticClick(actions.onSafe),
                ),
            contentAlignment = Alignment.Center,
        ) {
            val ring = (maxHeight - 60.dp).coerceIn(160.dp, 300.dp).coerceAtMost(maxWidth)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CountdownRing(timeline, ring)
                Text(
                    hint,
                    color = AlertColors.Muted,
                    fontSize = 15.sp * t,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 18.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- summary

/**
 * KINDS.alertsum, 60 s after the S wave: when the waves arrived and how much warning there
 * was, a card with the local intensity and the parameters as a two-column table, the hint,
 * then 我已安全 and 查看详情.
 */
@Composable
private fun AlertSummary(alert: AlertData, timeline: AlertTimeline, actions: AlertActions, tv: Boolean) {
    val s = if (tv) 1.12f else 1f
    val formats = rememberFormats()
    val arrival = formats.clockSeconds(timeline.sArrivalAt)
    val lead = timeline.leadSeconds
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 16.dp),
        ) {
            AlertTop(alert, title = stringResource(R.string.pg_alert_summary_title), scale = s)
            Text(
                stringResource(R.string.pg_alert_summary_sub_late, arrival),
                color = AlertColors.Text,
                fontSize = 28.sp * s,
                lineHeight = 36.sp * s,
                fontWeight = FontWeight.SemiBold,
                style = tabularStyle(),
                modifier = Modifier
                    .padding(top = 18.dp, bottom = 2.dp)
                    .semantics { heading() },
            )
            Text(
                if (lead > 0) stringResource(R.string.rd_alert_sum_lead, lead) else stringResource(R.string.rd_alert_sum_late),
                color = AlertColors.Muted,
                fontSize = 14.5.sp * s,
                style = tabularStyle(),
            )
            SummaryCard(alert, s, Modifier.padding(top = 22.dp))
            Text(
                stringResource(R.string.pg_alert_summary_hint),
                color = AlertColors.Muted,
                fontSize = 14.sp * s,
                lineHeight = 23.8.sp * s,
                modifier = Modifier.padding(top = 16.dp),
            )
            Spacer(Modifier.weight(1f))
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SafeButton(
                    onClick = actions.onSafe,
                    modifier = Modifier.fillMaxWidth(),
                    height = SafeHeight * s,
                    fontSize = 17.sp * s,
                    showIcon = true,
                    focusRequester = actions.focus,
                )
                SoftAlertButton(
                    label = stringResource(R.string.pg_alert_view_details),
                    onClick = actions.onDetails,
                    modifier = Modifier.fillMaxWidth(),
                    height = RowHeight * s,
                    fontSize = 15.sp * s,
                )
            }
        }
    }
}

/** Prototype `.sumcard`: intensity badge + estimate and description, then the `dl` grid. */
@Composable
private fun SummaryCard(alert: AlertData, scale: Float, modifier: Modifier = Modifier) {
    val event = alert.event
    val level = csisLevel(alert.localCsis)
    val formats = rememberFormats()
    val origin = remember(event.originTime, alert.presentedAt) { displayOrigin(alert) }
    val depth = depthText(event.depth)?.let { stringResource(R.string.pg_alert_km, it) }
    val rows = listOfNotNull(
        stringResource(R.string.pg_alert_sum_epicenter) to placeText(event),
        stringResource(R.string.pg_alert_sum_magnitude) to magnitudeText(event.magnitude),
        depth?.let { stringResource(R.string.pg_alert_sum_depth) to it },
        stringResource(R.string.pg_alert_sum_origin) to formats.clockSeconds(origin),
        stringResource(R.string.pg_alert_sum_distance) to stringResource(R.string.pg_alert_km, kmText(alert.distanceKm)),
        stringResource(R.string.pg_alert_sum_report) to sourceReportLabel(event),
    )
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(AlertColors.Panel)
            .padding(18.dp),
    ) {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IntensityBadge(level, size = 46.dp * scale, textStyle = fixedNumerals(28.dp * scale))
            Column {
                Text(
                    stringResource(R.string.pg_alert_intensity_estimate, estimateText(alert.localCsis)),
                    color = AlertColors.Text,
                    fontSize = 17.sp * scale,
                    lineHeight = 24.sp * scale,
                    fontWeight = FontWeight.SemiBold,
                    style = tabularStyle(),
                )
                val description = intensityDescription(level)
                if (description.isNotBlank()) {
                    Text(description, color = AlertColors.Muted, fontSize = 14.sp * scale)
                }
            }
        }
        Column(
            Modifier
                .padding(top = 16.dp)
                .drawBehind { drawLine(AlertColors.Line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) },
        ) {
            rows.chunked(2).forEach { pair ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                ) {
                    pair.forEachIndexed { index, (label, value) ->
                        SummaryCell(label, value, scale, Modifier.weight(1f), end = if (index == 0) 12.dp else 0.dp)
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SummaryCell(label: String, value: String, scale: Float, modifier: Modifier = Modifier, end: Dp = 0.dp) {
    Column(
        modifier
            .fillMaxHeight()
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(AlertColors.LineSoft, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            .padding(top = 10.dp, bottom = 10.dp, end = end)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label, color = AlertColors.Muted, fontSize = 12.5.sp * scale)
        Text(
            value,
            color = AlertColors.Text,
            fontSize = 15.sp * scale,
            lineHeight = 21.sp * scale,
            fontWeight = FontWeight.Medium,
            style = tabularStyle(),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
