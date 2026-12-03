@file:OptIn(ExperimentalComposeUiApi::class)

package com.github.mytv.myearthquakealert.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.adaptive.requestFocusSettled
import com.github.mytv.myearthquakealert.ui.main.LocalUserSettings
import com.github.mytv.myearthquakealert.ui.map.ChinaCities
import com.github.mytv.myearthquakealert.ui.map.ChinaCity
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMap
import com.github.mytv.myearthquakealert.ui.map.EarthquakeMapMode
import com.github.mytv.myearthquakealert.ui.map.MapPoint
import com.github.mytv.myearthquakealert.ui.overview.coordinateText
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * A chosen position: a listed city or coordinates typed in. [name] is what is stored
 * ("四川 成都"); [label] is what the button and the preview call it ("成都"), null for bare
 * coordinates; [province] is shown above the coordinates when it differs from the label.
 */
private data class PickedPlace(
    val latitude: Double,
    val longitude: Double,
    val name: String,
    val label: String?,
    val province: String? = null,
)

private fun ChinaCity.toPlace(english: Boolean) = PickedPlace(
    latitude = latitude,
    longitude = longitude,
    name = displayName(english),
    label = if (english) nameEn else name,
    province = (if (english) provinceEn else province).takeIf { province != name },
)

private fun ChinaCity.at(latitude: Double, longitude: Double): Boolean =
    abs(this.latitude - latitude) < 1e-6 && abs(this.longitude - longitude) < 1e-6

/**
 * 设置你的位置 (redesign KINDS.tvloc): provinces, the cities of the focused province, and a
 * preview panel with the map and the confirm button, which names the city ("使用成都");
 * picking a city moves the focus onto it. Coordinates can be typed in instead. Saved as the
 * manual location; 稍后 (first run) or 取消 and back leave without saving.
 */
