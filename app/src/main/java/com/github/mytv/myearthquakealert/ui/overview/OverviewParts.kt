package com.github.mytv.myearthquakealert.ui.overview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.outlined.CrisisAlert
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.EewEvent
import com.github.mytv.myearthquakealert.data.source.EewSource
import com.github.mytv.myearthquakealert.diagnostics.Diagnostics
import com.github.mytv.myearthquakealert.diagnostics.HealthMetrics
import com.github.mytv.myearthquakealert.diagnostics.SlotStatus
import com.github.mytv.myearthquakealert.domain.SeismicCalculator
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.service.MonitorState
import com.github.mytv.myearthquakealert.ui.components.MapChip
import com.github.mytv.myearthquakealert.ui.components.QuakeRow
import com.github.mytv.myearthquakealert.ui.components.SectionTitle
import com.github.mytv.myearthquakealert.ui.components.StatusShape
import com.github.mytv.myearthquakealert.ui.components.formatMagnitude
import com.github.mytv.myearthquakealert.ui.components.formatSeconds
import com.github.mytv.myearthquakealert.ui.components.formatSignedSeconds
import com.github.mytv.myearthquakealert.ui.components.monitorTexts
import com.github.mytv.myearthquakealert.ui.components.phaseStyle
import com.github.mytv.myearthquakealert.ui.components.toMarkers
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.haptics.appClickable
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.main.LocalShellNavigator
import com.github.mytv.myearthquakealert.ui.main.LocalUserSettings
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMap
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMapMode
import com.github.mytv.myearthquakealert.ui.map.EewMapStyle
import com.github.mytv.myearthquakealert.ui.map.FullScreenMapDialog
import com.github.mytv.myearthquakealert.ui.map.MapToolbar
import com.github.mytv.myearthquakealert.ui.map.rememberEarthquakeMapController
import com.github.mytv.myearthquakealert.ui.navigation.Destination
import com.github.mytv.myearthquakealert.ui.quakes.QuakeCatalog
import com.github.mytv.myearthquakealert.ui.quakes.QuakeUi
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import com.github.mytv.myearthquakealert.ui.quakes.UserPoint
import com.github.mytv.myearthquakealert.ui.theme.EeqNumerals
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.status
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/** "30.64°N 104.04°E". */
fun coordinateText(latitude: Double, longitude: Double): String = String.format(
    Locale.US,
    "%.2f°%s %.2f°%s",
    abs(latitude), if (latitude >= 0) "N" else "S",
    abs(longitude), if (longitude >= 0) "E" else "W",
)

/** "成都市武侯区 · GPS ±35 m" — where distances are measured from, as one line (TV). */
@Composable
fun locationText(user: UserPoint?, resolved: Boolean, metrics: HealthMetrics): String {
    if (user == null) return stringResource(if (resolved) R.string.ui_location_none else R.string.ui_location_pending)
    val place = user.name.ifBlank { coordinateText(user.latitude, user.longitude) }
    return when (user.source) {
        UserPoint.Source.MANUAL -> stringResource(R.string.ui_location_manual, place)
        UserPoint.Source.GPS -> {
            val accuracy = metrics.locationAccuracyM?.takeIf { metrics.locationSource == "gps" }
            if (accuracy != null) stringResource(R.string.ui_location_gps_accuracy, place, accuracy.toInt())
            else stringResource(R.string.ui_location_gps, place)
        }
        UserPoint.Source.NETWORK -> stringResource(R.string.ui_location_network, place)
        UserPoint.Source.IP -> stringResource(R.string.ui_location_ip, place)
    }
}

