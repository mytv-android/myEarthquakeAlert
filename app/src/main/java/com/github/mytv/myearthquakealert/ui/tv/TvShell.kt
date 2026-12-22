@file:OptIn(ExperimentalComposeUiApi::class)

package com.github.mytv.myearthquakealert.ui.tv

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.ui.adaptive.LocalResolvedLayout
import com.github.mytv.myearthquakealert.ui.adaptive.handleKeyEvents
import com.github.mytv.myearthquakealert.ui.components.formatClock
import com.github.mytv.myearthquakealert.ui.components.rememberNow
import com.github.mytv.myearthquakealert.ui.main.LocalUserSettings
import com.github.mytv.myearthquakealert.ui.map.ChinaCities
import com.github.mytv.myearthquakealert.ui.navigation.Destination
import com.github.mytv.myearthquakealert.ui.navigation.label
import com.github.mytv.myearthquakealert.ui.overview.coordinateText
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import com.github.mytv.myearthquakealert.ui.quakes.UserPoint

/**
 * Whether a page that just appeared takes the focus. False right after a top tab was
 * pressed (the focus stays on the tab); true at start-up and for every other way in
 * (a quake card, 诊断 from the status, a notification).
 */
internal val LocalTvAutoFocus = compositionLocalOf { true }

private const val UI_STATE_PREFS = "ui_state"
private const val KEY_TV_LOCATION_PROMPTED = "tv_location_prompted"

private fun Context.uiState() = getSharedPreferences(UI_STATE_PREFS, Context.MODE_PRIVATE)

/**
 * 电视 shell (redesign KINDS.tv): top tabs 概览 / 地震 / 设置 ([Destination.primary]) on
 * the left, the location pill and the clock on the right, and the page below. 诊断 is an
 * entry of the 设置 tab's list ([current] is [Destination.DIAGNOSTICS] while it is open).
 * The remote's 菜单 key opens 切换布局 from anywhere; back returns to 概览. On a real TV
 * without a manual location the first-run location picker comes first (TVs have no GPS);
 * the pill opens it again.
 *
 * [content] renders a destination as the app shell hosts it (概览 → [TvHome], 地震 →
 * [TvQuakes], 诊断 → the diagnostics page); 设置 is [TvSettings], which opens [settingsPage]
 * when one is requested.
 */
@Composable
fun TvShell(
    vm: QuakesViewModel,
    current: Destination,
    onNavigate: (Destination) -> Unit,
    onChooseLayout: () -> Unit,
    onOpenHarness: () -> Unit,
    settingsPage: String? = null,
    content: @Composable (Destination) -> Unit,
) {
    val context = LocalContext.current
    val settings = LocalUserSettings.current
    val layout = LocalResolvedLayout.current
    var prompted by remember(context) { mutableStateOf(context.uiState().getBoolean(KEY_TV_LOCATION_PROMPTED, false)) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val firstRun = layout.isTelevision && settings.locationMode != LocationMode.MANUAL && !prompted
    val closePicker = {
        context.uiState().edit().putBoolean(KEY_TV_LOCATION_PROMPTED, true).apply()
        prompted = true
        pickerOpen = false
    }

    if (firstRun || pickerOpen) {
        TvLocationPicker(vm = vm, firstRun = firstRun, onDone = closePicker, modifier = Modifier.fillMaxSize())
        return
    }

    val tab = if (current == Destination.DIAGNOSTICS) Destination.SETTINGS else current
    // The tab last pressed: its page leaves the focus on the tab.
    var tabPressed by remember { mutableStateOf<Destination?>(null) }

    // Back from 地震 / 设置 / 诊断 returns to 概览; pages handle their own levels first.
    BackHandler(enabled = current != Destination.OVERVIEW) { onNavigate(Destination.OVERVIEW) }

    Box(
        Modifier
            .fillMaxSize()
            .background(if (tab == Destination.OVERVIEW) TvColors.Map else TvColors.Page)
            .handleKeyEvents(onKeyTap = mapOf(KeyEvent.KEYCODE_MENU to onChooseLayout)),
    ) {
        CompositionLocalProvider(LocalTvAutoFocus provides (tabPressed != tab)) {
            when (tab) {
                Destination.OVERVIEW -> content(Destination.OVERVIEW)
                Destination.QUAKES -> Box(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 100.dp, bottom = 48.dp)) {
                    content(Destination.QUAKES)
                }
                else -> TvSettings(
                    diagnosticsOpen = current == Destination.DIAGNOSTICS,
                    openPage = settingsPage,
                    onNavigate = onNavigate,
                    diagnostics = { content(Destination.DIAGNOSTICS) },
                    modifier = Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 100.dp, bottom = 48.dp),
                )
            }
        }

        TvTopBar(
            tab = tab,
            onTab = { d ->
                tabPressed = d
                if (d != current) onNavigate(d)
            },
            location = rememberLocationLabel(vm),
            onLocation = { pickerOpen = true },
            onHarness = onOpenHarness,
            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 27.dp),
        )

        Text(
            stringResource(if (tab == Destination.OVERVIEW) R.string.rd_tv_hint_home else R.string.rd_tv_hint_page),
            style = tvText(12.5f),
            color = TvColors.Hint,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 18.dp),
        )
    }
}