@Composable
fun TvLocationPicker(
    vm: QuakesViewModel,
    firstRun: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext as? MyEarthQuakeAlertApp
    val scope = rememberCoroutineScope()
    val settings = LocalUserSettings.current
    val state by vm.state.collectAsStateWithLifecycle()
    val english = remember { Locale.getDefault().language != Locale.CHINESE.language }
    val provinces = ChinaCities.byProvince

    // Start on the province of the current position when it is one of ours.
    val initialProvince = remember {
        val here = state.user
        val nearest = here?.let { u -> ChinaCities.all.minByOrNull { c -> sq(c.latitude - u.latitude) + sq(c.longitude - u.longitude) } }
        nearest?.province ?: provinces.first().first
    }
    var province by rememberSaveable { mutableStateOf(initialProvince) }
    var pickedLat by rememberSaveable { mutableStateOf(settings.manualLatitude) }
    var pickedLon by rememberSaveable { mutableStateOf(settings.manualLongitude) }
    var pickedName by rememberSaveable { mutableStateOf(settings.manualLocationName) }
    var pickedLabel by rememberSaveable {
        val lat = settings.manualLatitude
        val lon = settings.manualLongitude
        val city = if (lat != null && lon != null) ChinaCities.all.firstOrNull { it.at(lat, lon) } else null
        mutableStateOf(city?.let { if (english) it.nameEn else it.name } ?: settings.manualLocationName.ifBlank { null })
    }
    var manualEntry by rememberSaveable { mutableStateOf(false) }
    val picked = run {
        val lat = pickedLat
        val lon = pickedLon
        if (lat == null || lon == null) {
            null
        } else {
            val city = ChinaCities.all.firstOrNull { it.at(lat, lon) }
            if (city != null) {
                city.toPlace(english).copy(name = pickedName.ifBlank { city.displayName(english) })
            } else {
                PickedPlace(lat, lon, pickedName, pickedLabel)
            }
        }
    }
    val pick: (PickedPlace) -> Unit = {
        pickedLat = it.latitude
        pickedLon = it.longitude
        pickedName = it.name
        pickedLabel = it.label
    }
    val cities = provinces.firstOrNull { it.first == province }?.second.orEmpty()
    // Nothing picked yet: the panel previews the focused province's capital (redesign).
    val shown = picked ?: (cities.firstOrNull { it.capital } ?: cities.firstOrNull())?.toPlace(english)
    val save: () -> Unit = {
        val p = shown
        if (p != null) {
            scope.launch {
                app?.settingsRepository?.updateManualLocation(p.latitude, p.longitude, p.name)
                onDone()
            }
        }
    }
    val provinceFocus = remember { FocusRequester() }
    val useFocus = remember { FocusRequester() }
    var provinceFocused by remember { mutableStateOf(false) }
    var userInteracted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        provinceFocus.requestFocusSettled(isFocused = { provinceFocused || userInteracted })
    }
    BackHandler(onBack = onDone)

    Column(
        modifier
            .background(TvColors.Picker)
            .onPreviewKeyEvent {
                userInteracted = true
                false
            }
            .padding(start = 48.dp, end = 48.dp, top = 34.dp, bottom = 26.dp),
    ) {
        Text(stringResource(R.string.ui_tv_location_title), style = tvText(34f, FontWeight.SemiBold, 1.2f), color = TvColors.Ink)
        Text(
            stringResource(R.string.ui_tv_location_desc),
            style = tvText(16f),
            color = TvColors.Muted,
            modifier = Modifier.padding(top = 8.dp),
        )

        Row(
            Modifier.weight(1f).fillMaxWidth().padding(top = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // Provinces: moving the focus switches the city grid.
            LazyColumn(Modifier.width(150.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(provinces, key = { it.first }) { (name, list) ->
                    val selected = name == province
                    TvSurface(
                        onClick = { province = name },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(21.dp),
                        container = if (selected) TvColors.Selected else Color.Transparent,
                        content = if (selected) TvColors.Ink else TvColors.Ink2,
                        focusRequester = if (name == initialProvince) provinceFocus else null,
                        onFocus = {
                            province = name
                            if (name == initialProvince) provinceFocused = true
                        },
                    ) {
                        Text(
                            if (english) list.first().provinceEn else name,
                            style = tvText(16f, FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 18.dp),
                        )
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(cities, key = { it.province + it.name }) { city ->
                    CityTile(city, english, picked = picked?.let { city.at(it.latitude, it.longitude) } == true) {
                        pick(city.toPlace(english))
                        runCatching { useFocus.requestFocus() }
                    }
                }
            }

            PickPanel(
                place = shown,
                onUse = save,
                useFocus = useFocus,
                modifier = Modifier.width(336.dp).fillMaxHeight(),
            )
        }

        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvButton(
                text = stringResource(R.string.ui_tv_location_enter),
                icon = Icons.Outlined.Keyboard,
                onClick = { manualEntry = true },
                height = 44.dp,
                fontSize = 15f,
            )
            TvButton(
                text = stringResource(if (firstRun) R.string.ui_tv_location_later else R.string.cancel),
                onClick = onDone,
                height = 44.dp,
                fontSize = 15f,
            )
        }
    }

    if (manualEntry) {
        ManualCoordinatesDialog(
            initial = picked,
            onDismiss = { manualEntry = false },
            onConfirm = {
                pick(it)
                manualEntry = false
                runCatching { useFocus.requestFocus() }
            },
        )
    }
}

private fun sq(x: Double) = x * x

/** .tvl-city: name over "省会" or its coordinates; the picked one carries a white ring. */
@Composable
private fun CityTile(city: ChinaCity, english: Boolean, picked: Boolean, onClick: () -> Unit) {
    TvSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shape = RoundedCornerShape(16.dp),
        container = if (picked) TvColors.Selected else TvColors.Field,
        content = TvColors.Ink,
        border = if (picked) TvColors.Ink else null,
        focusedScale = 1.03f,
    ) { focused ->
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp)) {
            Text(
                if (english) city.nameEn else city.name,
                style = tvText(18f, FontWeight.Medium, 1.3f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (city.capital) stringResource(R.string.ui_tv_capital) else coordinateText(city.latitude, city.longitude),
                style = tvText(12.5f),
                color = if (focused) TvColors.OnFocusMuted else TvColors.Muted,
                maxLines = 1,
            )
        }
    }
}

