package com.github.mytv.myearthquakealert.ui.alert

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.EewEvent
import com.github.mytv.myearthquakealert.data.source.EewSource
import com.github.mytv.myearthquakealert.domain.SeismicCalculator
import com.github.mytv.myearthquakealert.service.AlertData
import com.github.mytv.myearthquakealert.ui.components.IntensityBadge
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.components.rememberAnimationsEnabled
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMap
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMapMode
import com.github.mytv.myearthquakealert.ui.map.EewMapStyle
import com.github.mytv.myearthquakealert.ui.map.MapPoint
import com.github.mytv.myearthquakealert.ui.settings.components.rememberFormats
import com.github.mytv.myearthquakealert.ui.theme.AlertRed
import com.github.mytv.myearthquakealert.ui.theme.CautionYellow
import com.github.mytv.myearthquakealert.ui.theme.EeqNumerals
import com.github.mytv.myearthquakealert.ui.theme.PWaveBlue
import com.github.mytv.myearthquakealert.ui.theme.SWaveRed
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Alert palette (redesign `.al`, `.fc`, `.tvcap`): fixed dark, independent of the app theme. */
internal object AlertColors {
    /** Brand red: the tabletop header strip. */
    val Red = AlertRed
    /** Page background (#150A0C). */
    val Deep = Color(0xFF150A0C)
    /** Floating card (#1C0E10). */
    val Card = Color(0xFF1C0E10)
    /** Primary text (#F6EEEE). */
    val Text = Color(0xFFF6EEEE)
    /** Report, parameters and labels (#CDB7B9). */
    val Muted = Color(0xFFCDB7B9)
    /** Text under the countdown and units (#E9D7D8). */
    val Soft = Color(0xFFE9D7D8)
    /** Countdown ring (#FF3B30). */
    val Ring = Color(0xFFFF3B30)
    val Track = Color.White.copy(alpha = 0.10f)
    val Line = Color.White.copy(alpha = 0.12f)
    val LineSoft = Color.White.copy(alpha = 0.08f)
    /** Secondary buttons (`.a-row button`, `.fc-a button`). */
    val Button = Color.White.copy(alpha = 0.10f)
    /** Summary card (`.sumcard`). */
    val Panel = Color.White.copy(alpha = 0.06f)
    /** Text on the white primary button. */
    val OnWhite = Color(0xFF1A0A0B)
    val Yellow = CautionYellow
    val OnYellow = Color(0xFF1A1400)
    /** TV subtitle bar (`.tvcap`) and its countdown block. */
    val TickerBar = Color(0xFFB0000E)
    val TickerCount = Color(0xFF7A0009)
    val MapPlaceholder = Color(0xFF2A2F36)
}

/** Current text style with tabular digits (`font-variant-numeric: tabular-nums`). */
@Composable
internal fun tabularStyle(): TextStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")

/** A text size that ignores the font scale, for numbers drawn inside fixed-size shapes. */
@Composable
internal fun fixedSp(size: Dp): TextUnit = with(LocalDensity.current) { size.toSp() }

/** Condensed numerals (redesign 规则 6) that follow the font scale. */
internal fun numerals(size: TextUnit, weight: FontWeight = FontWeight.Bold): TextStyle =
    EeqNumerals.countdown.copy(fontSize = size, lineHeight = size, fontWeight = weight)

/** Condensed numerals sized in dp, for numbers inside fixed shapes (ring, badge, card). */
@Composable
internal fun fixedNumerals(size: Dp, weight: FontWeight = FontWeight.Bold): TextStyle = numerals(fixedSp(size), weight)

// ---------------------------------------------------------------- texts

internal fun magnitudeText(magnitude: Double): String = String.format(Locale.ROOT, "M%.1f", magnitude)

internal fun kmText(km: Double): String = km.roundToInt().toString()

internal fun depthText(depth: Double?): String? = depth?.let {
    if (it % 1.0 == 0.0) it.toInt().toString() else String.format(Locale.ROOT, "%.1f", it)
}

internal fun estimateText(csis: Double): String = String.format(Locale.ROOT, "%.1f", csis)

/** "第 2 报" / "第 3 报 · 终报". */
@Composable
internal fun reportLabel(event: EewEvent): String =
    stringResource(if (event.isFinal) R.string.pg_alert_report_final else R.string.pg_alert_report, event.reportNum)

/** Display name of the publishing source ("中国地震台网"). */
@Composable
internal fun sourceLabel(event: EewEvent): String {
    val formats = rememberFormats()
    return remember(event.source, formats) {
        EewSource.entries.firstOrNull { it.name == event.source }?.let { formats.sourceName(it) } ?: event.source
    }
}

