@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.github.mytv.myearthquakealert.ui.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalFloatingToolbar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.adaptive.LayoutKind
import com.github.mytv.myearthquakealert.ui.adaptive.LocalResolvedLayout
import com.github.mytv.myearthquakealert.ui.components.formatMagnitude
import com.github.mytv.myearthquakealert.ui.components.quakeRowMeta
import com.github.mytv.myearthquakealert.ui.components.toMarkers
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.quakes.QuakeUi
import com.github.mytv.myearthquakealert.ui.theme.EeqNumerals

/** Display name of a basemap style. */
@Composable
fun mapStyleLabel(style: EewMapStyle): String = stringResource(
    when (style) {
        EewMapStyle.AMAP -> R.string.ui_map_style_amap
        EewMapStyle.AMAP_SAT -> R.string.ui_map_style_sat
        EewMapStyle.OSM -> R.string.map_style_osm
    },
)

/**
 * Whether a map shows zoom buttons: only without touch (TV remote, keyboard and mouse) or on
 * the large layouts that always had them ([largeLayout]: the tablet main map). Touch
 * screens zoom with two fingers.
 */
@Composable
fun mapZoomButtons(largeLayout: Boolean = false): Boolean {
    val layout = LocalResolvedLayout.current
    return !layout.isTouch || layout.isTelevision || layout.kind == LayoutKind.TV || largeLayout
}

/** 图层: the basemap menu behind a layers button. */
@Composable
private fun LayersButton(style: EewMapStyle, onStyleChange: (EewMapStyle) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }, modifier = Modifier.tvFocusHighlight(CircleShape)) {
            Icon(Icons.Outlined.Layers, contentDescription = stringResource(R.string.map_tile_style))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(18.dp)) {
            EewMapStyle.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(mapStyleLabel(s)) },
                    trailingIcon = if (s == style) {
                        { Icon(Icons.Outlined.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        menu = false
                        onStyleChange(s)
                    },
                )
            }
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.tvFocusHighlight(CircleShape)) {
        Icon(icon, contentDescription = label)
    }
}

/**
 * Floating map toolbar (redesign .mtools): 图层 and 我的位置, plus zoom where [showZoom]
 * (see [mapZoomButtons]). [vertical] stacks it in the bottom-right corner (tablet).
 */
@Composable
fun MapToolbar(
    style: EewMapStyle,
    onStyleChange: (EewMapStyle) -> Unit,
    modifier: Modifier = Modifier,
    onLocate: (() -> Unit)? = null,
    controller: EarthquakeMapController? = null,
    showZoom: Boolean = false,
    vertical: Boolean = false,
) {
    val buttons: @Composable () -> Unit = {
        LayersButton(style, onStyleChange)
        if (onLocate != null) ToolButton(Icons.Outlined.MyLocation, stringResource(R.string.ui_map_locate), onLocate)
        if (showZoom && controller != null) {
            ToolButton(Icons.Outlined.Add, stringResource(R.string.ui_map_zoom_in), controller::zoomIn)
            ToolButton(Icons.Outlined.Remove, stringResource(R.string.ui_map_zoom_out), controller::zoomOut)
        }
    }
    if (vertical) {
        VerticalFloatingToolbar(
            expanded = true,
            modifier = modifier,
            colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
            contentPadding = PaddingValues(4.dp),
        ) { buttons() }
    } else {
        HorizontalFloatingToolbar(
            expanded = true,
            modifier = modifier,
            colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
            contentPadding = PaddingValues(4.dp),
        ) { buttons() }
    }
}

