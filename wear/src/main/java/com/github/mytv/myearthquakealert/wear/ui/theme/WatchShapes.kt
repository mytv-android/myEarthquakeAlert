package com.github.mytv.myearthquakealert.wear.ui.theme

import android.graphics.Matrix
import android.graphics.Typeface
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import androidx.graphics.shapes.transformed
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.github.mytv.myearthquakealert.wear.data.WatchPhase
import com.github.mytv.myearthquakealert.wear.presentation.PhaseText
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Expressive shapes of the watch, one per phase and the same as the phone's StatusShape
 * (Material 3 Expressive `MaterialShapes`, rebuilt here from the same points because the
 * watch has no phone Material 3): 监测中 9-sided cookie, 重连中 / 等待同步 4-leaf clover, 备用通道
 * gem, 受限 triangle, 已暂停 pill, 已关闭 rounded square, plus the watch-only 手机未连接 circle and
 * 独立监测 pentagon. Connecting phases show the loading morph (cookie9 → pentagon → clover4 →
 * gem → sunny → squircle, 650 ms each, back-out easing). All polygons fill the unit square.
 */
object WatchShapes {

    val Cookie9: RoundedPolygon = RoundedPolygon.star(9, radius = 1f, innerRadius = 0.8f, rounding = CornerRounding(0.5f)).rotate(-90f).normalized()
    val Clover4: RoundedPolygon = custom(listOf(Pnr(0.5f, 0.074f), Pnr(0.725f, -0.099f, CornerRounding(0.476f))), reps = 4, mirroring = true)
    val Gem: RoundedPolygon = custom(
        listOf(
            Pnr(0.499f, 1.023f, CornerRounding(0.241f, 0.778f)),
            Pnr(-0.005f, 0.792f, CornerRounding(0.208f)),
            Pnr(0.073f, 0.258f, CornerRounding(0.228f)),
            Pnr(0.433f, -0f, CornerRounding(0.491f)),
        ),
        reps = 1,
        mirroring = true,
    )
    val Pentagon: RoundedPolygon = custom(
        listOf(
            Pnr(0.5f, -0.009f, CornerRounding(0.172f)),
            Pnr(1.03f, 0.365f, CornerRounding(0.164f)),
            Pnr(0.828f, 0.97f, CornerRounding(0.169f)),
        ),
        reps = 1,
        mirroring = true,
    )
    val Pill: RoundedPolygon = custom(
        listOf(Pnr(0.961f, 0.039f, CornerRounding(0.426f)), Pnr(1.001f, 0.428f), Pnr(1f, 0.609f, CornerRounding(1f))),
        reps = 2,
        mirroring = true,
    )
    val Triangle: RoundedPolygon = RoundedPolygon(3, radius = 1f, rounding = CornerRounding(0.2f)).rotate(-90f).normalized()
    val Square: RoundedPolygon = RoundedPolygon.rectangle(width = 1f, height = 1f, rounding = CornerRounding(0.3f)).normalized()
    val Circle: RoundedPolygon = RoundedPolygon.circle(numVertices = 10).normalized()
    val SoftBurst: RoundedPolygon = custom(
        listOf(Pnr(0.193f, 0.277f, CornerRounding(0.053f)), Pnr(0.176f, 0.055f, CornerRounding(0.053f))),
        reps = 10,
        mirroring = false,
    )
    private val Sunny: RoundedPolygon = RoundedPolygon.star(8, radius = 1f, innerRadius = 0.82f, rounding = CornerRounding(0.12f), innerRounding = CornerRounding(0.12f)).normalized()
    private val Squircle: RoundedPolygon = RoundedPolygon.rectangle(width = 2f, height = 2f, rounding = CornerRounding(0.62f, smoothing = 1f)).normalized()

    val Loader: List<RoundedPolygon> = listOf(Cookie9, Pentagon, Clover4, Gem, Sunny, Squircle)

    /**
     * The phase's still shape. The loading phases morph in the app ([isLoading]); where nothing
     * can move (tile) CONNECTING shows the loading indicator's first shape, the soft burst.
     */
    fun forPhase(phase: WatchPhase): RoundedPolygon = when (phase) {
        WatchPhase.MONITORING -> Cookie9
        WatchPhase.CONNECTING -> SoftBurst
        WatchPhase.RECONNECTING, WatchPhase.WAITING -> Clover4
        WatchPhase.DEGRADED -> Gem
        WatchPhase.LIMITED -> Triangle
        WatchPhase.PAUSED -> Pill
        WatchPhase.OFF -> Square
        WatchPhase.DISCONNECTED -> Circle
        WatchPhase.STANDALONE -> Pentagon
    }

    fun isLoading(phase: WatchPhase): Boolean =
        phase == WatchPhase.CONNECTING || phase == WatchPhase.RECONNECTING || phase == WatchPhase.WAITING

    private fun RoundedPolygon.rotate(degrees: Float): RoundedPolygon =
        transformed(Matrix().apply { setRotate(degrees) })

    /** A point with its corner rounding (MaterialShapes' PointNRound). */
    private class Pnr(val x: Float, val y: Float, val r: CornerRounding = CornerRounding.Unrounded)