/** The place and the small quality text after it ("GPS ±35 m", "IP 粗略", "手动", "定位中"). */
@Composable
fun locationParts(user: UserPoint?, resolved: Boolean, metrics: HealthMetrics): Pair<String, String?> {
    if (user == null) {
        return if (resolved) stringResource(R.string.ui_location_none) to null
        else stringResource(R.string.ui_location_pending) to null
    }
    val place = user.name.ifBlank { coordinateText(user.latitude, user.longitude) }
    val quality = when (user.source) {
        UserPoint.Source.MANUAL -> stringResource(R.string.rd_loc_manual)
        UserPoint.Source.GPS -> metrics.locationAccuracyM?.takeIf { metrics.locationSource == "gps" }
            ?.let { stringResource(R.string.rd_loc_gps_accuracy, it.toInt()) }
            ?: stringResource(R.string.rd_loc_gps)
        UserPoint.Source.NETWORK -> stringResource(R.string.rd_loc_network)
        UserPoint.Source.IP -> stringResource(R.string.rd_loc_ip)
    }
    return place to quality
}

/** near_me + place + quality (redesign .loc). */
@Composable
fun LocationLabel(place: String, quality: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.heightIn(min = 36.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.NearMe, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        Text(
            place,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (quality != null) {
            Text(
                quality,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, fontFeatureSettings = "tnum"),
                color = colors.outline,
                maxLines = 1,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** 概览 ⋮ menu (redesign SHEETS.menu): 模拟演练, 切换布局, 关于与更新. */
@Composable
fun OverviewMenu() {
    val nav = LocalShellNavigator.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = hapticClick { open = true }, modifier = Modifier.size(48.dp).tvFocusHighlight(CircleShape)) {
            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.ui_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(18.dp)) {
            listOf(
                Triple(Icons.Outlined.Science, R.string.ui_drill, nav.openDrill),
                Triple(Icons.Outlined.Dashboard, R.string.ui_switch_layout, nav.chooseLayout),
                Triple(Icons.Outlined.SystemUpdate, R.string.ui_about_update, { nav.openSettingsPage("update") }),
            ).forEach { (icon, label, action) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp)) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                    onClick = hapticClick {
                        open = false
                        action()
                    },
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(52.dp).widthIn(min = 208.dp),
                )
            }
        }
    }
}

/**
 * The 56 dp top bar of 概览 (redesign .topbar): no app name — the location with its quality
 * on the left, the ⋮ menu on the right.
 */
@Composable
fun OverviewTopBar(model: OverviewModel, modifier: Modifier = Modifier, startPadding: Dp = 16.dp) {
    val (place, quality) = locationParts(model.quakes.user, model.quakes.locationResolved, model.metrics)
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(start = startPadding, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LocationLabel(place, quality, Modifier.weight(1f))
        OverviewMenu()
    }
}

/** "近 10 天 · 50 次" for the map chip. */
@Composable
fun catalogueChipText(state: QuakesViewModel.UiState, now: Long, withSource: Boolean = false): String? {
    if (!state.hasData) return null
    val days = QuakeCatalog.spanDays(state.all, now)
    return if (withSource) stringResource(R.string.ui_map_chip_source, days, state.all.size)
    else stringResource(R.string.ui_map_chip, days, state.all.size)
}

/** Writes the basemap choice; the maps follow the stored setting. */
@Composable
private fun rememberStyleSetter(): (EewMapStyle) -> Unit {
    val context = LocalContext.current
    val app = context.applicationContext as? MyEarthQuakeAlertApp
    val scope = rememberCoroutineScope()
    return remember(app, scope) { { s: EewMapStyle -> scope.launch { app?.settingsRepository?.updateMapStyle(s) }; Unit } }
}

/**
 * Phone overview map (redesign .mapband): full-bleed, 180 dp, read-only — no drag, zoom or
 * toolbar. A tap anywhere opens the full-screen map; the chip says what the dots are.
 */
