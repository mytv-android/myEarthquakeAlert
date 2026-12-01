package com.github.mytv.myearthquakealert.ui.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.data.repository.UserSettings
import com.github.mytv.myearthquakealert.domain.AlertEvaluator
import com.github.mytv.myearthquakealert.domain.DrillScenario
import com.github.mytv.myearthquakealert.domain.SeismicCalculator
import com.github.mytv.myearthquakealert.service.AlertTier
import com.github.mytv.myearthquakealert.ui.components.ChoiceGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsPageScaffold
import com.github.mytv.myearthquakealert.ui.theme.AlertRed
import com.github.mytv.myearthquakealert.ui.theme.Numerals
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.csisColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** 从几度开始提醒: 0 = 不限. */
private val RemindOptions = listOf(0, 2, 3, 4, 5)

/** 从几度开始全屏. */
private val StrongOptions = listOf(4, 5, 6, 7)

/** 最低震级: 0 = 不限. */
private val MagnitudeOptions = listOf(0.0, 3.0, 4.0, 5.0, 6.0)

/** Magnitude of the 芦山 example (the 2022-06-01 M6.1, the same event as the drill). */
private const val EXAMPLE_MAGNITUDE = 6.1

/**
 * Index of the option nearest to [value]; a tie goes to the lower option (a stored 3.5 shows
 * M3, the more permissive pill). The page states the stored value when it is not an option.
 */
internal fun nearestOption(options: List<Double>, value: Double): Int =
    options.indices.minWith(compareBy<Int> { abs(options[it] - value) }.thenBy { options[it] })

/**
 * 设置 › 预警条件 (redesign VIEWS.thresholds): the merged 预警阈值 + 强震阈值. The CSIS scale
 * shows which degrees are only recorded, reminded and taken over full screen; three rows of
 * equal-width options replace the sliders; options that would cross the other threshold are
 * greyed out; an example with the 芦山 M6.1 tells what the current settings would do here.
 */
@Composable
internal fun ThresholdsPage(env: SettingsEnv, onBack: (() -> Unit)?) {
    val settings = env.settings
    val actions = env.actions
    val remind = settings.actionMinIntensity
    val strong = settings.intenseThreshold
    val magnitude = settings.actionMinMagnitude

    val remindIndex = nearestOption(RemindOptions.map(Int::toDouble), remind.toDouble())
    val strongIndex = nearestOption(StrongOptions.map(Int::toDouble), strong.toDouble())
    val magnitudeIndex = nearestOption(MagnitudeOptions, magnitude)
    val any = stringResource(R.string.pg_value_any)

    SettingsPageScaffold(
        title = stringResource(R.string.rs_thresholds),
        subtitle = stringResource(R.string.rs_thr_desc),
        onBack = onBack,
    ) {
        item(key = "scale") { IntensityScale(remind, strong) }
        item(key = "remind") {
            ChoiceGroup(
                title = stringResource(R.string.rs_thr_remind_title),
                description = withActual(
                    stringResource(R.string.rs_thr_remind_desc),
                    if (remind !in RemindOptions) intensityLabel(remind) else null,
                ),
                options = RemindOptions.map { if (it == 0) any else stringResource(R.string.pg_value_intensity, it) },
                selected = remindIndex,
                enabled = { i -> RemindOptions[i] == 0 || RemindOptions[i] < strong },
                onSelect = { i -> actions.edit { updateActionMinIntensity(RemindOptions[i]) } },
            )
        }
        item(key = "strong") {
            ChoiceGroup(
                title = stringResource(R.string.rs_thr_strong_title),
                description = withActual(
                    stringResource(R.string.rs_thr_strong_desc),
                    if (strong !in StrongOptions) stringResource(R.string.pg_value_intensity, strong) else null,
                ),
                options = StrongOptions.map { stringResource(R.string.pg_value_intensity, it) },
                selected = strongIndex,
                enabled = { i -> remind <= 0 || StrongOptions[i] > remind },
                onSelect = { i -> actions.edit { updateIntenseThreshold(StrongOptions[i]) } },
            )
        }
        item(key = "magnitude") {
            ChoiceGroup(
                title = stringResource(R.string.rs_thr_mag_title),
                description = withActual(
                    stringResource(R.string.rs_thr_mag_desc),
                    if (MagnitudeOptions.none { abs(it - magnitude) < 1e-6 }) "M" + magnitudeValue(magnitude) else null,
                ),
                options = MagnitudeOptions.map { if (it <= 0.0) any else "M" + it.roundToInt() },
                selected = magnitudeIndex,
                onSelect = { i -> actions.edit { updateActionMinMagnitude(MagnitudeOptions[i]) } },
            )
        }
        item(key = "example") { ExampleBox(settings) }
    }
}

@Composable
private fun intensityLabel(value: Int): String =
    if (value <= 0) stringResource(R.string.pg_value_any) else stringResource(R.string.pg_value_intensity, value)

