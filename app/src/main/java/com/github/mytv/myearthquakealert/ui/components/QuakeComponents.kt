package com.github.mytv.myearthquakealert.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.github.mytv.myearthquakealert.ui.theme.EeqNumerals
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.haptics.appClickable
import com.github.mytv.myearthquakealert.ui.map.QuakeMarker
import com.github.mytv.myearthquakealert.ui.map.quakeDotRadiusDp
import com.github.mytv.myearthquakealert.ui.quakes.QuakeCatalog
import com.github.mytv.myearthquakealert.ui.quakes.QuakeUi
import com.github.mytv.myearthquakealert.ui.theme.EeqNumberStyles
import com.github.mytv.myearthquakealert.ui.theme.contentColorOn
import com.github.mytv.myearthquakealert.ui.theme.csisColor

/** Epicentral intensity in its CSIS colour (design .ibad). */
@Composable
fun IntensityBadge(
    intensity: Int,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    textStyle: TextStyle = EeqNumberStyles.badge,
) {
    val background = csisColor(intensity)
    val description = stringResource(R.string.ui_intensity_cd, intensity)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.35f))
            .background(background)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(intensity.toString(), style = textStyle, color = contentColorOn(background))
    }
}

/** "{time} · 深 10 km · 距你 86 km" — the second line of a quake row. */
@Composable
fun quakeSubtitle(quake: QuakeUi, now: Long, timeOnly: Boolean = false): String {
    val time = if (timeOnly) QuakeCatalog.hhmm(quake.time) else agoText(quake.epochMillis, quake.time, now)
    val depth = formatDepth(quake.depthKm)
    return quake.distanceKm?.let { stringResource(R.string.ui_quake_sub, time, depth, formatKm(it)) }
        ?: stringResource(R.string.ui_quake_sub_nodist, time, depth)
}

/** "{time} · 距你 86 km" — the one-line meta of a quake row (no depth: one number per row). */
@Composable
fun quakeRowMeta(quake: QuakeUi, now: Long, timeOnly: Boolean = false): String {
    val time = if (timeOnly) QuakeCatalog.hhmm(quake.time) else agoText(quake.epochMillis, quake.time, now)
    return quake.distanceKm?.let { stringResource(R.string.ui_quake_row_sub, time, formatKm(it)) } ?: time
}

/**
 * One earthquake in a flat list (redesign .q): the magnitude is the only number, set in
 * condensed numerals with a short CSIS-coloured bar under it; place and "time · 距你" on the
 * right. 76 dp tall, 24 dp side padding, hairline divider aligned with the text column.
 */
@Composable
fun QuakeRow(
    quake: QuakeUi,
    now: Long,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    timeOnly: Boolean = false,
    showDivider: Boolean = true,
    horizontalPadding: Dp = Spacing.page,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (selected) colors.secondaryContainer else Color.Transparent
    val content = if (selected) colors.onSecondaryContainer else colors.onSurface
    val meta = if (selected) content.copy(alpha = 0.8f) else colors.onSurfaceVariant
    val divider = colors.outlineVariant.copy(alpha = 0.6f)
    val clickModifier = if (onClick != null) {
        Modifier.tvFocusHighlight(RoundedCornerShape(16.dp)).appClickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    val dividerStart = horizontalPadding + 60.dp + 14.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier)
            .background(background)
            .drawBehind {
                if (showDivider) {
                    val y = size.height - 0.5.dp.toPx()
                    drawLine(divider, Offset(dividerStart.toPx(), y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
            }
            .heightIn(min = Spacing.listRow)
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val intensityLabel = stringResource(R.string.ui_intensity_cd, quake.intensity)
        Column(Modifier.width(60.dp).semantics { contentDescription = intensityLabel }) {
            Text(formatMagnitude(quake.magnitude), style = EeqNumerals.row, color = content, maxLines = 1)
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .size(width = 26.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(csisColor(quake.intensity))
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                quake.location,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                quakeRowMeta(quake, now, timeOnly),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp, fontFeatureSettings = "tnum"),
                color = meta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Small "M" over the large magnitude (design .qmag). */
@Composable
fun MagnitudeLabel(
    magnitude: Double,
    modifier: Modifier = Modifier,
    subdued: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    valueStyle: TextStyle = EeqNumberStyles.value.copy(fontSize = 20.sp, lineHeight = 22.sp),
) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        Text("M", style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 13.sp), color = subdued, textAlign = TextAlign.End)
        Text(formatMagnitude(magnitude), style = valueStyle)
    }
}

/** History dots for [com.github.mytv.myearthquakealert.ui.map.EarthquakeMap], newest first. */
fun List<QuakeUi>.toMarkers(): List<QuakeMarker> = mapIndexed { i, q ->
    QuakeMarker(
        id = q.key,
        latitude = q.latitude,
        longitude = q.longitude,
        colorArgb = csisColor(q.intensity).toArgb(),
        radiusDp = quakeDotRadiusDp(q.magnitude),
        halo = i == 0,
    )
}
