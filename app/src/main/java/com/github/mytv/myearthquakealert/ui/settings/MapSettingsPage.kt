package com.github.mytv.myearthquakealert.ui.settings

import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.map.offline.OfflineMapStatus
import com.github.mytv.myearthquakealert.map.offline.OfflineMapStore
import com.github.mytv.myearthquakealert.map.offline.OfflineMaps
import com.github.mytv.myearthquakealert.ui.haptics.appSelectable
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.map.EewMapStyle
import com.github.mytv.myearthquakealert.ui.settings.components.GroupHeading
import com.github.mytv.myearthquakealert.ui.settings.components.RowActionIcon
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsBoard
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsPageScaffold
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.SwitchSettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.focusHighlight
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Offline map state the settings rows show: status, 仅 Wi-Fi and the stored size. */
@Immutable
internal class OfflineMapUi(val status: OfflineMapStatus?, val wifiOnly: Boolean, val storedBytes: Long?, val onCleared: () -> Unit)

@Composable
internal fun rememberOfflineMapState(): OfflineMapUi {
    val context = LocalContext.current
    val app = context.applicationContext as MyEarthQuakeAlertApp
    val status by remember(app) {
        OfflineMaps.status(app, app.settingsRepository.settings.map { it.mapStyle }.distinctUntilChanged())
    }.collectAsStateWithLifecycle(initialValue = null)
    val wifiOnly by remember(app) {
        OfflineMapStore.get(app).prefs.map { it.wifiOnly }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = true)
    var cleared by remember { mutableIntStateOf(0) }
    // Stored size, re-read when a run starts / ends and after 清除缓存.
    val storedBytes by produceState<Long?>(null, status?.javaClass, cleared) {
        value = withContext(Dispatchers.IO) { OfflineMaps.storedBytes(app) }
    }
    return OfflineMapUi(status, wifiOnly, storedBytes) { cleared++ }
}

/**
 * 设置 › 地图与离线地图 (redesign VIEWS.mapset): the map style as in-page thumbnails, then the
 * offline map card (status, progress, one action), 仅 Wi-Fi and 清除缓存. OSM forbids bulk
 * downloads, which the card says.
 */
