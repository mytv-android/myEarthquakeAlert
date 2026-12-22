@file:OptIn(ExperimentalComposeUiApi::class)

package com.github.mytv.myearthquakealert.ui.tv

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.mytv.myearthquakealert.BuildConfig
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.diagnostics.Diagnostics
import com.github.mytv.myearthquakealert.service.DeliveryChecks
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.service.MonitorStatus
import com.github.mytv.myearthquakealert.ui.about.AboutViewModel
import com.github.mytv.myearthquakealert.ui.about.displayVersion
import com.github.mytv.myearthquakealert.ui.adaptive.LocalResolvedLayout
import com.github.mytv.myearthquakealert.ui.adaptive.SessionLayout
import com.github.mytv.myearthquakealert.ui.adaptive.requestFocusSettled
import com.github.mytv.myearthquakealert.ui.components.effectivePhase
import com.github.mytv.myearthquakealert.ui.components.monitorTexts
import com.github.mytv.myearthquakealert.ui.main.LocalShellNavigator
import com.github.mytv.myearthquakealert.ui.main.LocalUserSettings
import com.github.mytv.myearthquakealert.ui.navigation.Destination
import com.github.mytv.myearthquakealert.ui.settings.AboutPage
import com.github.mytv.myearthquakealert.ui.settings.BootPage
import com.github.mytv.myearthquakealert.ui.settings.LayoutPage
import com.github.mytv.myearthquakealert.ui.settings.LocationPage
import com.github.mytv.myearthquakealert.ui.settings.MapSettingsPage
import com.github.mytv.myearthquakealert.ui.settings.MonitorPage
import com.github.mytv.myearthquakealert.ui.settings.PauseSheet
import com.github.mytv.myearthquakealert.ui.settings.SettingsActions
import com.github.mytv.myearthquakealert.ui.settings.SettingsDialog
import com.github.mytv.myearthquakealert.ui.settings.SettingsEnv
import com.github.mytv.myearthquakealert.ui.settings.SettingsPage
import com.github.mytv.myearthquakealert.ui.settings.SoundPage
import com.github.mytv.myearthquakealert.ui.settings.SourcesPage
import com.github.mytv.myearthquakealert.ui.settings.ThemeSheet
import com.github.mytv.myearthquakealert.ui.settings.ThresholdsPage
import com.github.mytv.myearthquakealert.ui.settings.UpdatePage
import com.github.mytv.myearthquakealert.ui.settings.components.rememberFormats
import com.github.mytv.myearthquakealert.ui.settings.layoutSummary
import com.github.mytv.myearthquakealert.ui.settings.mapStyleLabel
import com.github.mytv.myearthquakealert.ui.settings.soundSummary
import com.github.mytv.myearthquakealert.ui.settings.thresholdsSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.github.mytv.myearthquakealert.ui.settings.components.rememberNow as rememberSettingsNow

/**
 * Entries of the 设置 tab's list (redesign KINDS.tv, .tvs-l): the redesign's seven —
 * 后台监测, 数据源, 预警条件, 声音与操作, 界面布局, 诊断, 关于与更新 — plus 地图与离线地图 and
 * 模拟演练, which the TV would otherwise lose. 模拟演练 is an action: OK opens the drill sheet.
 */
private enum class TvSettingsEntry(val page: SettingsPage?) {
    MONITOR(SettingsPage.MONITOR),
    SOURCES(SettingsPage.SOURCES),
    THRESHOLDS(SettingsPage.THRESHOLDS),
    SOUND(SettingsPage.SOUND),
    MAP(SettingsPage.MAPSET),
    LAYOUT(SettingsPage.LAYOUT),
    DIAGNOSTICS(null),
    HARNESS(null),
    DRILL(null),
    UPDATE(SettingsPage.UPDATE),
}

/** The list entry a page belongs to (开机自动启动 under 后台监测, licences under 关于与更新). */
private fun entryOf(page: SettingsPage): TvSettingsEntry? =
    TvSettingsEntry.entries.firstOrNull { it.page == page } ?: when (page) {
        SettingsPage.BOOT -> TvSettingsEntry.MONITOR
        SettingsPage.ABOUT -> TvSettingsEntry.UPDATE
        else -> null
    }

/** A requested page with the pages it sits under ("boot" → 后台监测 › 开机自动启动). */
private fun stackFor(page: SettingsPage): List<SettingsPage> = when (page) {
    SettingsPage.BOOT -> listOf(SettingsPage.MONITOR, SettingsPage.BOOT)
    SettingsPage.ABOUT -> listOf(SettingsPage.UPDATE, SettingsPage.ABOUT)
    else -> listOf(page)
}

