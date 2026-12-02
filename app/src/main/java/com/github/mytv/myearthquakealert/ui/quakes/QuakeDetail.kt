@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.github.mytv.myearthquakealert.ui.quakes

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.domain.SeismicCalculator
import com.github.mytv.myearthquakealert.ui.components.IntensityBadge
import com.github.mytv.myearthquakealert.ui.components.agoText
import com.github.mytv.myearthquakealert.ui.components.formatDepth
import com.github.mytv.myearthquakealert.ui.components.formatKm
import com.github.mytv.myearthquakealert.ui.components.formatMagnitude
import com.github.mytv.myearthquakealert.ui.components.rememberNow
import com.github.mytv.myearthquakealert.ui.components.toMarkers
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMap
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMapMode
import com.github.mytv.myearthquakealert.ui.map.EewMapStyle
import com.github.mytv.myearthquakealert.ui.map.IntensityContours
import com.github.mytv.myearthquakealert.ui.map.MapPoint
import com.github.mytv.myearthquakealert.ui.map.MapToolbar
import com.github.mytv.myearthquakealert.ui.map.mapZoomButtons
import com.github.mytv.myearthquakealert.ui.map.rememberEarthquakeMapController
import com.github.mytv.myearthquakealert.ui.theme.EeqNumberStyles
import com.github.mytv.myearthquakealert.ui.theme.EeqNumerals
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.csisColor
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** Contours of [quake] (3–7 度, design §7). */
fun QuakeUi.contours(): IntensityContours = IntensityContours(point, magnitude, depthKm)

/** Within this distance the detail map also frames the user and draws the distance line. */
private const val FRAME_USER_KM = 800.0

/** Detail map height: one pane (with the back button) and side by side (redesign .dmap). */
private val MapHeightSingle = 300.dp
private val MapHeightWide = 380.dp

/**
 * Viewport for a detail map: the outer contour around the epicentre (capped so a great
 * quake does not zoom out to a continent).
 */
fun detailFitPoints(quake: QuakeUi, contours: IntensityContours): List<MapPoint> {
    val outer = (contours.radii.firstOrNull()?.second ?: 40.0).coerceIn(30.0, 450.0)
    return listOf(0.0, 90.0, 180.0, 270.0).map { b ->
        val p = SeismicCalculator.offsetPoint(quake.latitude, quake.longitude, b, outer)
        MapPoint(p.latitude, p.longitude)
    }
}

/** Writes the basemap choice; every map follows the stored setting. */
@Composable
private fun rememberMapStyleSetter(): (EewMapStyle) -> Unit {
    val app = LocalContext.current.applicationContext as? MyEarthQuakeAlertApp
    val scope = rememberCoroutineScope()
    return remember(app, scope) {
        { style: EewMapStyle ->
            scope.launch { app?.settingsRepository?.updateMapStyle(style) }
            Unit
        }
    }
}

/**
 * The detail map: contours, catalogue dots, epicentre, user and the distance between them.
 * The toolbar has 图层 and 我的位置 only, like the overview map (zoom where there is no touch).
 */
@Composable
fun QuakeDetailMap(
    quake: QuakeUi,
    all: List<QuakeUi>,
    user: UserPoint?,
    style: EewMapStyle,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onQuakeClick: ((String) -> Unit)? = null,
    showToolbar: Boolean = true,
) {
    val contours = remember(quake.key) { quake.contours() }
    val frameUser = user != null && (quake.distanceKm ?: Double.MAX_VALUE) < FRAME_USER_KM
    val fit = remember(quake.key, user) {
        val base = detailFitPoints(quake, contours)
        if (frameUser && user != null) base + user.point else base
    }
    val markers = remember(all) { all.toMarkers() }
    val controller = rememberEarthquakeMapController()
    Box(modifier.clipToBounds()) {
        EarthquakeMap(
            style = style,
            mode = EarthquakeMapMode.BROWSE,
            modifier = Modifier.fillMaxSize(),
            userPoint = user?.point,
            interactive = interactive,
            epicenter = quake.point,
            showDistanceLine = frameUser,
            quakes = markers,
            selectedQuakeId = quake.key,
            onQuakeClick = onQuakeClick?.let { click -> { m -> click(m.id) } },
            fitPaddingDp = 24,
            contours = contours,
            markEpicenter = true,
            distanceLabel = quake.distanceKm?.let { stringResource(R.string.ui_km, formatKm(it)) },
            fitPoints = fit,
            touchEnabled = interactive,
            controller = controller,
        )
        if (showToolbar && interactive) {
            MapToolbar(
                style = style,
                onStyleChange = rememberMapStyleSetter(),
                onLocate = user?.let { u -> { controller.animateTo(u.point, 7.0) } },
                controller = controller,
                showZoom = mapZoomButtons(),
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            )
        }
    }
}

