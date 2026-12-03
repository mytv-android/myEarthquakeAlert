@file:OptIn(ExperimentalComposeUiApi::class)

package com.github.mytv.myearthquakealert.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.ui.components.StatusShape
import com.github.mytv.myearthquakealert.ui.components.agoText
import com.github.mytv.myearthquakealert.ui.components.formatMagnitude
import com.github.mytv.myearthquakealert.ui.components.monitorTexts
import com.github.mytv.myearthquakealert.ui.components.toMarkers
import com.github.mytv.myearthquakealert.ui.main.LocalShellNavigator
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMap
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMapMode
import com.github.mytv.myearthquakealert.ui.navigation.Destination
import com.github.mytv.myearthquakealert.ui.overview.MonitorActions
import com.github.mytv.myearthquakealert.ui.overview.catalogueChipText
import com.github.mytv.myearthquakealert.ui.overview.collectOverviewModel
import com.github.mytv.myearthquakealert.ui.quakes.QuakeUi
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import java.util.Locale

/** Number of quake cards along the bottom (.tv-cards). */
private const val RECENT_CARDS = 5

/**
 * 电视 · 概览 (redesign KINDS.tv): the catalogue map fills the screen, darkened on the left
 * and along the bottom so the text stays readable. The status block is itself a focus
 * item: OK opens 诊断 while running, resumes when paused, asks the start check (开启检查)
 * when off and the delivery check when limited. Below, the five newest quakes; the focused
 * card is lifted and inverted and its quake is marked on the map.
 */
@Composable
fun TvHome(vm: QuakesViewModel, actions: MonitorActions, modifier: Modifier = Modifier) {
    val model = collectOverviewModel(vm)
    val nav = LocalShellNavigator.current
    val texts = monitorTexts(model.phase, model.monitor, model.settings, model.now)
    val recent = model.quakes.all.take(RECENT_CARDS)
    val markers = remember(model.quakes.all) { model.quakes.all.toMarkers() }
    var focusedKey by remember { mutableStateOf<String?>(null) }
    var preflight by rememberSaveable { mutableStateOf(false) }

    val statusFocus = remember { FocusRequester() }
    val firstCardFocus = remember { FocusRequester() }
    val autoFocus = LocalTvAutoFocus.current
    var focusDone by remember { mutableStateOf(!autoFocus) }
    var statusFocused by remember { mutableStateOf(false) }
    var waitingOnStatus by remember { mutableStateOf(false) }
    var userInteracted by remember { mutableStateOf(false) }
    LaunchedEffect(recent.isNotEmpty()) {
        if (focusDone || userInteracted) return@LaunchedEffect
        // Focus starts on the newest quake (redesign), or on the status while the catalogue
        // loads — moving on to the first card when it arrives, unless the user took focus.
        if (recent.isEmpty()) {
            waitingOnStatus = runCatching { statusFocus.requestFocus() }.isSuccess
        } else {
            if (!userInteracted && (!waitingOnStatus || statusFocused)) {
                runCatching { firstCardFocus.requestFocus() }
            }
            focusDone = true
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(TvColors.Map)
            .onPreviewKeyEvent {
                userInteracted = true
                false
            },
    ) {
        EarthquakeMap(
            style = model.settings.mapStyle,
            mode = EarthquakeMapMode.BROWSE,
            modifier = Modifier.fillMaxSize(),
            userPoint = model.quakes.user?.point,
            interactive = false,
            quakes = markers,
            selectedQuakeId = focusedKey,
            maxFitDistanceKm = 2_200.0,
            fitPaddingDp = 72,
            darkTiles = true,
            touchEnabled = false,
            showOfflineChip = false,
            attributionAlignment = Alignment.BottomStart,
        )
        // .tv-scrim: dark to the left (status) and along the bottom (cards).
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to TvColors.Scrim.copy(alpha = 0.95f),
                    0.34f to TvColors.Scrim.copy(alpha = 0.74f),
                    0.66f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.56f to Color.Transparent,
                    1f to TvColors.Scrim.copy(alpha = 0.94f),
                ),
            ),
        )

        TvStatus(
            phase = model.phase,
            title = texts.title,
            subtitle = if (model.phase == MonitorPhase.MONITORING) {
                model.metrics.availability24h?.let {
                    stringResource(R.string.ui_tv_on_sub, model.monitor.sources.size.coerceAtLeast(1), String.format(Locale.US, "%.1f", it * 100))
                } ?: texts.subtitle
            } else {
                texts.subtitle
            },
            okLabel = stringResource(
                when (model.phase) {
                    MonitorPhase.OFF -> R.string.ui_turn_on
                    MonitorPhase.PAUSED -> R.string.rd_tv_ok_resume
                    MonitorPhase.LIMITED -> R.string.ui_preflight_title_fix
                    else -> R.string.rd_tv_ok_diagnostics
                },
            ),
            onClick = {
                when (model.phase) {
                    MonitorPhase.OFF, MonitorPhase.LIMITED -> preflight = true
                    MonitorPhase.PAUSED -> actions.resume()
                    else -> nav.open(Destination.DIAGNOSTICS)
                }
            },
            onFocus = { focusedKey = null },
            focusRequester = statusFocus,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 36.dp, top = 104.dp)
                .width(430.dp)
                .onFocusChanged { statusFocused = it.isFocused },
        )

        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 48.dp, end = 48.dp, bottom = 46.dp)) {
            val chip = catalogueChipText(model.quakes, model.now)
            Text(
                listOfNotNull(stringResource(R.string.earthquake_history), chip).joinToString(" · "),
                style = tvText(16f, FontWeight.Medium),
                color = TvColors.Muted,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (recent.isNotEmpty()) {
                    recent.forEachIndexed { i, q ->
                        TvQuakeCard(
                            quake = q,
                            now = model.now,
                            onClick = {
                                vm.select(q.key)
                                nav.openQuake(q.key)
                            },
                            onFocus = { focusedKey = q.key },
                            focusRequester = if (i == 0) firstCardFocus else null,
                        )
                    }
                } else {
                    TvMessageCard(
                        text = stringResource(
                            when {
                                model.quakes.error -> R.string.history_load_failed
                                model.quakes.loading || !model.quakes.hasData -> R.string.ui_tv_loading
                                else -> R.string.no_earthquakes
                            },
                        ),
                        action = if (model.quakes.error) stringResource(R.string.retry) else null,
                        onClick = vm::refresh,
                    )
                }
            }
        }
    }

    if (preflight) {
        val limited = model.phase == MonitorPhase.LIMITED
        TvPreflightDialog(
            missing = model.monitor.missing,
            locationAuto = model.settings.locationMode == LocationMode.AUTO,
            bootStart = model.settings.bootStart,
            onFix = actions::fix,
            onBootStartChange = actions::setBootStart,
            onConfirm = {
                if (!limited) actions.turnOn()
                preflight = false
            },
            onDismiss = { preflight = false },
            alreadyOn = limited,
        )
    }
}