/** "低于这个烈度只记录，不打扰。当前设置为 1 度。" when the stored value is between options. */
@Composable
private fun withActual(description: String, actual: String?): String =
    if (actual == null) description else stringResource(R.string.rs_thr_desc_actual, description, actual)

/** 12 CSIS cells: dimmed where only recorded, a primary bar where reminded, red where full screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntensityScale(remind: Int, strong: Int) {
    val primary = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outlineVariant
    val scaleLabel = stringResource(R.string.pg_csis_scale)
    Column(Modifier.fillMaxWidth().padding(start = Spacing.page, end = Spacing.page, top = 6.dp)) {
        Row(
            Modifier.fillMaxWidth().semantics { contentDescription = scaleLabel },
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for (level in 1..12) {
                val full = level >= strong
                val reminded = !full && (remind <= 0 || level >= remind)
                val shape = when (level) {
                    1 -> RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp, topEnd = 6.dp, bottomEnd = 6.dp)
                    12 -> RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 14.dp, bottomEnd = 14.dp)
                    else -> RoundedCornerShape(6.dp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .alpha(if (full || reminded) 1f else 0.26f)
                            .clip(shape)
                            .background(csisColor(level)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            level.toString(),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = Numerals, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                            color = if (level <= 6) Color(0xFF16191E) else Color.White,
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (full) AlertRed else if (reminded) primary else line),
                    )
                }
            }
        }
        val remindFrom = if (remind <= 1) 1 else remind
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (remind > 1) LegendItem(line, stringResource(R.string.rs_thr_legend_record, minOf(remind, strong) - 1))
            if (remindFrom <= strong - 1) LegendItem(primary, stringResource(R.string.rs_thr_legend_remind, remindFrom, strong - 1))
            LegendItem(AlertRed, stringResource(R.string.rs_thr_legend_full, strong))
        }
    }
}

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(width = 16.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The user's position for the example: the manual place, else the last resolved location. */
@Composable
private fun rememberExampleLocation(settings: UserSettings): Pair<Double, Double>? {
    val context = LocalContext.current
    val manualLat = settings.manualLatitude
    val manualLon = settings.manualLongitude
    val manual = settings.locationMode == LocationMode.MANUAL && manualLat != null && manualLon != null
    val location by produceState<Pair<Double, Double>?>(null, manual, manualLat, manualLon) {
        value = if (manual) {
            manualLat!! to manualLon!!
        } else {
            val app = context.applicationContext as MyEarthQuakeAlertApp
            withContext(Dispatchers.IO) { runCatching { app.locationProvider.cached() }.getOrNull() }
                ?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
                ?.let { it.latitude to it.longitude }
        }
    }
    return location
}

/**
 * 以芦山 6.1 级为例 (redesign .example): distance, the estimated intensity here and what the
 * current settings would do, evaluated exactly as the service does ([AlertEvaluator.tierOf]).
 * The intensity is shown truncated so it agrees with the threshold comparison.
 */
@Composable
private fun ExampleBox(settings: UserSettings) {
    val location = rememberExampleLocation(settings)
    val text: AnnotatedString = if (location == null) {
        AnnotatedString(stringResource(R.string.rs_thr_example_noloc))
    } else {
        val distance = SeismicCalculator.haversineDistance(location.first, location.second, DrillScenario.LUSHAN_LATITUDE, DrillScenario.LUSHAN_LONGITUDE)
        val csis = SeismicCalculator.calcLocalIntensity(EXAMPLE_MAGNITUDE, DrillScenario.LUSHAN_DEPTH_KM, distance)
        val tier = AlertEvaluator.tierOf(csis, EXAMPLE_MAGNITUDE, settings.actionMinMagnitude, settings.actionMinIntensity, settings.intenseThreshold)
        val degree = csis.toInt()
        val intensity = if (degree < 1) stringResource(R.string.rs_thr_example_unfelt) else stringResource(R.string.pg_value_intensity, degree)
        val outcome = stringResource(
            when {
                tier == AlertTier.STRONG -> R.string.rs_thr_out_strong
                tier == AlertTier.REMIND -> R.string.rs_thr_out_remind
                settings.actionMinMagnitude > EXAMPLE_MAGNITUDE -> R.string.rs_thr_out_record_mag
                else -> R.string.rs_thr_out_record
            }
        )
        val full = stringResource(R.string.rs_thr_example, String.format(Locale.ROOT, "%d", distance.roundToInt()), intensity, outcome)
        boldParts(full, listOf(intensity, outcome))
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 25.sp),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.page, end = Spacing.page, top = 32.dp, bottom = 36.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp),
    )
}

/** [text] with every first occurrence of [parts] in semibold. */
private fun boldParts(text: String, parts: List<String>): AnnotatedString = buildAnnotatedString {
    append(text)
    var from = 0
    parts.forEach { part ->
        val at = text.indexOf(part, from)
        if (part.isNotEmpty() && at >= 0) {
            addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), at, at + part.length)
            from = at + part.length
        }
    }
}