/**
 * 地震详情 (redesign VIEWS.detail): full-bleed map, the magnitude as the one large number,
 * place and time, four facts, 你处估计, 估计烈度范围 and 分享. One pane ([showBack]) puts a
 * back button on a 300 dp map; side by side (two panes, hinge, dual screen) the map is 380 dp
 * and there is no back button.
 */
@Composable
fun QuakeDetailPane(
    quake: QuakeUi,
    all: List<QuakeUi>,
    user: UserPoint?,
    style: EewMapStyle,
    showBack: Boolean,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState()),
    ) {
        Box(Modifier.fillMaxWidth().height(if (showBack) MapHeightSingle else MapHeightWide)) {
            QuakeDetailMap(quake, all, user, style, Modifier.fillMaxSize(), onQuakeClick = onSelect)
            if (showBack) MapBackButton(onBack, Modifier.align(Alignment.TopStart).padding(12.dp))
        }
        QuakeDetailBody(
            quake,
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(start = Spacing.page, end = Spacing.page, top = 24.dp, bottom = 36.dp),
        )
    }
}

/** 48 dp round back button floating on the map (redesign .fab.tl). */
@Composable
private fun MapBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
        modifier = modifier.size(48.dp),
    ) {
        IconButton(onClick = hapticClick(onBack), modifier = Modifier.tvFocusHighlight(CircleShape)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.ui_back))
        }
    }
}

@Composable
private fun QuakeDetailBody(quake: QuakeUi, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Row(Modifier.weight(1f)) {
                Text(
                    "M",
                    style = EeqNumerals.small.copy(fontSize = 26.sp, lineHeight = 26.sp),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
                Spacer(Modifier.width(4.dp))
                Text(formatMagnitude(quake.magnitude), style = EeqNumerals.magnitude, color = colors.onSurface, modifier = Modifier.alignByBaseline())
            }
            ReviewTag(quake.reviewed, Modifier.padding(bottom = 8.dp))
        }
        Text(
            quake.location,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
            color = colors.onSurface,
            modifier = Modifier.padding(top = 18.dp, bottom = 4.dp),
        )
        Text(
            detailTime(quake),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 21.sp, fontFeatureSettings = "tnum"),
            color = colors.onSurfaceVariant,
        )
        QuakeFacts(quake, Modifier.padding(top = 28.dp))
        LocalEstimate(quake, Modifier.padding(top = 22.dp))
        ContourRings(quake)
        ShareButton(quake, Modifier.padding(top = 28.dp))
    }
}

/** 正式测定 / 自动测定 (redesign .tag). */
@Composable
private fun ReviewTag(reviewed: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Text(
        stringResource(if (reviewed) R.string.ui_reviewed else R.string.ui_automatic),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
        color = colors.onSurfaceVariant,
        modifier = modifier
            .border(1.dp, colors.outline.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** "11月8日 09:58 发震，3 小时前" / "…，距今 2 天". */
@Composable
private fun detailTime(quake: QuakeUi): String {
    val t = quake.epochMillis ?: return quake.time
    val now = rememberNow()
    val (month, day) = QuakeCatalog.monthDay(t)
    val struck = stringResource(R.string.ui_date_time, month, day, QuakeCatalog.hhmm(quake.time))
    val ago = if (now - t < QuakeCatalog.DAY_MS) {
        agoText(t, quake.time, now)
    } else {
        stringResource(R.string.rd_q_detail_days, ((now - t).toDouble() / QuakeCatalog.DAY_MS).roundToInt())
    }
    return stringResource(R.string.rd_q_detail_time, struck, ago)
}

private class Fact(val label: String, val value: String, val unit: String?, val words: Boolean = false)

/** 深度 · 震中烈度 · 距你 · 你处估计 in a two-column table with hairlines (redesign .facts). */
@Composable
private fun QuakeFacts(quake: QuakeUi, modifier: Modifier = Modifier) {
    val km = "km"
    val degree = stringResource(R.string.ui_degree)
    val facts = buildList {
        add(Fact(stringResource(R.string.ui_param_depth), formatDepth(quake.depthKm), km))
        add(Fact(stringResource(R.string.ui_param_epicentral), quake.intensity.toString(), degree))
        quake.distanceKm?.let { add(Fact(stringResource(R.string.ui_param_distance), formatKm(it), km)) }
        quake.localIntensity?.let { local ->
            add(
                if (local < 1.5) {
                    Fact(stringResource(R.string.ui_param_local), stringResource(R.string.ui_not_felt), null, words = true)
                } else {
                    Fact(stringResource(R.string.ui_param_local), local.roundToInt().toString(), degree)
                },
            )
        }
    }
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier.fillMaxWidth().drawBehind {
            drawLine(line, Offset(0f, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), strokeWidth = 1.dp.toPx())
        },
    ) {
        facts.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                FactCell(row[0], line, end = true, modifier = Modifier.weight(1f).fillMaxHeight())
                if (row.size > 1) {
                    FactCell(row[1], line, end = false, modifier = Modifier.weight(1f).fillMaxHeight())
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FactCell(fact: Fact, line: Color, end: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(line, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), strokeWidth = w)
                if (end) drawLine(line, Offset(size.width - w / 2, 0f), Offset(size.width - w / 2, size.height), strokeWidth = w)
            }
            .padding(top = 14.dp, bottom = 16.dp, start = if (end) 0.dp else 20.dp, end = if (end) 16.dp else 0.dp),
    ) {
        Text(fact.label, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, lineHeight = 18.sp), color = colors.onSurfaceVariant)
        if (fact.words) {
            Text(
                fact.value,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium),
                color = colors.onSurface,
                modifier = Modifier.padding(top = 2.dp),
            )
        } else {
            Row(Modifier.padding(top = 2.dp)) {
                Text(fact.value, style = EeqNumerals.fact, color = colors.onSurface, modifier = Modifier.alignByBaseline())
                if (fact.unit != null) {
                    Text(
                        fact.unit,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.alignByBaseline().padding(start = 3.dp),
                    )
                }
            }
        }
    }
}