/** "中国地震台网 · 第 2 报". */
@Composable
internal fun sourceReportLabel(event: EewEvent): String =
    listOf(sourceLabel(event), reportLabel(event)).filter { it.isNotBlank() }.joinToString(" · ")

/** CSIS description of an integer level (室内多数人有感 …). */
@Composable
internal fun intensityDescription(level: Int): String = stringArrayResource(R.array.pg_csis_desc).getOrElse(level) { "" }

/** "深 17 km", or null when the depth is unknown. */
@Composable
internal fun depthLabel(event: EewEvent): String? = depthText(event.depth)?.let { stringResource(R.string.pg_alert_depth, it) }

/** The place line: the hypocenter, or the source name when the report has none. */
@Composable
internal fun placeText(event: EewEvent): String = event.hypocenter.ifBlank { sourceLabel(event) }

/** "四川雅安市芦山县 M6.1" (floating card, TV subtitle bar). */
@Composable
internal fun placeMagnitudeText(event: EewEvent): String =
    listOf(event.hypocenter, magnitudeText(event.magnitude)).filter { it.isNotBlank() }.joinToString(" ")

/** "M6.1 · 深 17 km · 17:00:08 发震" (prototype `.al-meta`). */
@Composable
internal fun alertMetaText(alert: AlertData): String {
    val formats = rememberFormats()
    val origin = remember(alert.event.originTime, alert.presentedAt) { displayOrigin(alert) }
    return listOfNotNull(
        magnitudeText(alert.event.magnitude),
        depthLabel(alert.event),
        stringResource(R.string.pg_alert_origin, formats.clockSeconds(origin)),
    ).joinToString(" · ")
}

/** "本地烈度 4 度 · 距震中 110 km". */
@Composable
internal fun intensityDistanceText(alert: AlertData): String =
    stringResource(R.string.pg_alert_intensity_distance, csisLevel(alert.localCsis), kmText(alert.distanceKm))

/** 伏地 · 遮挡 · 手抓牢: the cover instruction once the waves have arrived. */
@Composable
internal fun guideLine(): String = listOf(
    stringResource(R.string.pg_guide_drop),
    stringResource(R.string.pg_guide_cover),
    stringResource(R.string.pg_guide_hold),
).joinToString(" · ")

/** "P 波 3 秒后" / "P 波已到达"; null once the S wave arrived. */
@Composable
internal fun pWaveLine(timeline: AlertTimeline): String? = when {
    timeline.sArrived -> null
    timeline.pArrived -> stringResource(R.string.pg_alert_p_arrived)
    else -> stringResource(R.string.pg_alert_p_in, timeline.pCountdown)
}

/** What a screen reader says for the countdown: S wave, then the P-wave state. */
@Composable
internal fun countdownDescription(timeline: AlertTimeline): String {
    val s = if (timeline.sArrived) {
        stringResource(R.string.pg_alert_arrived_desc)
    } else {
        stringResource(R.string.pg_alert_countdown_desc, timeline.sCountdown)
    }
    return listOfNotNull(s, pWaveLine(timeline)).joinToString(", ")
}

/** Origin time to show: the parsed report time, or the presentation time for drills. */
internal fun displayOrigin(alert: AlertData): Long = alertZero(alert, correctedTime(alert.presentedAt))

/** Opens the app (地震 list and details) from an alert surface; works from a service window too. */
internal fun openAppFromAlert(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    try {
        context.startActivity(intent)
    } catch (e: RuntimeException) {
        // Background activity start refused: the alert stays and the user can open the app manually.
    }
}

// ---------------------------------------------------------------- head

/** Yellow 演练 tag (prototype `.drill`). */
@Composable
internal fun DrillTag(modifier: Modifier = Modifier, scale: Float = 1f) {
    val size = 12.5.sp * scale
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp * scale))
            .background(AlertColors.Yellow)
            .padding(horizontal = 8.dp * scale, vertical = 5.dp * scale),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.pg_alert_drill),
            color = AlertColors.OnYellow,
            fontSize = size,
            lineHeight = size,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** 已静音 next to the report where the screen has no 静音 button (TV). */
@Composable
private fun MutedTag(scale: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp * scale)) {
        Icon(
            Icons.AutoMirrored.Filled.VolumeOff,
            contentDescription = null,
            tint = AlertColors.Yellow,
            modifier = Modifier.size(16.dp * scale),
        )
        Text(stringResource(R.string.pg_alert_muted), color = color, fontSize = 13.sp * scale, maxLines = 1)
    }
}

