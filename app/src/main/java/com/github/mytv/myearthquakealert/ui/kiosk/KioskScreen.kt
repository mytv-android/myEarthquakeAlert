package com.github.mytv.myearthquakealert.ui.kiosk

import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.ui.adaptive.findActivity
import com.github.mytv.myearthquakealert.ui.components.StatusShape
import com.github.mytv.myearthquakealert.ui.components.ageText
import com.github.mytv.myearthquakealert.ui.components.agoText
import com.github.mytv.myearthquakealert.ui.components.formatClock
import com.github.mytv.myearthquakealert.ui.components.formatKm
import com.github.mytv.myearthquakealert.ui.components.formatMagnitude
import com.github.mytv.myearthquakealert.ui.components.monitorTexts
import com.github.mytv.myearthquakealert.ui.components.rememberNow
import com.github.mytv.myearthquakealert.ui.components.toMarkers
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMap
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMapMode
import com.github.mytv.myearthquakealert.ui.overview.collectOverviewModel
import com.github.mytv.myearthquakealert.ui.quakes.QuakeUi
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import com.github.mytv.myearthquakealert.ui.haptics.LocalAppHapticFeedback
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.theme.EeqNumerals
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Holding the screen, or the back key, this long leaves 看板. */
private const val EXIT_HOLD_MS = 3_000L

/** The catalogue is refreshed this often while the board is up. */
private const val REFRESH_PERIOD_MS = 5 * 60_000L

/** The newest quakes along the bottom (.k-tick). */
private const val TICKER_QUAKES = 5

private val Ink = Color(0xFFEEF1F4)
private val Muted = Color(0xFFAFB9C3)
private val Hint = Color(0xFF7F8A95)
private val Scrim = Color(0xFF070A0D)
private val Separator = Color(0x2EFFFFFF)

/**
 * 看板 (redesign KINDS.kiosk): a wall-mounted tablet or an idle TV. The dark catalogue map
 * fills the screen; the clock (120 sp numerals) with the date and place top left, the
 * status (28 sp) and its shape top right, the five newest quakes in one row along the
 * bottom. The screen stays on, the system bars are hidden and touches do nothing. Back asks
 * 退出看板？; holding back — or the screen — for 3 s leaves at once.
 */