/** .tv-status: shape, 46 sp title, subtitle and the OK hint; focused it lifts with a white ring. */
@Composable
private fun TvStatus(
    phase: MonitorPhase,
    title: String,
    subtitle: String,
    okLabel: String,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    TvSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        content = TvColors.Ink,
        focusedContainer = TvColors.FieldFocus,
        focusedContent = TvColors.Ink,
        focusedBorder = Color.White,
        focusRequester = focusRequester,
        onFocus = onFocus,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp)) {
            StatusShape(phase, size = 60.dp)
            Text(
                title,
                style = tvText(46f, FontWeight.Medium, 1.15f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 18.dp, bottom = 6.dp),
            )
            Text(subtitle, style = tvText(17f), color = TvColors.Ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(
                Modifier.padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides TvColors.Muted) {
                    TvKeyCap("OK")
                    Text(okLabel, style = tvText(14f))
                }
            }
        }
    }
}

/** One quake card (.tvc): magnitude in condensed numerals, place, age. Focused: inverted and lifted. */
@Composable
private fun TvQuakeCard(
    quake: QuakeUi,
    now: Long,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    focusRequester: FocusRequester?,
) {
    TvSurface(
        onClick = onClick,
        modifier = Modifier.width(156.dp).height(108.dp),
        shape = RoundedCornerShape(18.dp),
        container = TvColors.Card,
        content = TvColors.Ink,
        focusedScale = 1.07f,
        focusRequester = focusRequester,
        onFocus = onFocus,
    ) { focused ->
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(formatMagnitude(quake.magnitude), style = tvNumerals(38f))
            Column {
                Text(quake.location, style = tvText(14.5f, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    agoText(quake.epochMillis, quake.time, now),
                    style = tvText(12.5f),
                    color = if (focused) TvColors.OnFocusMuted else TvColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Loading, empty or failed catalogue in place of the cards; OK retries. */
@Composable
private fun TvMessageCard(text: String, action: String?, onClick: () -> Unit) {
    TvSurface(
        onClick = onClick,
        modifier = Modifier.height(108.dp),
        shape = RoundedCornerShape(18.dp),
        container = TvColors.Card,
        content = TvColors.Ink,
    ) { focused ->
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text, style = tvText(15f, FontWeight.Medium))
            if (action != null) {
                Text(action, style = tvText(13f, FontWeight.SemiBold), color = if (focused) TvColors.OnFocusMuted else TvColors.Ring)
            }
        }
    }
}