/** The content pane shows the phone pages at 90 % (redesign .tvs-d zoom .9) next to TV type. */
private const val PANE_ZOOM = 0.9f

/**
 * 电视 · 设置 (redesign KINDS.tv, tab settings): a 240 dp list on the left, the settings
 * page — the same pages as on the phone — on the right. The page follows the focus in the
 * list; OK (or →) moves into the page, back returns to the list, then to 概览. 诊断 is an
 * entry here ([diagnosticsOpen]; [diagnostics] renders it). [openPage] opens a requested
 * page once ("update" from 发现新版本).
 */
@Composable
internal fun TvSettings(
    diagnosticsOpen: Boolean,
    openPage: String?,
    onNavigate: (Destination) -> Unit,
    diagnostics: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val env = rememberTvSettingsEnv()
    val nav = LocalShellNavigator.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var stackKeys by rememberSaveable { mutableStateOf(SettingsPage.MONITOR.key) }
    val stack = remember(stackKeys) {
        stackKeys.split(',').mapNotNull { SettingsPage.fromKey(it) }.ifEmpty { listOf(SettingsPage.MONITOR) }
    }
    val page = stack.last()
    val selected = if (diagnosticsOpen) TvSettingsEntry.DIAGNOSTICS else entryOf(stack.first())
    val requesters = remember { TvSettingsEntry.entries.associateWith { FocusRequester() } }
    val paneFocus = remember { FocusRequester() }
    var paneFocused by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    var refocusJob by remember { mutableStateOf<Job?>(null) }

    fun setStack(pages: List<SettingsPage>) {
        stackKeys = pages.joinToString(",") { it.key }
    }
    val listFocused = remember { mutableStateOf(false) }
    val paneHasFocus = remember { mutableStateOf(false) }
    // The focused row of a page that is replaced goes with it: carry the focus over.
    fun refocus(target: FocusRequester, settled: () -> Boolean) {
        refocusJob?.cancel()
        refocusJob = scope.launch {
            target.requestFocusSettled(
                isFocused = settled,
                cancelled = { !isActive },
            )
        }
    }
    val push: (SettingsPage) -> Unit = { next ->
        setStack(stack + next)
        refocus(paneFocus) { paneHasFocus.value }
    }
    val pop: () -> Unit = {
        refocusJob?.cancel()
        setStack(stack.dropLast(1))
        if (paneFocused) refocus(paneFocus) { paneHasFocus.value }
    }

    var handledOpenPage by rememberSaveable { mutableStateOf<String?>(null) }
    // A cleared request re-arms the page, so the same page can be requested again later.
    SideEffect { if (openPage == null) handledOpenPage = null }
    LaunchedEffect(openPage) {
        if (openPage != null && openPage != handledOpenPage) {
            handledOpenPage = openPage
            SettingsPage.fromKey(openPage)?.let { setStack(stackFor(it)) }
        }
    }

    val autoFocus = LocalTvAutoFocus.current
    LaunchedEffect(Unit) {
        if (autoFocus) selected?.let { refocus(requesters.getValue(it)) { listFocused.value } }
    }

    // Back: out of a pushed page first, then from the page to the list (then the shell: 概览).
    BackHandler(enabled = paneFocused) {
        refocusJob?.cancel()
        selected?.let { runCatching { requesters.getValue(it).requestFocus() } }
    }
    BackHandler(enabled = stack.size > 1 && !diagnosticsOpen, onBack = pop)

    Row(
        modifier.onPreviewKeyEvent {
            refocusJob?.cancel()
            false
        },
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            Modifier
                .width(240.dp)
                .fillMaxHeight()
                .onFocusChanged { listFocused.value = it.hasFocus }
                .focusRestorer(selected?.let { requesters.getValue(it) } ?: FocusRequester.Default)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TvSettingsEntry.entries.forEach { entry ->
                EntryRow(
                    title = entryTitle(entry),
                    summary = entrySummary(entry, env),
                    selected = entry == selected,
                    focusRequester = requesters.getValue(entry),
                    onFocus = {
                        when {
                            entry == TvSettingsEntry.DIAGNOSTICS -> if (!diagnosticsOpen) onNavigate(Destination.DIAGNOSTICS)
                            entry.page != null && entry != selected -> {
                                if (diagnosticsOpen) onNavigate(Destination.SETTINGS)
                                setStack(listOf(entry.page))
                            }
                        }
                    },
                    onClick = {
                        when (entry) {
                            TvSettingsEntry.DRILL -> nav.openDrill()
                            TvSettingsEntry.HARNESS -> nav.openHarness()
                            else -> focusManager.moveFocus(FocusDirection.Right)
                        }
                    },
                )
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .onFocusChanged {
                    paneFocused = it.hasFocus
                    paneHasFocus.value = it.hasFocus
                }
                .focusRequester(paneFocus)
                .focusGroup(),
        ) {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * PANE_ZOOM, density.fontScale)) {
                if (diagnosticsOpen) {
                    diagnostics()
                } else {
                    key(page) {
                        TvSettingsPage(
                            page = page,
                            env = env,
                            onBack = if (stack.size > 1) pop else null,
                            onOpenPage = push,
                            onOpenDiagnostics = {
                                onNavigate(Destination.DIAGNOSTICS)
                                refocus(requesters.getValue(TvSettingsEntry.DIAGNOSTICS)) { listFocused.value }
                            },
                            onShowDialog = { dialog = it },
                        )
                    }
                }
            }
            SnackbarHost(
                hostState = env.actions.notices,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).widthIn(max = 560.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        }
    }

    TvSettingsDialogs(dialog = dialog, env = env, onDismiss = { dialog = null })
}

