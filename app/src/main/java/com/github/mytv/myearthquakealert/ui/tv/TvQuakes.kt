@file:OptIn(ExperimentalComposeUiApi::class)

package com.github.mytv.myearthquakealert.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.adaptive.requestFocusSettled
import com.github.mytv.myearthquakealert.ui.components.formatDepth
import com.github.mytv.myearthquakealert.ui.components.formatKm
import com.github.mytv.myearthquakealert.ui.components.formatMagnitude
import com.github.mytv.myearthquakealert.ui.components.quakeRowMeta
import com.github.mytv.myearthquakealert.ui.components.rememberNow
import com.github.mytv.myearthquakealert.ui.main.LocalUserSettings
import com.github.mytv.myearthquakealert.ui.quakes.QuakeCatalog
import com.github.mytv.myearthquakealert.ui.quakes.QuakeDetailMap
import com.github.mytv.myearthquakealert.ui.quakes.QuakeUi
import com.github.mytv.myearthquakealert.ui.quakes.QuakesRequest
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 电视 · 地震 (redesign KINDS.tv, tab quakes): a 340 dp list on the left — the magnitude in
 * condensed numerals, place, age and distance — and the detail on the right: the map with
 * contours and the facts. The detail follows the focus; no OK needed. [request] (a quake
 * card on 概览) selects and focuses that quake.
 */
@Composable
fun TvQuakes(vm: QuakesViewModel, request: QuakesRequest?, modifier: Modifier = Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings = LocalUserSettings.current
    val now = rememberNow()
    val list = state.all
    val selected = state.selected ?: list.firstOrNull()
    val listState = rememberLazyListState()
    val selectedFocus = remember { FocusRequester() }
    val autoFocus = LocalTvAutoFocus.current
    var focusDone by remember { mutableStateOf(!autoFocus) }
    var handledRequest by rememberSaveable { mutableLongStateOf(0L) }
    val listFocused = remember { mutableStateOf(false) }
    val focusScope = rememberCoroutineScope()
    var focusJob by remember { mutableStateOf<Job?>(null) }

    // Keyed on the request itself: marking it handled must not restart (and so cancel) the
    // effect before the focus has moved to the row.
    LaunchedEffect(request?.id, list.isEmpty()) {
        if (list.isEmpty()) return@LaunchedEffect
        val r = request?.takeIf { it.id != handledRequest }
        if (r != null) {
            handledRequest = r.id
            r.key?.takeIf { k -> list.any { it.key == k } }?.let(vm::select)
        }
        if (vm.state.value.selected == null) vm.select(list.first().key)
        if (focusDone && r == null) return@LaunchedEffect
        focusDone = true
        val key = vm.state.value.selectedKey
        val index = list.indexOfFirst { it.key == key }.coerceAtLeast(0)
        listState.scrollToItem((index - 2).coerceAtLeast(0))
        // Once the selected row is composed with its requester. A key press cancels a
        // pending retry so navigation never pulls focus back after the user moved it.
        focusJob?.cancel()
        focusJob = focusScope.launch {
            selectedFocus.requestFocusSettled(
                isFocused = { listFocused.value },
                cancelled = { !isActive },
            )
        }
    }

    Row(
        modifier.fillMaxSize().onPreviewKeyEvent {
            focusJob?.cancel()
            false
        },
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (list.isEmpty()) {
            Box(Modifier.width(340.dp).fillMaxHeight()) {
                TvListMessage(
                    text = stringResource(
                        when {
                            state.error -> R.string.history_load_failed
                            state.loading || !state.hasData -> R.string.ui_tv_loading
                            else -> R.string.no_earthquakes
                        },
                    ),
                    action = if (state.error) stringResource(R.string.retry) else null,
                    onClick = vm::refresh,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .width(340.dp)
                    .fillMaxHeight()
                    .onFocusChanged { listFocused.value = it.hasFocus }
                    .focusRestorer(selectedFocus),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(list, key = { it.key }) { q ->
                    TvQuakeRow(
                        quake = q,
                        now = now,
                        selected = q.key == selected?.key,
                        onFocus = { if (state.selectedKey != q.key) vm.select(q.key) },
                        focusRequester = if (q.key == selected?.key) selectedFocus else null,
                    )
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(TvColors.Pane),
        ) {
            if (selected != null) {
                QuakeDetailMap(
                    quake = selected,
                    all = list,
                    user = state.user,
                    style = settings.mapStyle,
                    interactive = false,
                    modifier = Modifier.weight(1f).heightIn(min = 200.dp).fillMaxWidth(),
                )
                TvQuakeFacts(selected)
            }
        }
    }
}

/** .tvq-l row: magnitude, place, "2 小时前 · 距你 86 km". The focused row is the selected one. */
@Composable
private fun TvQuakeRow(
    quake: QuakeUi,
    now: Long,
    selected: Boolean,
    onFocus: () -> Unit,
    focusRequester: FocusRequester?,
) {
    TvSurface(
        // The detail already follows the focus; OK has nothing more to open.
        onClick = {},
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        container = if (selected) TvColors.Selected else androidx.compose.ui.graphics.Color.Transparent,
        content = if (selected) TvColors.Ink else TvColors.Ink2,
        focusRequester = focusRequester,
        onFocus = onFocus,
    ) { focused ->
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                formatMagnitude(quake.magnitude),
                style = tvNumerals(30f),
                color = if (focused) TvColors.OnFocus else TvColors.Ink,
                modifier = Modifier.width(48.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(quake.location, style = tvText(15.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    quakeRowMeta(quake, now),
                    style = tvText(12.5f),
                    color = if (focused) TvColors.OnFocusMuted else TvColors.Faint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** .tvq-f: M + 72 sp magnitude, the place and one line of facts. */
@Composable
private fun TvQuakeFacts(quake: QuakeUi) {
    val time = quake.epochMillis?.let {
        val (month, day) = QuakeCatalog.monthDay(it)
        stringResource(R.string.ui_date_time, month, day, QuakeCatalog.hhmm(quake.time))
    } ?: quake.time
    val depth = formatDepth(quake.depthKm)
    val base = quake.distanceKm?.let { stringResource(R.string.ui_quake_sub, time, depth, formatKm(it)) }
        ?: stringResource(R.string.ui_quake_sub_nodist, time, depth)
    val local = quake.localIntensity?.let { i ->
        val level = i.roundToInt()
        if (level < 1) stringResource(R.string.rd_tv_local_none) else stringResource(R.string.rd_tv_local_felt, level)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("M", style = tvNumerals(26f), color = TvColors.Muted, modifier = Modifier.padding(bottom = 6.dp))
            Text(formatMagnitude(quake.magnitude), style = tvNumerals(72f, FontWeight.Light, 0.9f), color = TvColors.Ink)
        }
        Column(Modifier.weight(1f)) {
            Text(quake.location, style = tvText(24f, FontWeight.SemiBold, 1.3f), color = TvColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(base, local).joinToString(" · "),
                style = tvText(14.5f),
                color = TvColors.Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Loading, empty or failed catalogue in place of the list; OK retries. */
@Composable
private fun TvListMessage(text: String, action: String?, onClick: () -> Unit) {
    TvSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        container = TvColors.Pane,
        content = TvColors.Ink,
    ) { focused ->
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text, style = tvText(15f, FontWeight.Medium))
            if (action != null) {
                Text(action, style = tvText(13f, FontWeight.SemiBold), color = if (focused) TvColors.OnFocusMuted else TvColors.Ring)
            }
        }
    }
}