/** 你处估计: a 44 dp badge, what it would feel like, and when the waves arrive (redesign .local). */
@Composable
private fun LocalEstimate(quake: QuakeUi, modifier: Modifier = Modifier) {
    val local = quake.localIntensity ?: return
    val distance = quake.distanceKm ?: return
    val colors = MaterialTheme.colorScheme
    val descriptions = stringArrayResource(R.array.ui_intensity_desc)
    val level = local.roundToInt().coerceIn(0, 12)
    val arrival = remember(quake.key, distance) { SeismicCalculator.calcWaveArrival(quake.depthKm, distance) }
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(quakeCardSurface())
            .border(1.dp, colors.outlineVariant, shape)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IntensityBadge(level, size = 44.dp, textStyle = EeqNumberStyles.badge.copy(fontSize = 24.sp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.ui_local_estimate, descriptions.getOrElse(level) { "" }),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
                color = colors.onSurface,
            )
            // Arrival times only matter for shaking you would feel.
            if (local >= 1.5) {
                Text(
                    stringResource(R.string.ui_wave_arrival, arrival.pWaveSeconds.roundToInt(), arrival.sWaveSeconds.roundToInt()),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** 估计烈度范围: one 46 dp row per contour, strongest first (redesign .rings). */
@Composable
private fun ContourRings(quake: QuakeUi) {
    val radii = remember(quake.key) { quake.contours().radii }
    if (radii.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    Text(
        stringResource(R.string.ui_contour_title),
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        color = colors.onSurface,
        modifier = Modifier.padding(top = 32.dp, bottom = 10.dp).semantics { heading() },
    )
    radii.asReversed().forEach { (level, r) ->
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .drawBehind {
                    val w = 1.dp.toPx()
                    drawLine(line, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), strokeWidth = w)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(csisColor(level)))
            Text(
                stringResource(R.string.rd_q_ring_level, level),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.ui_contour_radius, if (r < 10) String.format(Locale.US, "%.1f", r) else formatKm(r)),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontFeatureSettings = "tnum"),
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun shareText(quake: QuakeUi): String {
    val base = stringResource(R.string.ui_share_text, quake.location, formatMagnitude(quake.magnitude), formatDepth(quake.depthKm), quake.time)
    return quake.distanceKm?.let { base + stringResource(R.string.ui_share_distance, formatKm(it)) } ?: base
}

/** 分享: 52 dp outlined button at the end of the details (redesign .btn-o). */
@Composable
private fun ShareButton(quake: QuakeUi, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val text = shareText(quake)
    val title = stringResource(R.string.ui_share)
    OutlinedButton(
        onClick = hapticClick {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, title))
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth().height(52.dp).tvFocusHighlight(RoundedCornerShape(26.dp)),
    ) {
        Icon(Icons.Outlined.IosShare, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.5.sp))
    }
}

/** 双栏未选择: shown in the detail pane before anything is selected. */
@Composable
fun QuakeDetailPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        QuakeListState(painterResource(R.drawable.ic_ui_earthquake), stringResource(R.string.ui_detail_placeholder))
    }
}
