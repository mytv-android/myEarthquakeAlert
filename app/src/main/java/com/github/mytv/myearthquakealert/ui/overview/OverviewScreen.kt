package com.github.mytv.myearthquakealert.ui.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.data.repository.UserSettings
import com.github.mytv.myearthquakealert.diagnostics.Diagnostics
import com.github.mytv.myearthquakealert.diagnostics.HealthMetrics
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.service.MonitorState
import com.github.mytv.myearthquakealert.service.MonitorStatus
import com.github.mytv.myearthquakealert.ui.adaptive.HingeSplitRow
import com.github.mytv.myearthquakealert.ui.components.effectivePhase
import com.github.mytv.myearthquakealert.ui.components.rememberNow
import com.github.mytv.myearthquakealert.ui.main.LocalShellNavigator
import com.github.mytv.myearthquakealert.ui.main.LocalUserSettings
import com.github.mytv.myearthquakealert.ui.map.mapZoomButtons
import com.github.mytv.myearthquakealert.ui.navigation.Destination
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import com.github.mytv.myearthquakealert.ui.theme.Spacing

/** Everything the overview renders, collected once per screen. */
@Immutable
data class OverviewModel(
    val settings: UserSettings,
    val monitor: MonitorState,
    val metrics: HealthMetrics,
    val quakes: QuakesViewModel.UiState,
    val now: Long,
    val phase: MonitorPhase,
)

@Composable
fun collectOverviewModel(vm: QuakesViewModel): OverviewModel {
    val settings = LocalUserSettings.current
    val monitor by MonitorStatus.state.collectAsStateWithLifecycle()
    val metrics by Diagnostics.metrics.collectAsStateWithLifecycle()
    val quakes by vm.state.collectAsStateWithLifecycle()
    val now = rememberNow()
    return OverviewModel(settings, monitor, metrics, quakes, now, effectivePhase(monitor, settings, now))
}

private enum class MonitorSheet { NONE, PREFLIGHT, PAUSE }

/**
 * The hero wired to the service commands. The switch turns on through the preflight (开启
 * 后台监测) when something is missing, resumes when paused, and asks 暂停或关闭 (with 完全关闭)
 * before turning a running service off. 去授权 opens 设置 › 后台监测, where the delivery checks
 * live.
 */
@Composable
fun MonitorPanel(
    model: OverviewModel,
    actions: MonitorActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = Spacing.page, end = Spacing.page, top = 6.dp, bottom = Spacing.section),
) {
    val nav = LocalShellNavigator.current
    var sheet by rememberSaveable { mutableStateOf(MonitorSheet.NONE) }
    val missing = model.monitor.missing
    val locationAuto = model.settings.locationMode == LocationMode.AUTO
    MonitorHero(
        phase = model.phase,
        state = model.monitor,
        settings = model.settings,
        metrics = model.metrics,
        onSwitch = { on ->
            when {
                !on -> sheet = MonitorSheet.PAUSE
                model.phase == MonitorPhase.PAUSED -> actions.resume()
                preflightRequirements(missing, locationAuto).any { it in missing } -> sheet = MonitorSheet.PREFLIGHT
                else -> actions.turnOn()
            }
        },
        onResume = actions::resume,
        onDiagnostics = { nav.open(Destination.DIAGNOSTICS) },
        onFix = { nav.openSettingsPage("monitor") },
        modifier = modifier,
        contentPadding = contentPadding,
    )
    when (sheet) {
        MonitorSheet.PREFLIGHT -> PreflightSheet(
            missing = missing,
            bootStart = model.settings.bootStart,
            onFix = actions::fix,
            onBootStartChange = actions::setBootStart,
            onConfirm = {
                actions.turnOn()
                sheet = MonitorSheet.NONE
            },
            onDismiss = { sheet = MonitorSheet.NONE },
            locationAuto = locationAuto,
        )
        MonitorSheet.PAUSE -> PauseSheet(
            now = model.now,
            onPause = {
                actions.pause(it)
                sheet = MonitorSheet.NONE
            },
            onTurnOff = {
                actions.turnOff()
                sheet = MonitorSheet.NONE
            },
            onDismiss = { sheet = MonitorSheet.NONE },
        )
        MonitorSheet.NONE -> Unit
    }
}