@Composable
fun OverviewMapBand(
    quakes: QuakesViewModel.UiState,
    style: EewMapStyle,
    now: Long,
    onOpenQuake: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
) {
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val markers = remember(quakes.all) { quakes.all.toMarkers() }
    val chip = catalogueChipText(quakes, now)
    val openLabel = stringResource(R.string.rd_map_open)
    val user = quakes.user?.point
    // osmdroid draws tiles past its bounds unless the container clips.
    Box(modifier.fillMaxWidth().height(height).clipToBounds()) {
        EarthquakeMap(
            style = style,
            mode = EarthquakeMapMode.BROWSE,
            modifier = Modifier.fillMaxSize(),
            userPoint = user,
            interactive = false,
            quakes = markers,
            maxFitDistanceKm = 2_200.0,
            fitPaddingDp = 28,
            // The overlay below takes every tap; the map itself stays inert.
            touchEnabled = false,
        )
        if (chip != null) {
            MapChip(
                chip,
                icon = Icons.Outlined.History,
                containerColor = cardSurface().copy(alpha = 0.94f),
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 14.dp),
            )
        }
        Surface(
            shape = CircleShape,
            color = cardSurface().copy(alpha = 0.94f),
            shadowElevation = 2.dp,
            modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.OpenInFull, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        // One tap target over the whole band: the map never sees a drag.
        Box(
            Modifier
                .matchParentSize()
                .tvFocusHighlight(RoundedCornerShape(0.dp))
                .appClickable(role = Role.Button, onClickLabel = openLabel) { fullscreen = true }
                .semantics { contentDescription = openLabel },
        )
    }
    if (fullscreen) {
        FullScreenMapDialog(
            style = style,
            onStyleChange = rememberStyleSetter(),
            quakes = quakes.all,
            userPoint = user,
            now = now,
            onOpenQuake = {
                fullscreen = false
                onOpenQuake(it)
            },
            onDismiss = { fullscreen = false },
        )
    }
}

/**
 * The interactive catalogue map of the larger layouts (tablet main area, 双栏 / 书本 end
 * pane, 桌面 upper half): full-bleed, chip at the top left, floating toolbar at the bottom
 * end. Tapping a dot opens that quake.
 */
@Composable
fun OverviewMapPane(
    quakes: QuakesViewModel.UiState,
    style: EewMapStyle,
    now: Long,
    onOpenQuake: (String) -> Unit,
    modifier: Modifier = Modifier,
    chipWithSource: Boolean = false,
    showZoom: Boolean = false,
    verticalToolbar: Boolean = false,
    chipPadding: Dp = 16.dp,
) {
    val controller = rememberEarthquakeMapController()
    val markers = remember(quakes.all) { quakes.all.toMarkers() }
    val chip = catalogueChipText(quakes, now, chipWithSource)
    val user = quakes.user?.point
    Box(modifier.clipToBounds()) {
        EarthquakeMap(
            style = style,
            mode = EarthquakeMapMode.BROWSE,
            modifier = Modifier.fillMaxSize(),
            userPoint = user,
            interactive = true,
            quakes = markers,
            onQuakeClick = { onOpenQuake(it.id) },
            maxFitDistanceKm = 2_200.0,
            fitPaddingDp = 40,
            controller = controller,
        )
        if (chip != null) {
            MapChip(
                chip,
                icon = Icons.Outlined.History,
                containerColor = cardSurface().copy(alpha = 0.94f),
                modifier = Modifier.align(Alignment.TopStart).padding(chipPadding),
            )
        }
        MapToolbar(
            style = style,
            onStyleChange = rememberStyleSetter(),
            onLocate = user?.let { p -> { controller.animateTo(p, 7.0) } },
            controller = controller,
            showZoom = showZoom,
            vertical = verticalToolbar,
            // Lifted above the attribution, which stays in the bottom-right corner.
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 28.dp),
        )
    }
}