    /**
     * MaterialShapes' customPolygon: [points] repeated [reps] times around the centre, every
     * other copy mirrored when [mirroring].
     */
    private fun custom(points: List<Pnr>, reps: Int, mirroring: Boolean): RoundedPolygon {
        val cx = 0.5f
        val cy = 0.5f
        val actual = if (mirroring) {
            val angles = points.map { degrees(atan2(it.y - cy, it.x - cx)) }
            val distances = points.map { hypot(it.x - cx, it.y - cy) }
            val actualReps = reps * 2
            val section = 360f / actualReps
            buildList {
                for (rep in 0 until actualReps) {
                    for (index in points.indices) {
                        val i = if (rep % 2 == 0) index else points.lastIndex - index
                        if (i > 0 || rep % 2 == 0) {
                            val a = radians(section * rep + if (rep % 2 == 0) angles[i] else section - angles[i] + 2 * angles[0])
                            add(Pnr(cos(a) * distances[i] + cx, sin(a) * distances[i] + cy, points[i].r))
                        }
                    }
                }
            }
        } else {
            val n = points.size
            (0 until n * reps).map {
                val p = points[it % n]
                val a = radians((it / n) * 360f / reps)
                val dx = p.x - cx
                val dy = p.y - cy
                Pnr(dx * cos(a) - dy * sin(a) + cx, dx * sin(a) + dy * cos(a) + cy, p.r)
            }
        }
        return RoundedPolygon(
            vertices = FloatArray(actual.size * 2) { if (it % 2 == 0) actual[it / 2].x else actual[it / 2].y },
            perVertexRounding = actual.map { it.r },
            centerX = cx,
            centerY = cy,
        ).normalized()
    }

    private fun degrees(radians: Float): Float = radians * 180f / PI.toFloat()
    private fun radians(degrees: Float): Float = degrees / 360f * 2f * PI.toFloat()
}

/** Narrow numerals of the redesign (phone theme/Type.kt Numerals): sans-serif-condensed. */
val Numerals: FontFamily = FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))

/** Approximates the design's back-out easing. */
private val BackOut = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

private fun DrawScope.drawPolygonPath(path: android.graphics.Path, color: Color) {
    val m = Matrix().apply { setScale(size.width, size.height) }
    path.transform(m)
    drawPath(path.asComposePath(), color)
}

/** A unit-square polygon filled with [color] at this canvas' size. */
@Composable
fun PolygonShape(polygon: RoundedPolygon, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawPolygonPath(polygon.toPath(), color)
    }
}

/** The loading morph, looping through [WatchShapes.Loader] while slowly turning. */
@Composable
fun LoadingShape(color: Color, modifier: Modifier = Modifier) {
    val morphs = remember {
        val shapes = WatchShapes.Loader
        shapes.indices.map { Morph(shapes[it], shapes[(it + 1) % shapes.size]) }
    }
    val transition = rememberInfiniteTransition(label = "loader")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = morphs.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(STEP_MS * morphs.size, easing = LinearEasing)),
        label = "morph",
    )
    Canvas(modifier) {
        val index = t.toInt().coerceIn(0, morphs.lastIndex)
        val progress = BackOut.transform((t - floor(t)).coerceIn(0f, 1f))
        rotate(t * 360f / morphs.size / 2f) {
            drawPolygonPath(morphs[index].toPath(progress), color)
        }
    }
}

private const val STEP_MS = 650

/**
 * The phase shape (58 dp in the design) with the phase icon inside, in the phase colour —
 * the same shape, colour and icon as the phone's StatusShape. Connecting phases morph;
 * 正在连接 is the bare morph, as on the phone.
 */
@Composable
fun PhaseBadge(phase: WatchPhase, size: Dp = 58.dp, modifier: Modifier = Modifier) {
    val tone = StatusTones.of(phase)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (WatchShapes.isLoading(phase)) {
            LoadingShape(tone.content, Modifier.size(size))
        } else {
            PolygonShape(WatchShapes.forPhase(phase), tone.content, Modifier.size(size))
        }
        if (PhaseText.showsIcon(phase)) {
            Icon(
                painter = painterResource(PhaseText.icon(phase)),
                contentDescription = null,
                tint = tone.container,
                modifier = Modifier.size(size * 0.42f),
            )
        }
    }
}

/** The local intensity in a CSIS-coloured rounded square (design .w-int i: 22 dp, radius 7). */
@Composable
fun IntensityChip(intensity: Double, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    val color = Csis.color(intensity)
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * (7f / 22f))).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = (intensity + 0.5).toInt().coerceIn(0, 12).toString(),
            color = Csis.contentOn(color),
            fontSize = (size.value * 0.6f).sp,
            fontFamily = Numerals,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** Magnitude chip of a quake row (design .w-row.q b: 34 × 30 dp, radius 10), CSIS-coloured. */
@Composable
fun MagnitudeChip(magnitude: Double, intensity: Double, modifier: Modifier = Modifier) {
    val color = Csis.color(intensity)
    Box(
        modifier.size(width = 34.dp, height = 30.dp).clip(RoundedCornerShape(10.dp)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = PhaseText.magnitude(magnitude),
            color = Csis.contentOn(color),
            fontSize = 14.sp,
            fontFamily = Numerals,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