@Composable
internal fun MapSettingsPage(env: SettingsEnv, onBack: (() -> Unit)?) {
    val context = LocalContext.current
    val app = context.applicationContext as MyEarthQuakeAlertApp
    val scope = rememberCoroutineScope()
    val style = env.settings.mapStyle
    val offline = rememberOfflineMapState()
    val status = offline.status
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val hasTiles = (offline.storedBytes ?: 0L) > 0L || status is OfflineMapStatus.Cached

    SettingsPageScaffold(title = stringResource(R.string.rs_mapset), onBack = onBack) {
        item(key = "style") {
            Column(Modifier.fillMaxWidth().padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)) {
                GroupHeading(stringResource(R.string.map_tile_style))
                SettingsBoard {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        EewMapStyle.entries.forEach { option ->
                            StyleOption(
                                style = option,
                                selected = option == style,
                                onSelect = { env.actions.edit { updateMapStyle(option) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                mapStyleDescription(style)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 23.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp),
                    )
                }
            }
        }
        item(key = "offline") {
            SettingsGroup(stringResource(R.string.wg_offline_title)) {
                row { OfflineCard(env, status, offline.wifiOnly) }
                row {
                    SwitchSettingsRow(
                        title = stringResource(R.string.wg_offline_wifi_only),
                        subtitle = stringResource(R.string.wg_offline_wifi_only_desc),
                        checked = offline.wifiOnly,
                        onCheckedChange = { on -> scope.launch { OfflineMaps.setWifiOnly(app, on) } },
                    )
                }
                row {
                    SettingsRow(
                        title = stringResource(R.string.wg_offline_clear),
                        subtitle = offline.storedBytes?.let { bytes ->
                            if (bytes > 0L) {
                                stringResource(R.string.wg_offline_clear_desc, Formatter.formatShortFileSize(context, bytes))
                            } else {
                                stringResource(R.string.wg_offline_clear_empty)
                            }
                        },
                        enabled = hasTiles,
                        onClick = { confirmClear = true },
                        trailing = { RowActionIcon(Icons.Filled.Delete) },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        ClearMapDialog(
            onConfirm = {
                confirmClear = false
                scope.launch {
                    OfflineMaps.clear(app)
                    offline.onCleared()
                    env.actions.notice(R.string.wg_offline_cleared)
                }
            },
            onDismiss = { confirmClear = false },
        )
    }
}

/** 清除地图缓存？ (redesign SHEETS.clearmap): a confirm dialog, the destructive action in red. */
@Composable
private fun ClearMapDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val pill = RoundedCornerShape(50)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(stringResource(R.string.wg_offline_clear_title)) },
        text = {
            Text(
                stringResource(R.string.wg_offline_clear_text),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 25.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            TextButton(onClick = hapticClick(onConfirm), modifier = Modifier.focusHighlight(pill)) {
                Text(stringResource(R.string.wg_offline_clear_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = hapticClick(onDismiss), modifier = Modifier.focusHighlight(pill)) {
                Text(stringResource(R.string.wg_offline_cancel))
            }
        },
    )
}

/** The .ofl block: icon, state, detail line, progress bar and the one action of the state. */
@Composable
private fun OfflineCard(env: SettingsEnv, status: OfflineMapStatus?, wifiOnly: Boolean) {
    val context = LocalContext.current
    val app = context.applicationContext as MyEarthQuakeAlertApp
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val waitsForWifi = status == OfflineMapStatus.Waiting && wifiOnly && OfflineMaps.waitsForUnmetered(context, wifiOnly)
    val failed = (status as? OfflineMapStatus.NotCached)?.failedAt?.let { it > 0L } == true
    val icon = when (status) {
        null, OfflineMapStatus.Unsupported -> Icons.Filled.CloudOff
        is OfflineMapStatus.Running -> Icons.Filled.Downloading
        is OfflineMapStatus.Cached -> Icons.Filled.OfflinePin
        OfflineMapStatus.Waiting -> Icons.Filled.Wifi
        is OfflineMapStatus.NotCached -> Icons.Filled.Map
    }
    val heading = when (status) {
        null -> stringResource(R.string.wg_offline_title)
        OfflineMapStatus.Unsupported -> stringResource(R.string.rs_ofl_osm)
        is OfflineMapStatus.Running -> if (status.total > 0) {
            stringResource(R.string.rs_ofl_running, status.done * 100 / status.total)
        } else {
            stringResource(R.string.pg_update_downloading)
        }
        is OfflineMapStatus.Cached -> stringResource(if (status.area.complete) R.string.rs_ofl_ready else R.string.rs_ofl_partial)
        OfflineMapStatus.Waiting -> stringResource(if (waitsForWifi) R.string.wg_offline_waiting_wifi else R.string.rs_ofl_waiting)
        is OfflineMapStatus.NotCached -> stringResource(if (failed) R.string.rs_ofl_failed else R.string.rs_ofl_none)
    }
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, contentDescription = null, tint = if (status is OfflineMapStatus.Cached) MaterialTheme.status.ok else colors.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(heading, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium))
                offlineDetail(status, wifiOnly, env)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        if (status is OfflineMapStatus.Running) {
            if (status.total > 0) {
                LinearProgressIndicator(
                    progress = { status.done.toFloat() / status.total },
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(8.dp),
                    drawStopIndicator = {},
                )
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 14.dp).height(8.dp))
            }
        }
        if (status == OfflineMapStatus.Unsupported) {
            Text(
                stringResource(R.string.wg_offline_unsupported),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 25.sp),
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        val action: Pair<String, () -> Unit>? = when (status) {
            null, OfflineMapStatus.Unsupported -> null
            is OfflineMapStatus.Running -> stringResource(R.string.wg_offline_cancel) to { OfflineMaps.cancel(app) }
            OfflineMapStatus.Waiting -> if (waitsForWifi) {
                // 用移动数据下载: turns 仅 Wi-Fi off, which re-queues the waiting run on any network.
                stringResource(R.string.rs_ofl_use_mobile) to { scope.launch { OfflineMaps.setWifiOnly(app, false) }; Unit }
            } else {
                stringResource(R.string.wg_offline_update) to { OfflineMaps.updateNow(app) }
            }
            is OfflineMapStatus.Cached -> stringResource(R.string.wg_offline_update) to { OfflineMaps.updateNow(app) }
            is OfflineMapStatus.NotCached -> stringResource(if (failed) R.string.update_retry else R.string.rs_ofl_download) to { OfflineMaps.updateNow(app) }
        }
        if (action != null) {
            FilledTonalButton(
                onClick = hapticClick(action.second),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(44.dp).focusHighlight(RoundedCornerShape(22.dp)),
            ) {
                Text(action.first, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
            }
        }
    }
}

@Composable
private fun offlineDetail(status: OfflineMapStatus?, wifiOnly: Boolean, env: SettingsEnv): String? {
    val context = LocalContext.current
    return when (status) {
        null -> null
        OfflineMapStatus.Unsupported -> stringResource(R.string.rs_ofl_osm_sub)
        is OfflineMapStatus.Running -> if (status.total > 0) {
            stringResource(R.string.wg_offline_downloading, status.done, status.total)
        } else {
            stringResource(R.string.wg_offline_preparing)
        }
        OfflineMapStatus.Waiting -> when {
            OfflineMaps.waitsForUnmetered(context, wifiOnly) && !wifiOnly -> stringResource(R.string.wg_offline_waiting_data_saver)
            OfflineMaps.waitsForUnmetered(context, wifiOnly) -> stringResource(R.string.rs_ofl_waiting_wifi_sub)
            else -> stringResource(R.string.wg_offline_waiting)
        }
        is OfflineMapStatus.Cached -> {
            val area = status.area
            val size = Formatter.formatShortFileSize(context, area.bytes)
            val time = env.formats.dayTime(area.updatedAt, env.now, seconds = false)
            if (area.complete) {
                stringResource(R.string.wg_offline_cached, area.tiles, size, time)
            } else {
                stringResource(R.string.wg_offline_partial, area.tiles, area.total, size, time)
            }
        }
        is OfflineMapStatus.NotCached -> if (status.failedAt > 0L) {
            stringResource(R.string.wg_offline_failed, env.formats.dayTime(status.failedAt, env.now, seconds = false))
        } else {
            stringResource(R.string.wg_offline_none)
        }
    }
}

/** One map style in the picker (redesign .lopt): a 74 dp thumbnail and its name. */
@Composable
private fun StyleOption(style: EewMapStyle, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .focusHighlight(RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .appSelectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(shape)
                .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape),
        ) {
            MapStyleThumbnail(style, Modifier.fillMaxSize().padding(if (selected) 2.dp else 1.dp).clip(RoundedCornerShape(14.dp)))
        }
        Text(
            mapStyleLabel(style),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal),
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

/** Palette of a style's tiles (redesign map palettes: default, .st-sat, .st-osm). */
private class MapPalette(val sea: Color, val land: Color, val coast: Color, val prov: Color, val river: Color, val road: Color?)

private fun paletteOf(style: EewMapStyle): MapPalette = when (style.name) {
    "AMAP_SAT" -> MapPalette(Color(0xFF122230), Color(0xFF3B4636), Color(0xFF7E8B6C), Color(0xFFC9B26A), Color(0xFF36556B), null)
    "OSM" -> MapPalette(Color(0xFFAAD3DF), Color(0xFFF2EFE9), Color(0xFF9DBFCC), Color(0xFFB6A2C8), Color(0xFFAAD3DF), Color(0xFFF7C99B))
    else -> MapPalette(Color(0xFFD3DFE9), Color(0xFFF9FAFB), Color(0xFFA9B8C5), Color(0xFFCBD3DB), Color(0xFFC1D2E0), Color(0xFFF6D58E))
}

/**
 * A stylised map tile in [style]'s colours — sea, a stretch of coast, province lines, a river,
 * a road and the user's position — so the three styles can be told apart at a glance without
 * loading real tiles.
 */
@Composable
private fun MapStyleThumbnail(style: EewMapStyle, modifier: Modifier = Modifier) {
    val p = paletteOf(style)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(p.sea)
        val land = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.78f)
            cubicTo(w * 0.86f, h * 0.70f, w * 0.80f, h * 0.92f, w * 0.68f, h)
            lineTo(0f, h)
            close()
        }
        drawPath(land, p.land)
        drawPath(land, p.coast, style = Stroke(width = 1.2.dp.toPx()))
        val thin = 1.dp.toPx()
        drawLine(p.prov, Offset(w * 0.08f, h * 0.18f), Offset(w * 0.52f, h * 0.30f), thin)
        drawLine(p.prov, Offset(w * 0.52f, h * 0.30f), Offset(w * 0.46f, h * 0.88f), thin)
        drawLine(p.prov, Offset(w * 0.52f, h * 0.30f), Offset(w * 0.96f, h * 0.22f), thin)
        val river = Path().apply {
            moveTo(w * 0.02f, h * 0.60f)
            cubicTo(w * 0.22f, h * 0.48f, w * 0.34f, h * 0.74f, w * 0.60f, h * 0.62f)
            cubicTo(w * 0.72f, h * 0.56f, w * 0.80f, h * 0.70f, w * 0.86f, h * 0.74f)
        }
        drawPath(river, p.river, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
        p.road?.let { road ->
            drawLine(road, Offset(w * 0.0f, h * 0.36f), Offset(w * 0.9f, h * 0.10f), 2.dp.toPx(), cap = StrokeCap.Round)
        }
        val user = Offset(w * 0.44f, h * 0.46f)
        drawCircle(Color(0xFF1E88E5).copy(alpha = 0.18f), radius = 9.dp.toPx(), center = user)
        drawCircle(Color.White, radius = 4.6.dp.toPx(), center = user)
        drawCircle(Color(0xFF1E88E5), radius = 3.4.dp.toPx(), center = user)
    }
}