/** 48 dp round button floating over a full-screen map (redesign .fab). */
@Composable
private fun MapFab(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
        modifier = modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/**
 * Full-screen map (redesign VIEWS.map): back and 图层 at the top, 我的位置 on the right, and
 * a card for the selected quake at the bottom. Tapping a dot moves the card to that quake;
 * tapping the card opens its details. Zoom is two fingers on touch screens.
 */
@Composable
fun FullScreenMapDialog(
    style: EewMapStyle,
    onStyleChange: (EewMapStyle) -> Unit,
    quakes: List<QuakeUi>,
    userPoint: MapPoint?,
    now: Long,
    onOpenQuake: (key: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val markers = remember(quakes) { quakes.toMarkers() }
    var selectedKey by rememberSaveable { mutableStateOf(quakes.firstOrNull()?.key) }
    val selected = quakes.firstOrNull { it.key == selectedKey }
    FullScreenMap(
        style = style,
        onStyleChange = onStyleChange,
        markers = markers,
        userPoint = userPoint,
        selectedKey = selectedKey,
        onMarker = { selectedKey = it.id },
        onDismiss = onDismiss,
        card = selected?.let { q -> { modifier -> SelectedQuakeCard(q, now, onClick = { onOpenQuake(q.key) }, modifier = modifier) } },
    )
}

/**
 * Older form without the selection card: tapping a dot calls [onQuakeClick] directly.
 * [chipText] is no longer shown (the redesign keeps the full-screen map bare).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun FullScreenMapDialog(
    style: EewMapStyle,
    onStyleChange: (EewMapStyle) -> Unit,
    quakes: List<QuakeMarker>,
    userPoint: MapPoint?,
    chipText: String?,
    onQuakeClick: (QuakeMarker) -> Unit,
    onDismiss: () -> Unit,
) {
    FullScreenMap(style, onStyleChange, quakes, userPoint, selectedKey = null, onMarker = onQuakeClick, onDismiss = onDismiss, card = null)
}

@Composable
private fun FullScreenMap(
    style: EewMapStyle,
    onStyleChange: (EewMapStyle) -> Unit,
    markers: List<QuakeMarker>,
    userPoint: MapPoint?,
    selectedKey: String?,
    onMarker: (QuakeMarker) -> Unit,
    onDismiss: () -> Unit,
    card: (@Composable (Modifier) -> Unit)?,
) {
    val zoom = mapZoomButtons()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val controller = rememberEarthquakeMapController()
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                EarthquakeMap(
                    style = style,
                    mode = EarthquakeMapMode.BROWSE,
                    modifier = Modifier.fillMaxSize(),
                    userPoint = userPoint,
                    interactive = true,
                    quakes = markers,
                    selectedQuakeId = selectedKey,
                    onQuakeClick = onMarker,
                    maxFitDistanceKm = 3_000.0,
                    controller = controller,
                )
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    MapFab(Modifier.align(Alignment.TopStart).padding(12.dp)) {
                        IconButton(onClick = onDismiss, modifier = Modifier.tvFocusHighlight(CircleShape)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.ui_back))
                        }
                    }
                    MapFab(Modifier.align(Alignment.TopEnd).padding(12.dp)) { LayersButton(style, onStyleChange) }
                    Column(
                        Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = if (card != null) 128.dp else 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (zoom) {
                            MapFab { ToolButton(Icons.Outlined.Add, stringResource(R.string.ui_map_zoom_in), controller::zoomIn) }
                            MapFab { ToolButton(Icons.Outlined.Remove, stringResource(R.string.ui_map_zoom_out), controller::zoomOut) }
                        }
                        if (userPoint != null) {
                            MapFab { ToolButton(Icons.Outlined.MyLocation, stringResource(R.string.ui_map_locate)) { controller.animateTo(userPoint, 7.0) } }
                        }
                    }
                    card?.invoke(Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 14.dp))
                }
            }
        }
    }
}

/** The quake picked on the full-screen map (redesign .mcard); › opens its details. */
@Composable
private fun SelectedQuakeCard(quake: QuakeUi, now: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 8.dp,
        modifier = modifier.widthIn(max = 560.dp).fillMaxWidth().tvFocusHighlight(shape),
    ) {
        Row(
            Modifier
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 72.dp)
                .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(formatMagnitude(quake.magnitude), style = EeqNumerals.card, maxLines = 1)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    quake.location,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    quakeRowMeta(quake, now),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}