/** The pill text: the place you set, without its province ("成都"), or coordinates. */
@Composable
private fun rememberLocationLabel(vm: QuakesViewModel): String {
    val state by vm.state.collectAsStateWithLifecycle()
    val user = state.user ?: return stringResource(if (state.locationResolved) R.string.ui_tv_set_location else R.string.ui_location_pending)
    return remember(user) { shortPlace(user) }
}

private fun shortPlace(user: UserPoint): String {
    val name = user.name.trim()
    if (name.isEmpty()) return coordinateText(user.latitude, user.longitude)
    val city = ChinaCities.all.firstOrNull { it.displayName(false) == name || it.displayName(true) == name }
    return when {
        city == null -> name
        name == city.displayName(true) -> city.nameEn
        else -> city.name
    }
}

/** .tv-top: tabs on the left; the location pill and the clock on the right. */
@Composable
private fun TvTopBar(
    tab: Destination,
    onTab: (Destination) -> Unit,
    location: String,
    onLocation: () -> Unit,
    onHarness: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val requesters = remember { Destination.primary.associateWith { FocusRequester() } }
    Row(modifier, verticalAlignment = Alignment.Top) {
        // Coming up from a page (or over from the pill), the focus lands on the current tab,
        // not on the nearest one or the one focused last.
        Row(
            Modifier
                .focusProperties { onEnter = { requesters.getValue(tab).requestFocus() } }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Destination.primary.forEach { d ->
                val selected = d == tab
                TvSurface(
                    onClick = { onTab(d) },
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(20.dp),
                    container = if (selected) TvColors.Selected else androidx.compose.ui.graphics.Color.Transparent,
                    content = if (selected) TvColors.Ink else TvColors.Muted,
                    focusRequester = requesters.getValue(d),
                ) {
                    Text(
                        d.label(),
                        style = tvText(17f, FontWeight.Medium),
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 20.dp),
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
            TvSurface(
                onClick = onHarness,
                modifier = Modifier.padding(top = 4.dp).height(40.dp),
                shape = RoundedCornerShape(20.dp),
                container = TvColors.Chip,
                content = TvColors.Ink2,
            ) {
                Text(
                    stringResource(R.string.harness_settings_title),
                    style = tvText(15f, FontWeight.Medium),
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
                )
            }
            TvSurface(
                onClick = onLocation,
                modifier = Modifier.padding(top = 4.dp).height(40.dp).widthIn(max = 260.dp),
                shape = RoundedCornerShape(20.dp),
                container = TvColors.Chip,
                content = TvColors.Ink2,
            ) {
                Row(
                    Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(location, style = tvText(15f, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            TvClock()
        }
    }
}

/** .tv-clock: 46 sp light numerals over the date. */
@Composable
private fun TvClock() {
    val now = rememberNow(1_000L)
    Column(horizontalAlignment = Alignment.End) {
        Text(formatClock(now), style = tvNumerals(46f, FontWeight.Light), color = TvColors.Ink, textAlign = TextAlign.End)
        Text(tvDateLine(now), style = tvText(14f), color = TvColors.Muted, maxLines = 1)
    }
}