/** 最近地震 · 全部 with the newest [count] events as flat rows, or the loading / error / empty state. */
@Composable
fun RecentQuakesSection(
    quakes: QuakesViewModel.UiState,
    now: Long,
    count: Int,
    onOpenQuake: (String) -> Unit,
    onShowAll: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.earthquake_history),
    titlePadding: PaddingValues = PaddingValues(start = Spacing.page, end = 12.dp, top = Spacing.section, bottom = 4.dp),
    horizontalPadding: Dp = Spacing.page,
) {
    Column(modifier.fillMaxWidth()) {
        SectionTitle(title, link = stringResource(R.string.ui_show_all), onLink = onShowAll, contentPadding = titlePadding)
        val recent = quakes.all.take(count)
        val notePadding = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 24.dp)
        when {
            recent.isNotEmpty() -> Column(Modifier.padding(bottom = 16.dp)) {
                recent.forEachIndexed { i, q ->
                    QuakeRow(q, now, showDivider = i < recent.lastIndex, horizontalPadding = horizontalPadding, onClick = { onOpenQuake(q.key) })
                }
            }
            quakes.loading -> Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.Center) {
                @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                LoadingIndicator()
            }
            quakes.error -> Column(notePadding, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.history_load_failed),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = hapticClick(onRetry), modifier = Modifier.tvFocusHighlight()) { Text(stringResource(R.string.retry)) }
            }
            else -> Text(
                stringResource(R.string.no_earthquakes),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = notePadding,
            )
        }
    }
}

/** The catalogue entry a report describes: same place (≤ 80 km), magnitude and time (≤ 10 min). */
internal fun matchCatalogue(report: EewEvent, all: List<QuakeUi>): QuakeUi? {
    val origin = QuakeCatalog.parseTime(report.originTime)
    return all.asSequence()
        .filter { abs(it.magnitude - report.magnitude) <= 1.0 }
        .filter { q -> origin == null || q.epochMillis == null || abs(q.epochMillis - origin) <= 10 * 60_000L }
        .map { it to SeismicCalculator.haversineDistance(report.latitude, report.longitude, it.latitude, it.longitude) }
        .filter { it.second <= 80.0 }
        .minByOrNull { it.second }
        ?.first
}

/**
 * 最近一次预警报文 (redesign .lastrep): the newest early-warning report any source delivered,
 * as one flat row. Opens the matching catalogue entry when there is one (›).
 */
