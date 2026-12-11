package com.github.mytv.myearthquakealert.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.data.source.EewSource
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.service.LinkState
import com.github.mytv.myearthquakealert.service.SourceHealth
import com.github.mytv.myearthquakealert.ui.components.RadioDot
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.settings.components.Formats
import com.github.mytv.myearthquakealert.ui.settings.components.BoardRadioRow
import com.github.mytv.myearthquakealert.ui.settings.components.GroupHeading
import com.github.mytv.myearthquakealert.ui.settings.components.NoteInset
import com.github.mytv.myearthquakealert.ui.settings.components.PageNote
import com.github.mytv.myearthquakealert.ui.settings.components.RowValue
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsBoard
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsPageScaffold
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.WarnNote
import com.github.mytv.myearthquakealert.ui.settings.components.focusHighlight
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.util.hasFineLocationPermission
import com.github.mytv.myearthquakealert.util.hasLocationPermission
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------- 数据源

/** 设置 › 数据源 (redesign VIEWS.sources): the five Wolfx feeds; at least one stays subscribed. */
@Composable
internal fun SourcesPage(env: SettingsEnv, onBack: (() -> Unit)?) {
    val settings = env.settings
    val formats = env.formats
    val health = env.monitor.sources.associateBy { it.source }
    val active = env.monitor.isActive
    SettingsPageScaffold(
        title = stringResource(R.string.pg_sources),
        subtitle = stringResource(R.string.rs_sources_desc, settings.enabledSources.size),
        onBack = onBack,
    ) {
        item(key = "list") {
            SettingsGroup(null) {
                EewSource.entries.forEach { source ->
                    row {
                        val checked = source in settings.enabledSources
                        SettingsRow(
                            title = formats.sourceName(source),
                            subtitle = sourceStatus(source, checked, if (active) health[source] else null, formats),
                            role = Role.Checkbox,
                            onClick = {
                                if (checked && settings.enabledSources.size == 1) {
                                    env.actions.notice(R.string.pg_sources_min)
                                } else {
                                    val next = if (checked) settings.enabledSources - source else settings.enabledSources + source
                                    env.actions.edit { updateEnabledSources(next) }
                                }
                            },
                            leading = { CheckMark(checked) },
                        )
                    }
                }
            }
        }
        item(key = "note") { PageNote(stringResource(R.string.pg_sources_note)) }
    }
}