@Composable
fun KioskScreen(vm: QuakesViewModel, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val model = collectOverviewModel(vm)
    val haptics = LocalAppHapticFeedback.current
    val clock = rememberNow(1_000L)
    val texts = monitorTexts(model.phase, model.monitor, model.settings, model.now)
    val markers = remember(model.quakes.all) { model.quakes.all.toMarkers() }
    val exit by rememberUpdatedState(onExit)
    var confirm by rememberSaveable { mutableStateOf(false) }

    KeepScreenOnImmersive()

    LaunchedEffect(Unit) {
        while (true) {
            vm.refreshIfStale()
            delay(REFRESH_PERIOD_MS)
        }
    }

    BackHandler { confirm = true }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    var backDownAt by remember { mutableLongStateOf(-1L) }
    var backExited by remember { mutableStateOf(false) }
    val touchSlop = LocalViewConfiguration.current.touchSlop * 4

    Box(
        modifier
            .fillMaxSize()
            .background(Color(0xFF0A0F14))
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.key.nativeKeyCode != KeyEvent.KEYCODE_BACK) return@onPreviewKeyEvent false
                val native = event.nativeKeyEvent
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        if (native.repeatCount == 0) {
                            backDownAt = native.eventTime
                            backExited = false
                        } else if (!backExited && backDownAt >= 0 && native.eventTime - backDownAt >= EXIT_HOLD_MS) {
                            backExited = true
                            exit()
                        }
                        // Repeats are ours; the first down goes on so the back dispatcher sees the press.
                        native.repeatCount > 0
                    }
                    KeyEventType.KeyUp -> {
                        val swallow = backExited
                        backDownAt = -1L
                        backExited = false
                        // After a long-press exit the release must not also open the dialog.
                        swallow
                    }
                    else -> false
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val released = withTimeoutOrNull(EXIT_HOLD_MS) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            if ((change.position - down.position).getDistance() > touchSlop) break
                        }
                        true
                    }
                    if (released == null) exit()
                }
            },
    ) {
        EarthquakeMap(
            style = model.settings.mapStyle,
            mode = EarthquakeMapMode.BROWSE,
            modifier = Modifier.fillMaxSize(),
            userPoint = model.quakes.user?.point,
            interactive = false,
            quakes = markers,
            maxFitDistanceKm = 2_200.0,
            fitPaddingDp = 96,
            darkTiles = true,
            touchEnabled = false,
            showOfflineChip = false,
            attributionAlignment = Alignment.BottomEnd,
        )
        // .k-scrim: dark under the clock and the ticker, clear in the middle.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Scrim.copy(alpha = 0.88f),
                    0.3f to Color.Transparent,
                    0.7f to Color.Transparent,
                    1f to Scrim.copy(alpha = 0.9f),
                ),
            ),
        )

        Row(
            Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 28.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column {
                Text(formatClock(clock), style = EeqNumerals.clock.copy(letterSpacing = (-0.03).em), color = Ink)
                Text(
                    listOfNotNull(dateLine(clock), model.quakes.user?.name?.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = TextStyle(fontSize = 18.sp, lineHeight = 24.sp),
                    color = Muted,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 420.dp)) {
                    Text(
                        texts.title,
                        style = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium),
                        color = Ink,
                        maxLines = 1,
                        textAlign = TextAlign.End,
                    )
                    Text(
                        if (model.phase == MonitorPhase.MONITORING && model.metrics.heartbeatAgeMs != null) {
                            stringResource(R.string.ui_kiosk_on_sub, model.monitor.sources.size.coerceAtLeast(1), ageText(model.metrics.heartbeatAgeMs!!))
                        } else {
                            texts.subtitle
                        },
                        style = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                }
                StatusShape(model.phase, size = 52.dp)
            }
        }

        // .k-hint: tapping it asks to leave, like a single press of back.
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 40.dp, bottom = 132.dp)
                .pointerInput(haptics) { detectTapGestures { haptics.performClick(); confirm = true } },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.FullscreenExit, contentDescription = null, tint = Hint, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.ui_kiosk_hint), style = TextStyle(fontSize = 13.sp), color = Hint)
        }

        val ticker = model.quakes.all.take(TICKER_QUAKES)
        if (ticker.isNotEmpty()) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(120.dp)
                    .clipToBounds()
                    .padding(horizontal = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                ticker.forEachIndexed { i, q ->
                    if (i > 0) Box(Modifier.width(1.dp).height(56.dp).background(Separator))
                    TickerItem(q, model.now)
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.ui_kiosk_exit_title)) },
            text = { Text(stringResource(R.string.ui_kiosk_exit_desc)) },
            confirmButton = {
                Button(
                    onClick = hapticClick {
                        confirm = false
                        exit()
                    },
                    modifier = Modifier.tvFocusHighlight(CircleShape),
                ) { Text(stringResource(R.string.ui_kiosk_exit)) }
            },
            dismissButton = {
                TextButton(onClick = hapticClick { confirm = false }, modifier = Modifier.tvFocusHighlight(CircleShape)) {
                    Text(stringResource(R.string.cancel))
                }
            },
            shape = RoundedCornerShape(28.dp),
        )
    }
}

/** One quake of the ticker (.k-item): magnitude in 52 sp numerals, place, "2 小时前 · 86 km". */
@Composable
private fun TickerItem(quake: QuakeUi, now: Long) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(formatMagnitude(quake.magnitude), style = EeqNumerals.card.copy(fontSize = 52.sp, lineHeight = 52.sp), color = Ink)
        Column(Modifier.widthIn(max = 220.dp)) {
            Text(quake.location, style = TextStyle(fontSize = 18.sp, lineHeight = 24.sp), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val age = agoText(quake.epochMillis, quake.time, now)
            Text(
                quake.distanceKm?.let { stringResource(R.string.rd_kiosk_item_sub, age, formatKm(it)) } ?: age,
                style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "11月8日 星期日" / "Sunday, Nov 8" in the device locale. */
private fun dateLine(epochMillis: Long): String {
    val locale = Locale.getDefault()
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMdEEEE")
    return SimpleDateFormat(pattern, locale).format(Date(epochMillis))
}

/** FLAG_KEEP_SCREEN_ON and hidden system bars while the board is shown. */
@Composable
private fun KeepScreenOnImmersive() {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(context, view) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