/** 演练 · 地震预警 ………… 第 3 报 · 终报 (prototype `.al-top`, 40dp). */
@Composable
internal fun AlertTop(
    alert: AlertData,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.pg_alert_card_title),
    scale: Float = 1f,
    muted: Boolean = false,
    color: Color = AlertColors.Text,
    secondary: Color = AlertColors.Muted,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp * scale),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp * scale),
    ) {
        if (alert.isSimulation) DrillTag(scale = scale)
        Text(
            title,
            color = color,
            fontSize = 15.sp * scale,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        if (muted) MutedTag(scale, secondary)
        Text(
            reportLabel(alert.event),
            color = secondary,
            fontSize = 13.sp * scale,
            style = tabularStyle(),
            maxLines = 1,
        )
    }
}

/** Place (24sp) and the parameters line under it (prototype `.al-place` + `.al-meta`). */
@Composable
internal fun AlertPlace(
    alert: AlertData,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
    color: Color = AlertColors.Text,
    secondary: Color = AlertColors.Muted,
    shadow: Shadow? = null,
) {
    Column(modifier) {
        Text(
            placeText(alert.event),
            color = color,
            fontSize = 24.sp * scale,
            lineHeight = 31.sp * scale,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextStyle.current.copy(shadow = shadow),
            modifier = Modifier.padding(top = 12.dp * scale, bottom = 2.dp * scale),
        )
        Text(
            alertMetaText(alert),
            color = secondary,
            fontSize = 14.5.sp * scale,
            lineHeight = 20.sp * scale,
            style = tabularStyle().copy(shadow = shadow),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------- countdown

/** Ring opacity: 1 → 0.3 → 1 each second once the waves arrived (CSS `blink 1s ease-in-out`). */
@Composable
private fun rememberPulse(enabled: Boolean): State<Float> {
    if (!enabled) return remember { mutableFloatStateOf(1f) }
    val transition = rememberInfiniteTransition(label = "ring")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ring-alpha",
    )
}

/**
 * S-wave countdown (prototype `.ring`): a red ring that depletes from the moment the alert
 * was shown to the S-wave arrival around one condensed number (112sp at the 228dp phone
 * size; every size inside scales with [diameter], since the ring does not follow the font
 * scale). Under the number: 秒后 S 波到达 and the P-wave state. When the waves arrived the
 * ring is full and pulses, and the centre reads 已到达 / 伏地 · 遮挡 · 手抓牢.
 */
@Composable
internal fun CountdownRing(timeline: AlertTimeline, diameter: Dp, modifier: Modifier = Modifier) {
    val animations = rememberAnimationsEnabled()
    val arrived = timeline.sArrived
    val pulse = rememberPulse(arrived && animations)
    val description = countdownDescription(timeline)
    val fraction = if (arrived) 1f else timeline.fraction
    Box(
        modifier
            .size(diameter)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * (10f / 240f)
            val radius = size.minDimension * (110f / 240f)
            drawCircle(AlertColors.Track, radius, style = Stroke(stroke))
            if (fraction > 0f) {
                drawArc(
                    color = AlertColors.Ring,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = center - Offset(radius, radius),
                    size = Size(radius * 2, radius * 2),
                    alpha = pulse.value,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        RingCenter(timeline, diameter)
    }
}

@Composable
private fun RingCenter(timeline: AlertTimeline, diameter: Dp) {
    val k = diameter / 228.dp
    val pLine = pWaveLine(timeline)
    Column(
        Modifier
            .padding(horizontal = diameter * 0.09f)
            // The P-wave line hangs under the frame's number + label, which stay centred.
            .offset(y = if (pLine != null) (-10).dp * k else 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (timeline.sArrived) {
            val big = fixedSp(44.dp * k)
            Text(
                stringResource(R.string.pg_alert_arrived),
                color = AlertColors.Text,
                fontSize = big,
                lineHeight = big * 1.1f,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            RingLabel(guideLine(), 15.dp * k, AlertColors.Soft, 4.dp * k)
        } else {
            Text(
                timeline.sCountdown.toString(),
                color = AlertColors.Text,
                style = fixedNumerals(112.dp * k).copy(letterSpacing = (-0.03).em),
                maxLines = 1,
                softWrap = false,
            )
            RingLabel(stringResource(R.string.rd_alert_cd_label), 15.dp * k, AlertColors.Soft, 4.dp * k)
            pLine?.let {
                RingLabel(it, 13.dp * k, if (timeline.pArrived) AlertColors.Yellow else AlertColors.Muted, 2.dp * k)
            }
        }
    }
}

@Composable
private fun RingLabel(text: String, size: Dp, color: Color, top: Dp) {
    val sp = fixedSp(size.coerceAtLeast(11.dp))
    Text(
        text,
        color = color,
        fontSize = sp,
        lineHeight = sp * 1.3f,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = top),
    )
}

// ---------------------------------------------------------------- facts

/** 本地烈度（估计）[4] 度 | 距震中 110 km, two columns under a hairline (prototype `.al-facts`). */
@Composable
internal fun AlertFacts(alert: AlertData, modifier: Modifier = Modifier, scale: Float = 1f) {
    val level = csisLevel(alert.localCsis)
    val km = kmText(alert.distanceKm)
    val unit = stringResource(R.string.ui_degree)
    val intensityDescription = stringResource(R.string.rd_alert_fact_intensity_cd, level)
    val distanceDescription = stringResource(R.string.rd_alert_fact_distance_cd, km)
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .drawBehind { drawLine(AlertColors.Line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) },
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(top = 12.dp * scale)
                .clearAndSetSemantics { contentDescription = intensityDescription },
        ) {
            FactLabel(stringResource(R.string.rd_alert_local_intensity), scale)
            Row(
                Modifier.padding(top = 6.dp * scale),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp * scale),
            ) {
                IntensityBadge(level, size = 46.dp * scale, textStyle = fixedNumerals(28.dp * scale))
                if (unit.isNotBlank()) Text(unit, color = AlertColors.Soft, fontSize = 15.sp * scale)
            }
        }
        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(AlertColors.Line),
        )
        Column(
            Modifier
                .weight(1f)
                .padding(start = 20.dp * scale, top = 12.dp * scale)
                .clearAndSetSemantics { contentDescription = distanceDescription },
        ) {
            FactLabel(stringResource(R.string.pg_alert_from_epicenter), scale)
            Row(
                Modifier
                    .padding(top = 6.dp * scale)
                    .heightIn(min = 46.dp * scale),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp * scale),
            ) {
                Text(km, color = AlertColors.Text, style = numerals(40.sp * scale, FontWeight.SemiBold), maxLines = 1)
                Text("km", color = AlertColors.Soft, fontSize = 15.sp * scale)
            }
        }
    }
}