/** 22 dp square check box of a source row (redesign .cbx). */
@Composable
private fun CheckMark(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .size(22.dp)
            .clip(shape)
            .then(if (checked) Modifier.background(colors.primary) else Modifier.border(2.dp, colors.outline, shape)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Filled.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun sourceStatus(source: EewSource, subscribed: Boolean, health: SourceHealth?, formats: Formats): String {
    val id = source.wsUrl.substringAfterLast('/')
    if (!subscribed) return "$id · " + stringResource(R.string.pg_source_unsubscribed)
    if (health == null) return id
    val latency = health.lastLatencyMs
    val link = when (health.link) {
        LinkState.CONNECTED -> if (latency != null) {
            stringResource(R.string.pg_link_connected_latency, formats.seconds(latency))
        } else {
            stringResource(R.string.pg_link_connected)
        }
        LinkState.POLLING -> stringResource(R.string.pg_link_polling)
        LinkState.RECONNECTING -> stringResource(R.string.pg_link_reconnecting)
        LinkState.CONNECTING -> stringResource(R.string.pg_link_connecting)
        LinkState.DISCONNECTED -> stringResource(R.string.pg_link_disconnected)
    }
    return "$id · $link"
}

// ---------------------------------------------------------------- 位置

/** Preset cities for 手动指定; names come from `pg_city_names` in the same order. */
private val CityCoordinates = listOf(
    39.9042 to 116.4074, // 北京
    31.2304 to 121.4737, // 上海
    23.1291 to 113.2644, // 广州
    22.5431 to 114.0579, // 深圳
    30.5728 to 104.0668, // 成都
    29.5630 to 106.5516, // 重庆
    34.3416 to 108.9398, // 西安
    25.0389 to 102.7183, // 昆明
    36.0611 to 103.8343, // 兰州
    29.6525 to 91.1721,  // 拉萨
    43.8256 to 87.6168,  // 乌鲁木齐
    26.0745 to 119.2965, // 福州
    25.0330 to 121.5654, // 台北
    30.2741 to 120.1551, // 杭州
)

@SuppressLint("MissingPermission")
private fun lastKnownLocation(context: Context): Pair<Double, Double>? {
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!granted) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    return try {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
            .mapNotNull { manager.getLastKnownLocation(it) }
            .maxByOrNull { it.time }
            ?.let { it.latitude to it.longitude }
    } catch (e: SecurityException) {
        null
    }
}

private fun parseCoordinate(text: String, limit: Double): Double? =
    text.trim().toDoubleOrNull()?.takeIf { it in -limit..limit }

/**
 * 设置 › 位置来源 (redesign VIEWS.location): automatic (GPS, IP fallback) with its fix and
 * permission, or a fixed place typed in or picked from the common cities.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LocationPage(env: SettingsEnv, onBack: (() -> Unit)?) {
    val context = LocalContext.current
    val settings = env.settings
    val metrics = env.metrics
    val actions = env.actions
    val formats = env.formats
    val cities = stringArrayResource(R.array.pg_city_names)
    var precise by remember { mutableStateOf(context.hasFineLocationPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { precise = context.hasFineLocationPermission() }

    var name by rememberSaveable(settings.manualLocationName) { mutableStateOf(settings.manualLocationName) }
    var latText by rememberSaveable(settings.manualLatitude) { mutableStateOf(settings.manualLatitude?.let { String.format(Locale.ROOT, "%.4f", it) } ?: "") }
    var lonText by rememberSaveable(settings.manualLongitude) { mutableStateOf(settings.manualLongitude?.let { String.format(Locale.ROOT, "%.4f", it) } ?: "") }
    val lat = parseCoordinate(latText, 90.0)
    val lon = parseCoordinate(lonText, 180.0)
    val latError = latText.isNotBlank() && lat == null
    val lonError = lonText.isNotBlank() && lon == null
    val dirty = lat != settings.manualLatitude || lon != settings.manualLongitude || name.trim() != settings.manualLocationName

    fun save(newLat: Double, newLon: Double, newName: String) {
        actions.edit { updateManualLocation(newLat, newLon, newName.trim()) }
        actions.notice(R.string.pg_loc_saved)
    }

    SettingsPageScaffold(
        title = stringResource(R.string.pg_location_source),
        subtitle = stringResource(R.string.rs_loc_desc),
        onBack = onBack,
    ) {
        item(key = "mode") {
            Box(Modifier.padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)) {
                SettingsBoard(Modifier.selectableGroup()) {
                    BoardRadioRow(
                        title = stringResource(R.string.pg_loc_mode_auto),
                        description = stringResource(R.string.pg_loc_mode_auto_desc),
                        selected = settings.locationMode == LocationMode.AUTO,
                        onSelect = { actions.edit { updateLocationMode(LocationMode.AUTO) } },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    BoardRadioRow(
                        title = stringResource(R.string.pg_loc_mode_manual),
                        description = stringResource(R.string.pg_loc_mode_manual_desc),
                        selected = settings.locationMode == LocationMode.MANUAL,
                        onSelect = { actions.edit { updateLocationMode(LocationMode.MANUAL) } },
                    )
                }
            }
        }
        if (settings.locationMode == LocationMode.AUTO) {
            item(key = "auto") {
                SettingsGroup(stringResource(R.string.pg_loc_status)) {
                    row {
                        val parts = buildList {
                            add(locationSourceLabel(metrics.locationSource))
                            metrics.locationAccuracyM?.let { add(stringResource(R.string.pg_loc_accuracy, it.roundToInt())) }
                            metrics.locationAgeMs?.let { add(stringResource(R.string.pg_loc_age, formats.ago(env.now - it, env.now))) }
                        }
                        SettingsRow(
                            title = stringResource(R.string.pg_loc_current),
                            subtitle = parts.joinToString(" · "),
                            trailing = { RowValue(locationSourceLabel(metrics.locationSource)) },
                        )
                    }
                    row {
                        val requirement = DeliveryRequirement.LOCATION
                        SettingsRow(
                            title = formats.requirementLabel(requirement),
                            subtitle = formats.requirementDescription(requirement),
                            trailing = { RequirementStatus(requirement, requirement !in env.missing, actions::fix) },
                        )
                    }
                }
            }
            val source = metrics.locationSource?.lowercase(Locale.ROOT)
            if (source == "ip" || source == "none") {
                item(key = "ipwarn") { WarnNote(stringResource(R.string.pg_loc_ip_warn), NoteInset) }
            }
            if (!precise && context.hasLocationPermission()) {
                item(key = "coarse") {
                    Column(
                        Modifier.fillMaxWidth()
                            .padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        WarnNote(stringResource(R.string.pg_loc_coarse_desc), NoteInset)
                        FilledTonalButton(
                            onClick = hapticClick { actions.fix(DeliveryRequirement.LOCATION) },
                            modifier = Modifier.height(48.dp).focusHighlight(RoundedCornerShape(24.dp)),
                        ) { Text(stringResource(R.string.pg_loc_coarse_action)) }
                    }
                }
            }
        } else {
            item(key = "manual") {
                Column(Modifier.fillMaxWidth().padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)) {
                    GroupHeading(stringResource(R.string.pg_loc_manual_title))
                    SettingsBoard {
                        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it.take(40) },
                                label = { Text(stringResource(R.string.pg_loc_name)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = latText,
                                    onValueChange = { latText = it.take(12) },
                                    label = { Text(stringResource(R.string.pg_loc_lat)) },
                                    isError = latError,
                                    supportingText = if (latError) ({ Text(stringResource(R.string.pg_loc_invalid_lat)) }) else null,
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = lonText,
                                    onValueChange = { lonText = it.take(12) },
                                    label = { Text(stringResource(R.string.pg_loc_lon)) },
                                    isError = lonError,
                                    supportingText = if (lonError) ({ Text(stringResource(R.string.pg_loc_invalid_lon)) }) else null,
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilledTonalButton(
                                    onClick = hapticClick {
                                        val fix = lastKnownLocation(context)
                                        if (fix == null) {
                                            if (DeliveryRequirement.LOCATION in env.missing) actions.fix(DeliveryRequirement.LOCATION) else actions.notice(R.string.pg_loc_no_fix)
                                        } else {
                                            latText = String.format(Locale.ROOT, "%.4f", fix.first)
                                            lonText = String.format(Locale.ROOT, "%.4f", fix.second)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).focusHighlight(RoundedCornerShape(24.dp)),
                                ) { Text(stringResource(R.string.pg_loc_use_current), maxLines = 1) }
                                Button(
                                    onClick = hapticClick { if (lat != null && lon != null) save(lat, lon, name) },
                                    enabled = lat != null && lon != null && (dirty || !settings.hasManualLocation),
                                    modifier = Modifier.weight(1f).height(48.dp).focusHighlight(RoundedCornerShape(24.dp)),
                                ) { Text(stringResource(R.string.pg_loc_save), maxLines = 1) }
                            }
                        }
                    }
                }
            }
            item(key = "cities") {
                Column(Modifier.fillMaxWidth().padding(start = Spacing.board, end = Spacing.board, bottom = 24.dp)) {
                    GroupHeading(stringResource(R.string.pg_loc_presets))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        cities.forEachIndexed { index, city ->
                            val coordinate = CityCoordinates.getOrNull(index) ?: return@forEachIndexed
                            val chosen = settings.hasManualLocation && settings.manualLocationName == city &&
                                settings.manualLatitude == coordinate.first && settings.manualLongitude == coordinate.second
                            FilterChip(
                                selected = chosen,
                                onClick = hapticClick {
                                    name = city
                                    latText = String.format(Locale.ROOT, "%.4f", coordinate.first)
                                    lonText = String.format(Locale.ROOT, "%.4f", coordinate.second)
                                    save(coordinate.first, coordinate.second, city)
                                },
                                label = { Text(city, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.5.sp)) },
                                leadingIcon = if (chosen) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                                } else {
                                    null
                                },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.height(40.dp).focusHighlight(RoundedCornerShape(20.dp)),
                            )
                        }
                    }
                }
            }
            item(key = "manualnote") { PageNote(stringResource(R.string.pg_loc_manual_note)) }
        }
    }
}
