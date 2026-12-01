package com.github.mytv.myearthquakealert.wear.tile

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.core.content.ContextCompat
import androidx.graphics.shapes.toPath
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.ButtonColors
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.card
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.background
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.modifiers.clip
import androidx.wear.protolayout.modifiers.padding
import androidx.wear.protolayout.types.LayoutColor
import androidx.wear.protolayout.types.argb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.github.mytv.myearthquakealert.wear.R
import com.github.mytv.myearthquakealert.wear.alert.AlertActivity
import com.github.mytv.myearthquakealert.wear.data.WatchAlert
import com.github.mytv.myearthquakealert.wear.data.WatchPhase
import com.github.mytv.myearthquakealert.wear.data.WatchStore
import com.github.mytv.myearthquakealert.wear.domain.Countdown
import com.github.mytv.myearthquakealert.wear.presentation.PhaseText
import com.github.mytv.myearthquakealert.wear.ui.MainActivity
import com.github.mytv.myearthquakealert.wear.ui.theme.StatusTones
import com.github.mytv.myearthquakealert.wear.ui.theme.WatchShapes
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * The 地震速报 tile (design wtile / wtilealert): one status card — the phase shape, the short
 * state and the latest quake (「芦山 M6.1 · 3 分钟前」) — and the edge button 打开. During an
 * alert the card turns red (「【演练】地震预警 M6.1」 and the place) and the button reads 查看,
 * opening the countdown. The tile is refreshed by [com.github.mytv.myearthquakealert.wear.WearSurfaces]
 * whenever the store changes, and every 15 minutes otherwise (relative times, pause expiry).
 */
class StatusTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Default) {
            WatchStore.init(this@StatusTileService)
            val layout = layout(this@StatusTileService, requestParams.deviceConfiguration)
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setFreshnessIntervalMillis(FRESHNESS_MS)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
                .build()
        }

    /** The phase shapes as inline PNGs (ProtoLayout cannot draw polygons). */
    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Default) {
            val context = this@StatusTileService
            val wanted = requestParams.resourceIds
            val px = (SHAPE_DP * context.resources.displayMetrics.density).roundToInt()
            val builder = ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION)
            for (phase in WatchPhase.entries) {
                val id = shapeId(phase)
                if (wanted.isNotEmpty() && id !in wanted) continue
                val png = ByteArrayOutputStream().use { out ->
                    phaseBitmap(context, phase, px).compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.toByteArray()
                }
                builder.addIdToImageMapping(
                    id,
                    ResourceBuilders.ImageResource.Builder()
                        .setInlineResource(
                            ResourceBuilders.InlineImageResource.Builder()
                                .setData(png)
                                .setWidthPx(px)
                                .setHeightPx(px)
                                .setFormat(ResourceBuilders.IMAGE_FORMAT_UNDEFINED)
                                .build()
                        )
                        .build(),
                )
            }
            builder.build()
        }

    companion object {
        private const val RESOURCES_VERSION = "2"
        private const val FRESHNESS_MS = 15 * 60_000L
        private const val SHAPE_DP = 36f

        private fun shapeId(phase: WatchPhase): String = "shape_" + phase.name.lowercase()

        internal fun layout(context: Context, device: DeviceParameters): LayoutElementBuilders.LayoutElement {
            val now = System.currentTimeMillis()
            val alert = WatchStore.alert.value?.takeIf { Countdown.snapshot(it, now).stage != Countdown.Stage.EXPIRED }
            val openApp = openAction(context, if (alert != null) AlertActivity::class.java else MainActivity::class.java, "open")

            return materialScope(context, device, allowDynamicTheme = false, defaultColorScheme = SCHEME) {
                primaryLayout(
                    titleSlot = { text(context.getString(R.string.app_name).layoutString) },
                    mainSlot = {
                        if (alert != null) alertCard(context, alert, openApp) else statusCard(context, openApp, now)
                    },
                    bottomSlot = {
                        textEdgeButton(
                            onClick = openApp,
                            colors = ButtonColors(
                                containerColor = if (alert != null) 0xFFFFB4AB.toInt().argb else 0xFFA8C8F0.toInt().argb,
                                labelColor = if (alert != null) 0xFF5C0008.toInt().argb else 0xFF0B2440.toInt().argb,
                            ),
                        ) {
                            text(context.getString(if (alert != null) R.string.tile_view_alert else R.string.tile_open).layoutString)
                        }
                    },
                )
            }
        }

        /** Shape, short state and the latest quake, on the phase colour mixed into black. */
        private fun MaterialScope.statusCard(context: Context, onClick: Clickable, now: Long): LayoutElementBuilders.LayoutElement {
            val phase = WatchStore.phase(now)
            val quake = WatchStore.quakes.value.firstOrNull()
            val line = if (quake != null) {
                context.getString(R.string.tile_latest, PhaseText.quakeChip(quake), PhaseText.ago(quake, now))
            } else {
                PhaseText.sub(context, phase, WatchStore.status.value, WatchStore.standalone.value)
            }
            val tone = StatusTones.of(phase)
            val background = lerp(Color.Black, tone.content, CARD_TINT).toArgb().argb
            return card(
                onClick = onClick,
                modifier = LayoutModifier.background(background).clip(CARD_RADIUS_DP),
                width = DimensionBuilders.expand(),
                contentPadding = padding(14f, 12f),
            ) {
                LayoutElementBuilders.Column.Builder()
                    .setWidth(DimensionBuilders.expand())
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(
                        LayoutElementBuilders.Image.Builder()
                            .setResourceId(shapeId(phase))
                            .setWidth(DimensionBuilders.dp(SHAPE_DP))
                            .setHeight(DimensionBuilders.dp(SHAPE_DP))
                            .build()
                    )
                    .addContent(spacer(4f))
                    .addContent(
                        text(
                            PhaseText.short(context, phase, WatchStore.status.value).layoutString,
                            typography = Typography.TITLE_MEDIUM,
                            color = TEXT,
                            maxLines = 1,
                        )
                    )
                    .addContent(text(line.layoutString, typography = Typography.BODY_SMALL, color = SUB, maxLines = 2))
                    .build()
            }
        }

        /** 「【演练】地震预警 M6.1」 and the place on red. */
        private fun MaterialScope.alertCard(context: Context, alert: WatchAlert, onClick: Clickable): LayoutElementBuilders.LayoutElement {
            val title = buildString {
                if (alert.drill) append(context.getString(R.string.alert_drill_prefix))
                append(context.getString(R.string.tile_alert, PhaseText.magnitude(alert.magnitude)))
            }
            return card(
                onClick = onClick,
                modifier = LayoutModifier.background(ALERT_CARD).clip(CARD_RADIUS_DP),
                width = DimensionBuilders.expand(),
                contentPadding = padding(14f, 12f),
            ) {
                LayoutElementBuilders.Column.Builder()
                    .setWidth(DimensionBuilders.expand())
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(text(title.layoutString, typography = Typography.TITLE_MEDIUM, color = ALERT_TEXT, maxLines = 2))
                    .addContent(spacer(2f))
                    .addContent(text(alert.place.layoutString, typography = Typography.BODY_SMALL, color = ALERT_TEXT, maxLines = 2))
                    .build()
            }
        }

        private fun spacer(heightDp: Float): LayoutElementBuilders.Spacer =
            LayoutElementBuilders.Spacer.Builder().setHeight(DimensionBuilders.dp(heightDp)).build()

        /** The phase shape with its icon, as PhaseBadge draws it in the app (still, no morph). */
        private fun phaseBitmap(context: Context, phase: WatchPhase, px: Int): Bitmap {
            val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val tone = StatusTones.of(phase)
            val path = WatchShapes.forPhase(phase).toPath()
            path.transform(android.graphics.Matrix().apply { setScale(px.toFloat(), px.toFloat()) })
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tone.content.toArgb() })
            ContextCompat.getDrawable(context, PhaseText.icon(phase))?.mutate()?.let { icon ->
                val size = (px * 0.42f).roundToInt()
                val inset = (px - size) / 2
                icon.setBounds(inset, inset, inset + size, inset + size)
                icon.setTint(tone.container.toArgb())
                icon.draw(canvas)
            }
            return bitmap
        }

        private fun openAction(context: Context, activity: Class<*>, id: String): Clickable =
            clickable(ActionBuilders.launchAction(ComponentName(context, activity)), id)

        /** Share of the phase colour in the card background (design: 26 % over black). */
        private const val CARD_TINT = 0.26f
        private const val CARD_RADIUS_DP = 26f
        private val TEXT: LayoutColor = 0xFFF1F3F5.toInt().argb
        private val SUB: LayoutColor = 0xFFC5CCD3.toInt().argb
        private val ALERT_CARD: LayoutColor = 0xFF5C0008.toInt().argb
        private val ALERT_TEXT: LayoutColor = 0xFFFFC9C4.toInt().argb

        private val SCHEME = ColorScheme(
            primary = 0xFF9BCBF9.toInt().argb,
            onPrimary = 0xFF00325A.toInt().argb,
            primaryContainer = 0xFF174A73.toInt().argb,
            onPrimaryContainer = 0xFFD2E4F7.toInt().argb,
            surfaceContainer = 0xFF1F2429.toInt().argb,
            onSurface = 0xFFE8EAED.toInt().argb,
            onSurfaceVariant = 0xFFAEB4BB.toInt().argb,
            background = 0xFF000000.toInt().argb,
            onBackground = 0xFFE8EAED.toInt().argb,
            error = 0xFFF2B8B5.toInt().argb,
            onError = 0xFF601410.toInt().argb,
            errorContainer = 0xFF8C1D18.toInt().argb,
            onErrorContainer = 0xFFF9DEDC.toInt().argb,
        )
    }
}