@Composable
private fun FactLabel(text: String, scale: Float) {
    Text(text, color = AlertColors.Muted, fontSize = 13.sp * scale, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

// ---------------------------------------------------------------- map

/**
 * The alert map: epicenter, user, distance line, expected-intensity zone and the P/S
 * wavefronts growing with the alert clock (redrawn four times a second).
 */
@Composable
internal fun AlertMap(
    alert: AlertData,
    timeline: AlertTimeline,
    style: EewMapStyle,
    intenseThreshold: Int,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    border: BorderStroke? = null,
    legend: Boolean = false,
    legendAlignment: Alignment = Alignment.BottomStart,
    showAttribution: Boolean = true,
    fitPaddingDp: Int = 48,
) {
    val event = alert.event
    val depth = event.depth ?: 10.0
    val quarter = floor(timeline.elapsed * 4.0) / 4.0
    val pRadius = remember(quarter, depth) { if (quarter <= 0.0) null else SeismicCalculator.calcWaveRadius(depth, quarter, true) }
    val sRadius = remember(quarter, depth) { if (quarter <= 0.0) null else SeismicCalculator.calcWaveRadius(depth, quarter, false) }
    val zone = remember(event.magnitude, depth, intenseThreshold) { warnZoneRadiusKm(event.magnitude, depth, intenseThreshold) }
    val user = remember(alert.userLatitude, alert.userLongitude) { MapPoint(alert.userLatitude, alert.userLongitude) }
    val epicenter = remember(event.latitude, event.longitude) { MapPoint(event.latitude, event.longitude) }
    val description = stringResource(R.string.pg_alert_map_desc)
    Box(
        modifier
            .clip(shape)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .semantics { contentDescription = description },
    ) {
        if (LocalInspectionMode.current) {
            MapPreviewPlaceholder(pRadius, sRadius, zone, Modifier.fillMaxSize())
        } else {
            EarthquakeMap(
                style = style,
                mode = EarthquakeMapMode.ALERT,
                modifier = Modifier.fillMaxSize(),
                userPoint = user,
                interactive = false,
                epicenter = epicenter,
                pWaveRadiusKm = pRadius,
                sWaveRadiusKm = sRadius,
                warnZoneRadiusKm = zone,
                showDistanceLine = true,
                fitPaddingDp = fitPaddingDp,
                showAttribution = showAttribution,
                darkTiles = true,
            )
        }
        if (legend) {
            MapLegend(zone != null, intenseThreshold, Modifier.align(legendAlignment).padding(10.dp))
        }
    }
}

@Composable
private fun MapLegend(zone: Boolean, threshold: Int, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AlertColors.Deep.copy(alpha = 0.78f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegendItem(PWaveBlue, stringResource(R.string.pg_alert_legend_p))
        LegendItem(SWaveRed, stringResource(R.string.pg_alert_legend_s))
        if (zone) LegendItem(AlertColors.Yellow, stringResource(R.string.pg_alert_legend_zone, threshold))
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Stand-in for the tile map in @Preview (MapView cannot render there). */
@Composable
private fun MapPreviewPlaceholder(pRadius: Double?, sRadius: Double?, zone: Double?, modifier: Modifier) {
    Canvas(modifier.background(AlertColors.MapPlaceholder)) {
        val epicenter = Offset(size.width * 0.62f, size.height * 0.4f)
        val user = Offset(size.width * 0.3f, size.height * 0.62f)
        val kmPx = min(size.width, size.height) / 260f
        zone?.let { drawCircle(AlertColors.Yellow.copy(alpha = 0.25f), (it * kmPx).toFloat(), epicenter) }
        sRadius?.let { drawCircle(SWaveRed, (it * kmPx).toFloat(), epicenter, style = Stroke(2.dp.toPx())) }
        pRadius?.let { drawCircle(PWaveBlue, (it * kmPx).toFloat(), epicenter, style = Stroke(2.dp.toPx())) }
        drawLine(Color.White.copy(alpha = 0.7f), epicenter, user, strokeWidth = 1.5.dp.toPx())
        drawCircle(AlertColors.Red, 6.dp.toPx(), epicenter)
        drawCircle(Color(0xFF2979FF), 6.dp.toPx(), user)
    }
}

// ---------------------------------------------------------------- buttons

/** Yellow focus ring for D-pad and keyboard focus on the dark alert surfaces. */
internal fun Modifier.alertFocus(shape: Shape, color: Color = AlertColors.Yellow): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(3.dp, color, shape) else Modifier)
}

internal fun Modifier.optionalFocusRequester(requester: FocusRequester?): Modifier =
    if (requester == null) this else focusRequester(requester)

/** White pill, the one primary action of a surface (prototype `.a-safe`, `.fc-a .pri`). */
@Composable
internal fun PrimaryAlertButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 58.dp,
    fontSize: TextUnit = 17.sp,
    icon: ImageVector? = null,
    focusRequester: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(50)
    Button(
        onClick = hapticClick(onClick),
        modifier = modifier
            .heightIn(min = height)
            .optionalFocusRequester(focusRequester)
            .alertFocus(shape),
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = AlertColors.OnWhite),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontSize = fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 我已安全: 58dp, white, full width wherever it appears. */
@Composable
internal fun SafeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 58.dp,
    fontSize: TextUnit = 17.sp,
    showIcon: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    PrimaryAlertButton(
        label = stringResource(R.string.pg_alert_safe),
        onClick = onClick,
        modifier = modifier,
        height = height,
        fontSize = fontSize,
        icon = if (showIcon) Icons.Filled.Check else null,
        focusRequester = focusRequester,
    )
}

/** Quiet secondary pill on 10 % white (prototype `.a-row button`, `.fc-a button`). */
@Composable
internal fun SoftAlertButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 52.dp,
    fontSize: TextUnit = 15.sp,
    enabled: Boolean = true,
    iconTint: Color = AlertColors.Text,
    focusRequester: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(50)
    Button(
        onClick = hapticClick(onClick),
        enabled = enabled,
        modifier = modifier
            .heightIn(min = height)
            .optionalFocusRequester(focusRequester)
            .alertFocus(shape),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = AlertColors.Button,
            contentColor = AlertColors.Text,
            disabledContainerColor = AlertColors.Button,
            disabledContentColor = AlertColors.Soft,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontSize = fontSize, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 静音, then 已静音 (disabled: the service has stopped the alarm sound, vibration and speech). */
@Composable
internal fun MuteAlertButton(
    muted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    fontSize: TextUnit = 15.sp,
    showIcon: Boolean = true,
) {
    SoftAlertButton(
        label = stringResource(if (muted) R.string.pg_alert_muted else R.string.pg_alert_mute),
        onClick = onClick,
        modifier = modifier,
        icon = if (showIcon) Icons.AutoMirrored.Filled.VolumeOff else null,
        height = height,
        fontSize = fontSize,
        enabled = !muted,
        iconTint = if (muted) AlertColors.Yellow else AlertColors.Text,
    )
}