/** How the overview arranges itself for the current layout. */
enum class OverviewVariant {
    /** Single column (手机, 双屏只用一块屏). */
    PHONE,
    /** 双屏 start screen: the phone column without 最近地震, which moves to the companion screen. */
    DUAL,
    /** 双栏 (600–840 dp, landscape phone): status and list | map, split in the middle. */
    MEDIUM,
    /** Map main area + 400 dp side pane (≥ 840 dp). */
    TABLET,
    /** 书本: status and list | map, split at the fold. */
    BOOK,
    /** 桌面 lower half: status and the newest quakes (the map is on the upper half). */
    TABLETOP,
}

@Composable
fun OverviewScreen(
    vm: QuakesViewModel,
    actions: MonitorActions,
    variant: OverviewVariant,
    modifier: Modifier = Modifier,
    hinge: Rect? = null,
) {
    val model = collectOverviewModel(vm)
    when (variant) {
        OverviewVariant.PHONE -> PhoneOverview(model, vm, actions, modifier, withRecent = true)
        OverviewVariant.DUAL -> PhoneOverview(model, vm, actions, modifier, withRecent = false)
        OverviewVariant.MEDIUM -> TwoPaneOverview(model, vm, actions, modifier, hinge = null)
        OverviewVariant.BOOK -> TwoPaneOverview(model, vm, actions, modifier, hinge = hinge)
        OverviewVariant.TABLET -> TabletOverview(model, vm, actions, modifier)
        OverviewVariant.TABLETOP -> TabletopOverview(model, vm, actions, modifier)
    }
}

/** The scrolling page column every overview pane uses. */
@Composable
private fun PageColumn(modifier: Modifier, insets: WindowInsets, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(insets)
            .verticalScroll(rememberScrollState()),
        content = content,
    )
}

/**
 * 手机 (redesign VIEWS.overview): top bar, the status as the page header, the read-only map
 * band, 最近地震 and 最近一次预警报文. [withRecent] = false on the 双屏 start screen.
 */
@Composable
private fun PhoneOverview(model: OverviewModel, vm: QuakesViewModel, actions: MonitorActions, modifier: Modifier, withRecent: Boolean) {
    val nav = LocalShellNavigator.current
    PageColumn(modifier, WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)) {
        OverviewTopBar(model)
        MonitorPanel(model, actions)
        OverviewMapBand(
            quakes = model.quakes,
            style = model.settings.mapStyle,
            now = model.now,
            onOpenQuake = nav.openQuake,
        )
        if (withRecent) {
            RecentQuakesSection(model.quakes, model.now, count = 5, onOpenQuake = nav.openQuake, onShowAll = { nav.open(Destination.QUAKES) }, onRetry = vm::refresh)
        }
        if (model.phase != MonitorPhase.OFF) {
            LastReportSection(model.monitor.latestReport, model.quakes.all, nav.openQuake)
        }
        Spacer(Modifier.height(20.dp))
    }
}

/**
 * 双栏 / 书本 (redesign KINDS.foldbook): the overview column on the start pane and the
 * catalogue map on the end pane; split at [hinge] when given, in the middle otherwise.
 */
@Composable
private fun TwoPaneOverview(model: OverviewModel, vm: QuakesViewModel, actions: MonitorActions, modifier: Modifier, hinge: Rect?) {
    val nav = LocalShellNavigator.current
    val start: @Composable () -> Unit = {
        PageColumn(Modifier, WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom)) {
            OverviewTopBar(model, startPadding = 20.dp)
            MonitorPanel(model, actions)
            RecentQuakesSection(model.quakes, model.now, count = 5, onOpenQuake = nav.openQuake, onShowAll = { nav.open(Destination.QUAKES) }, onRetry = vm::refresh)
            if (model.phase != MonitorPhase.OFF) {
                LastReportSection(model.monitor.latestReport, model.quakes.all, nav.openQuake)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    val end: @Composable () -> Unit = {
        OverviewMapPane(
            quakes = model.quakes,
            style = model.settings.mapStyle,
            now = model.now,
            onOpenQuake = nav.openQuake,
            showZoom = mapZoomButtons(),
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End)),
        )
    }
    if (hinge != null) {
        HingeSplitRow(hinge = hinge, modifier = modifier.fillMaxSize(), start = start, end = end)
    } else {
        Row(modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { start() }
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.weight(1f)) { end() }
        }
    }
}