/** .tvl-pick: map, the place in 28 sp, province · coordinates, and 使用{城市} at the bottom. */
@Composable
private fun PickPanel(place: PickedPlace?, onUse: () -> Unit, useFocus: FocusRequester, modifier: Modifier = Modifier) {
    val settings = LocalUserSettings.current
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(TvColors.Pane)
            .padding(14.dp),
    ) {
        // The map takes what the text and the button leave (172 dp on a 1080p TV), so the
        // focused button's ring never runs into the line above it.
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(TvColors.Map)) {
            if (place != null) {
                EarthquakeMap(
                    style = settings.mapStyle,
                    mode = EarthquakeMapMode.BROWSE,
                    modifier = Modifier.fillMaxSize(),
                    userPoint = MapPoint(place.latitude, place.longitude),
                    interactive = false,
                    darkTiles = true,
                    touchEnabled = false,
                    showOfflineChip = false,
                )
            }
        }
        if (place != null) {
            val coordinates = coordinateText(place.latitude, place.longitude)
            Text(
                place.label ?: coordinates,
                style = tvText(28f, FontWeight.SemiBold, 1.2f),
                color = TvColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 2.dp),
            )
            Text(
                listOfNotNull(place.province, coordinates.takeIf { place.label != null }).joinToString(" · "),
                style = tvText(13.5f),
                color = TvColors.Muted,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        TvButton(
            text = place?.label?.let { stringResource(R.string.rd_tv_use_city, it) } ?: stringResource(R.string.ui_tv_location_use),
            onClick = onUse,
            primary = true,
            height = 52.dp,
            fontSize = 17f,
            focusRequester = useFocus,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Why a typed coordinate is refused, or null when it is a usable number. */
private enum class CoordinateProblem(val latitude: Int, val longitude: Int) {
    REQUIRED(R.string.rd_tv_coord_required, R.string.rd_tv_coord_required),
    NOT_A_NUMBER(R.string.rd_tv_coord_not_number, R.string.rd_tv_coord_not_number),
    OUT_OF_RANGE(R.string.rd_tv_coord_lat_range, R.string.rd_tv_coord_lon_range),
}

/** The value of [text] in decimal degrees within ±[limit], or why it is not one. */
private fun parseCoordinate(text: String, limit: Double): Pair<Double?, CoordinateProblem?> {
    val t = text.trim().replace('−', '-').replace('，', '.').replace(',', '.')
    if (t.isEmpty()) return null to CoordinateProblem.REQUIRED
    val value = t.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null to CoordinateProblem.NOT_A_NUMBER
    return if (value in -limit..limit) value to null else null to CoordinateProblem.OUT_OF_RANGE
}

/**
 * 手动输入坐标 (redesign tvloc coord, .tvfld): latitude, longitude and an optional place
 * name as three rows, the format in one line under them. A value that cannot be used turns
 * its row red and says why under it — not a number, or outside −90…90 / −180…180.
 */
@Composable
private fun ManualCoordinatesDialog(
    initial: PickedPlace?,
    onDismiss: () -> Unit,
    onConfirm: (PickedPlace) -> Unit,
) {
    var lat by rememberSaveable { mutableStateOf(initial?.latitude?.let { String.format(Locale.US, "%.4f", it) }.orEmpty()) }
    var lon by rememberSaveable { mutableStateOf(initial?.longitude?.let { String.format(Locale.US, "%.4f", it) }.orEmpty()) }
    var name by rememberSaveable { mutableStateOf(initial?.label.orEmpty()) }
    // Empty fields only count as a problem once 完成 was pressed.
    var attempted by rememberSaveable { mutableStateOf(false) }
    val (latValue, latProblem) = parseCoordinate(lat, 90.0)
    val (lonValue, lonProblem) = parseCoordinate(lon, 180.0)
    val latShown = latProblem?.takeIf { attempted || it != CoordinateProblem.REQUIRED }
    val lonShown = lonProblem?.takeIf { attempted || it != CoordinateProblem.REQUIRED }
    val latitudeFocus = remember { FocusRequester() }
    val longitudeFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { runCatching { latitudeFocus.requestFocus() } }

    TvDialog(onDismiss = onDismiss) {
        TvDialogTitle(stringResource(R.string.ui_tv_location_enter))
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CoordinateField(
                label = stringResource(R.string.ui_latitude),
                value = lat,
                onValueChange = { lat = it },
                placeholder = "30.5728",
                error = latShown?.let { stringResource(it.latitude) },
                numeric = true,
                imeAction = ImeAction.Next,
                onIme = { focusManager.moveFocus(FocusDirection.Down) },
                focusRequester = latitudeFocus,
            )
            CoordinateField(
                label = stringResource(R.string.ui_longitude),
                value = lon,
                onValueChange = { lon = it },
                placeholder = "104.0668",
                error = lonShown?.let { stringResource(it.longitude) },
                numeric = true,
                imeAction = ImeAction.Next,
                onIme = { focusManager.moveFocus(FocusDirection.Down) },
                focusRequester = longitudeFocus,
            )
            CoordinateField(
                label = stringResource(R.string.ui_place_name),
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.rd_tv_coord_name_hint),
                error = null,
                numeric = false,
                imeAction = ImeAction.Done,
                onIme = { focusManager.moveFocus(FocusDirection.Down) },
            )
        }
        TvDialogText(stringResource(R.string.ui_coordinates_hint))
        TvDialogActions {
            TvButton(stringResource(R.string.cancel), onClick = onDismiss)
            TvButton(
                stringResource(R.string.ui_done),
                primary = true,
                onClick = {
                    if (latValue != null && lonValue != null) {
                        val label = name.trim().ifBlank { null }
                        onConfirm(PickedPlace(latValue, lonValue, label ?: coordinateText(latValue, lonValue), label))
                    } else {
                        attempted = true
                        runCatching { (if (latValue == null) latitudeFocus else longitudeFocus).requestFocus() }
                    }
                },
            )
        }
    }
}