@Composable
fun LastReportSection(
    report: EewEvent?,
    quakes: List<QuakeUi>,
    onOpenQuake: (String) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = Spacing.page,
) {
    val colors = MaterialTheme.colorScheme
    val match = remember(report, quakes) { report?.let { matchCatalogue(it, quakes) } }
    Column(modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.ui_latest_report), contentPadding = PaddingValues(start = horizontalPadding, end = 12.dp, top = Spacing.section, bottom = 4.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    if (match != null) {
                        Modifier.tvFocusHighlight(RoundedCornerShape(16.dp)).appClickable(role = Role.Button) { onOpenQuake(match.key) }
                    } else {
                        Modifier
                    },
                )
                .heightIn(min = 72.dp)
                .padding(start = horizontalPadding, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val alertRed = Color(0xFFE60012)
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (report != null) alertRed.copy(alpha = 0.12f).compositeOver(cardSurface()) else colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (report != null) Icons.Outlined.CrisisAlert else Icons.Outlined.Info,
                    contentDescription = null,
                    tint = if (report != null) alertRed else colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (report == null) {
                    Text(
                        stringResource(R.string.ui_latest_report_none),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    Text(
                        stringResource(R.string.ui_latest_report_title, report.hypocenter, formatMagnitude(report.magnitude)),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(
                            if (report.isFinal) R.string.ui_latest_report_sub_final else R.string.ui_latest_report_sub,
                            EewSource.labelOf(report.source),
                            report.reportNum,
                            report.reportTime.let { if (it.length >= 16) it.substring(5, 16) else it },
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp, fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (match != null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.outline)
            }
        }
    }
}

/** 服务状态 · 诊断 and the compact service card (redesign svcCard()). */
@Composable
fun ServiceStatusSection(
    model: OverviewModel,
    modifier: Modifier = Modifier,
    titlePadding: PaddingValues = PaddingValues(start = Spacing.page, end = 12.dp, top = Spacing.section, bottom = 4.dp),
    cardPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp),
) {
    val nav = LocalShellNavigator.current
    Column(modifier.fillMaxWidth()) {
        SectionTitle(
            stringResource(R.string.ui_service_status),
            link = stringResource(R.string.ui_diagnostics),
            onLink = { nav.open(Destination.DIAGNOSTICS) },
            contentPadding = titlePadding,
        )
        ServiceCard(model.phase, model.monitor, model.metrics, model.now, Modifier.padding(cardPadding))
    }
}

/**
 * Compact service card (redesign .svc): 40 dp phase shape, a title that says whether the
 * service is healthy (已暂停 when paused, not 监测未运行), 24 h availability, the availability
 * strip and three small metrics.
 */
@Composable
fun ServiceCard(phase: MonitorPhase, state: MonitorState, metrics: HealthMetrics, now: Long, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val phaseColor = phaseStyle(phase).container
    val texts = monitorTexts(phase, state, LocalUserSettings.current, now)
    val title = when (phase) {
        MonitorPhase.MONITORING -> stringResource(R.string.rd_svc_ok)
        MonitorPhase.PAUSED -> stringResource(R.string.rd_svc_paused)
        MonitorPhase.OFF -> stringResource(R.string.rd_svc_off)
        else -> texts.title
    }
    val subtitle = metrics.availability24h?.let {
        stringResource(R.string.rd_svc_sub, String.format(Locale.US, "%.1f", it * 100), metrics.reconnects24h)
    } ?: stringResource(R.string.rd_svc_sub_empty)
    val slots by Diagnostics.availability.collectAsStateWithLifecycle()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = phaseColor.copy(alpha = 0.12f).compositeOver(cardSurface()),
    ) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                StatusShape(phase, size = 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
                }
            }
            if (slots.isNotEmpty()) {
                AvailabilityStrip(slots.map { it.status }, Modifier.padding(top = 14.dp).fillMaxWidth().height(16.dp))
            }
            val lastFrame = state.sources.mapNotNull { it.lastFrameAt }.maxOrNull()
            val heartbeat = (lastFrame?.let { now - it } ?: metrics.heartbeatAgeMs)?.takeIf { phase.running }
            Row(Modifier.padding(top = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetric(stringResource(R.string.rd_svc_heartbeat), heartbeat?.let { shortAge(it) }, Modifier.weight(1f))
                MiniMetric(stringResource(R.string.rd_svc_latency), metrics.latencyP95Ms?.let { formatSeconds(it) }, Modifier.weight(1f))
                MiniMetric(stringResource(R.string.rd_svc_clock), metrics.clockOffsetMs?.let { formatSignedSeconds(it) }, Modifier.weight(1f))
            }
        }
    }
}

/** "15 s" / "4 min" / "2 h". */
private fun shortAge(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return when {
        s < 100 -> "$s s"
        s < 3600 -> "${s / 60} min"
        else -> "${s / 3600} h"
    }
}

@Composable
private fun MiniMetric(label: String, value: String?, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value ?: "—", style = EeqNumerals.small, maxLines = 1)
    }
}

/** 24 h availability, one cell per slot (redesign .avail). */
@Composable
private fun AvailabilityStrip(slots: List<SlotStatus>, modifier: Modifier = Modifier) {
    val ok = MaterialTheme.status.ok
    val warn = MaterialTheme.status.warn
    val err = MaterialTheme.colorScheme.error
    val off = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val n = slots.size
        val gap = 1.dp.toPx()
        val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(0.5f)
        slots.forEachIndexed { i, s ->
            val color = when (s) {
                SlotStatus.UP -> ok.copy(alpha = 0.8f)
                SlotStatus.DEGRADED -> warn
                SlotStatus.DOWN -> err
                SlotStatus.OFF -> off
            }
            drawRoundRect(color, Offset(i * (w + gap), 0f), Size(w, size.height), CornerRadius(1.dp.toPx()))
        }
    }
}