/** .tvs-l row: title over a one-line summary; focused inverted, selected (focus elsewhere) tinted. */
@Composable
private fun EntryRow(
    title: String,
    summary: String,
    selected: Boolean,
    focusRequester: FocusRequester,
    onFocus: () -> Unit,
    onClick: () -> Unit,
) {
    TvSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        container = if (selected) TvColors.Selected else Color.Transparent,
        content = if (selected) TvColors.Ink else TvColors.Ink2,
        focusRequester = focusRequester,
        onFocus = onFocus,
    ) { focused ->
        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(title, style = tvText(17f, FontWeight.Medium, 1.3f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                summary,
                style = tvText(12.5f),
                color = if (focused) TvColors.OnFocusMuted else TvColors.Faint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun entryTitle(entry: TvSettingsEntry): String = stringResource(
    when (entry) {
        TvSettingsEntry.MONITOR -> R.string.pg_monitor_page
        TvSettingsEntry.SOURCES -> R.string.pg_sources
        TvSettingsEntry.THRESHOLDS -> R.string.rs_thresholds
        TvSettingsEntry.SOUND -> R.string.pg_group_sound
        TvSettingsEntry.MAP -> R.string.rs_mapset
        TvSettingsEntry.LAYOUT -> R.string.pg_layout
        TvSettingsEntry.DIAGNOSTICS -> R.string.pg_diagnostics
        TvSettingsEntry.HARNESS -> R.string.harness_settings_title
        TvSettingsEntry.DRILL -> R.string.pg_drill_title
        TvSettingsEntry.UPDATE -> R.string.pg_about_update
    },
)

/** The grey line under an entry (redesign: 监测中 / 3 路 / 自动 · 电视 / 服务正常 / 1.0.16). */
@Composable
private fun entrySummary(entry: TvSettingsEntry, env: SettingsEnv): String {
    val settings = env.settings
    return when (entry) {
        TvSettingsEntry.MONITOR, TvSettingsEntry.DIAGNOSTICS -> {
            val phase = effectivePhase(env.monitor, settings, env.now)
            val texts = monitorTexts(phase, env.monitor, settings, env.now)
            when {
                entry == TvSettingsEntry.MONITOR -> texts.short
                phase == MonitorPhase.MONITORING -> stringResource(R.string.pg_diag_ok)
                else -> texts.title
            }
        }
        TvSettingsEntry.SOURCES -> stringResource(R.string.rd_tv_sources, settings.enabledSources.size)
        TvSettingsEntry.THRESHOLDS -> thresholdsSummary(settings)
        TvSettingsEntry.SOUND -> soundSummary(settings)
        TvSettingsEntry.MAP -> mapStyleLabel(settings.mapStyle)
        TvSettingsEntry.LAYOUT -> {
            val session by SessionLayout.override.collectAsStateWithLifecycle()
            layoutSummary(settings, env.layout, session)
        }
        TvSettingsEntry.DRILL -> stringResource(R.string.pg_drill_summary)
        TvSettingsEntry.HARNESS -> stringResource(R.string.harness_settings_summary)
        TvSettingsEntry.UPDATE -> {
            val state by env.updateViewModel.updateState.collectAsStateWithLifecycle()
            val known by env.updateViewModel.knownUpdate.collectAsStateWithLifecycle()
            val newVersion = (state as? AboutViewModel.UpdateState.Available)?.updateInfo?.let { displayVersion(it.versionName, it.versionCode) }
                ?: known?.let { displayVersion(it.versionName, it.versionCode) }
            if (newVersion != null) {
                stringResource(R.string.rd_tv_update_new, newVersion)
            } else {
                displayVersion(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())
            }
        }
    }
}

/** The settings page itself, as the phone shows it (its back arrow only on pushed pages). */
@Composable
private fun TvSettingsPage(
    page: SettingsPage,
    env: SettingsEnv,
    onBack: (() -> Unit)?,
    onOpenPage: (SettingsPage) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onShowDialog: (SettingsDialog) -> Unit,
) {
    when (page) {
        SettingsPage.MONITOR -> MonitorPage(env, onBack, onOpenPage, onOpenDiagnostics, onShowDialog)
        SettingsPage.BOOT -> BootPage(env, onBack)
        SettingsPage.SOURCES -> SourcesPage(env, onBack)
        SettingsPage.THRESHOLDS -> ThresholdsPage(env, onBack)
        SettingsPage.SOUND -> SoundPage(env, onBack)
        SettingsPage.MAPSET -> MapSettingsPage(env, onBack)
        SettingsPage.LOCATION -> LocationPage(env, onBack)
        SettingsPage.LAYOUT -> LayoutPage(env, onBack)
        SettingsPage.UPDATE -> UpdatePage(env, onBack, onOpenAbout = { onOpenPage(SettingsPage.ABOUT) })
        SettingsPage.ABOUT -> AboutPage(env, onBack)
    }
}

/** Sheets the pages ask for; switching monitoring on asks the TV start check. */
@Composable
private fun TvSettingsDialogs(dialog: SettingsDialog?, env: SettingsEnv, onDismiss: () -> Unit) {
    val actions = env.actions
    when (dialog) {
        null -> Unit
        SettingsDialog.START_CHECK -> TvPreflightDialog(
            missing = env.missing,
            locationAuto = env.settings.locationMode == LocationMode.AUTO,
            bootStart = env.settings.bootStart,
            onFix = actions::fix,
            onBootStartChange = { on -> actions.edit { updateBootStart(on) } },
            onConfirm = {
                actions.startMonitoring()
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        SettingsDialog.PAUSE_OR_OFF, SettingsDialog.PAUSE -> PauseSheet(
            formats = env.formats,
            now = env.now,
            pausedUntil = env.pauseUntil,
            includeOff = dialog == SettingsDialog.PAUSE_OR_OFF,
            onPause = actions::pause,
            onResume = actions::resume,
            onTurnOff = actions::stopMonitoring,
            onDismiss = onDismiss,
        )
        SettingsDialog.THEME -> ThemeSheet(
            selected = env.settings.themeMode,
            onSelect = { mode ->
                actions.edit { updateThemeMode(mode) }
                onDismiss()
            },
            onDismiss = onDismiss,
        )
    }
}

/** What the settings pages render, collected the way SettingsScreen collects it. */
@Composable
private fun rememberTvSettingsEnv(): SettingsEnv {
    val context = LocalContext.current
    val settings = LocalUserSettings.current
    val monitor by MonitorStatus.state.collectAsStateWithLifecycle()
    val metrics by Diagnostics.metrics.collectAsStateWithLifecycle()
    val log by Diagnostics.log.collectAsStateWithLifecycle()
    val layout = LocalResolvedLayout.current
    val formats = rememberFormats()
    val now = rememberSettingsNow()
    val scope = rememberCoroutineScope()
    val notices = remember { SnackbarHostState() }

    var missing by remember { mutableStateOf(DeliveryChecks.missing(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        missing = DeliveryChecks.missing(context)
        DeliveryChecks.refresh(context)
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        missing = DeliveryChecks.missing(context)
        DeliveryChecks.refresh(context)
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        missing = DeliveryChecks.missing(context)
        DeliveryChecks.refresh(context)
    }
    val actions = remember(context, scope) {
        SettingsActions(
            context = context,
            scope = scope,
            requestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    DeliveryChecks.fix(context, DeliveryRequirement.NOTIFICATIONS)
                }
            },
            requestLocationPermission = {
                locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            notices = notices,
        )
    }
    // The same instance as SettingsScreen's, so the update state carries over between layouts.
    val updateViewModel: AboutViewModel = viewModel(key = "settings-update", factory = AboutViewModel.factory(context))
    LaunchedEffect(settings.updateAutoCheck) { updateViewModel.autoCheckIfDue(settings.updateAutoCheck) }

    return SettingsEnv(settings, monitor, metrics, log, missing, layout, now, formats, actions, updateViewModel)
}