/** One .tvfld row: label on the left, the value on the right; red ring and reason when refused. */
@Composable
private fun CoordinateField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    error: String?,
    numeric: Boolean,
    imeAction: ImeAction,
    onIme: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(shape)
                .background(if (focused) TvColors.FieldFocus else TvColors.Field)
                .then(
                    when {
                        error != null -> Modifier.border(2.dp, TvColors.Error, shape)
                        focused -> Modifier.border(2.dp, TvColors.Ink, shape)
                        else -> Modifier
                    },
                )
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(label, style = tvText(15f), color = if (error != null) TvColors.Error else TvColors.Muted, maxLines = 1)
            val textStyle = if (numeric) tvNumerals(18f, FontWeight.Medium, 1.2f) else tvText(18f, FontWeight.Medium, 1.2f)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = textStyle.copy(color = TvColors.Ink, textAlign = TextAlign.End),
                cursorBrush = SolidColor(TvColors.Ring),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text,
                    imeAction = imeAction,
                ),
                keyboardActions = KeyboardActions(onNext = { onIme() }, onDone = { onIme() }),
                modifier = Modifier
                    .weight(1f)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterEnd) {
                        if (value.isEmpty()) {
                            Text(
                                placeholder,
                                style = if (numeric) textStyle else tvText(15f),
                                color = TvColors.Placeholder,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                            )
                        }
                        inner()
                    }
                },
            )
        }
        if (error != null) {
            Text(error, style = tvText(13f, line = 1.4f), color = TvColors.Error, modifier = Modifier.padding(start = 18.dp, top = 4.dp))
        }
    }
}