/**
 * 平板 (redesign KINDS.tablet): the map fills the main area with its toolbar stacked in the
 * bottom-right corner (zoom kept for keyboard and mouse); the 400 dp side pane holds the
 * status, 最近地震, the latest report and 服务状态.
 */
@Composable
private fun TabletOverview(model: OverviewModel, vm: QuakesViewModel, actions: MonitorActions, modifier: Modifier) {
    val nav = LocalShellNavigator.current
    Row(modifier.fillMaxSize()) {
        OverviewMapPane(
            quakes = model.quakes,
            style = model.settings.mapStyle,
            now = model.now,
            onOpenQuake = nav.openQuake,
            chipWithSource = true,
            showZoom = mapZoomButtons(largeLayout = true),
            verticalToolbar = true,
            chipPadding = 20.dp,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom)),
        )
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SidePane(Modifier.width(SIDE_PANE_WIDTH)) {
            OverviewTopBar(model, startPadding = 22.dp)
            MonitorPanel(model, actions, contentPadding = PaddingValues(start = Spacing.section, end = Spacing.section, top = 6.dp, bottom = 24.dp))
            RecentQuakesSection(model.quakes, model.now, count = 5, onOpenQuake = nav.openQuake, onShowAll = { nav.open(Destination.QUAKES) }, onRetry = vm::refresh)
            if (model.phase != MonitorPhase.OFF) {
                LastReportSection(model.monitor.latestReport, model.quakes.all, nav.openQuake)
            }
            ServiceStatusSection(model, cardPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = Spacing.section))
        }
    }
}

/** 桌面 lower half (redesign KINDS.foldtable): the status, then the three newest quakes. */
@Composable
private fun TabletopOverview(model: OverviewModel, vm: QuakesViewModel, actions: MonitorActions, modifier: Modifier) {
    val nav = LocalShellNavigator.current
    PageColumn(modifier, WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)) {
        MonitorPanel(model, actions, contentPadding = PaddingValues(start = Spacing.page, end = Spacing.page, top = 20.dp, bottom = Spacing.section))
        RecentQuakesSection(
            model.quakes, model.now, count = 3, onOpenQuake = nav.openQuake, onShowAll = { nav.open(Destination.QUAKES) }, onRetry = vm::refresh,
            titlePadding = PaddingValues(start = Spacing.page, end = 12.dp, bottom = 4.dp),
        )
    }
}

/** Width of the tablet side pane (redesign .tb-pane). */
val SIDE_PANE_WIDTH: Dp = Spacing.sidePane

/** Scrolling column for side panes and companion screens. */
@Composable
fun SidePane(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom))
            .verticalScroll(rememberScrollState()),
        content = content,
    )
}

/**
 * 双屏 end screen next to the overview (redesign KINDS.dual): no repeated title — 最近地震
 * and the compact 服务状态 card.
 */
@Composable
fun OverviewCompanion(vm: QuakesViewModel, modifier: Modifier = Modifier) {
    val nav = LocalShellNavigator.current
    val model = collectOverviewModel(vm)
    SidePane(modifier.fillMaxWidth()) {
        RecentQuakesSection(
            model.quakes, model.now, count = 6, onOpenQuake = nav.openQuake, onShowAll = { nav.open(Destination.QUAKES) }, onRetry = vm::refresh,
            titlePadding = PaddingValues(start = Spacing.page, end = 12.dp, top = 20.dp, bottom = 4.dp),
        )
        ServiceStatusSection(model)
        Spacer(Modifier.height(24.dp))
    }
}
