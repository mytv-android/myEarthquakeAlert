package com.github.mytv.myearthquakealert.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.ThemeMode
import com.github.mytv.myearthquakealert.domain.DrillScenario
import com.github.mytv.myearthquakealert.ui.components.SheetActions
import com.github.mytv.myearthquakealert.ui.components.SheetHeader
import com.github.mytv.myearthquakealert.ui.components.SheetOption
import com.github.mytv.myearthquakealert.ui.settings.components.Formats
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsSheet
import java.util.Calendar

private enum class PauseChoice { ONE_HOUR, MORNING, OFF }

private fun sameDay(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

/**
 * 暂停后台监测 (redesign SHEETS.pause2) and, with [includeOff], 暂停或关闭后台监测？
 * (SHEETS.pause — the answer to switching monitoring off: pausing is offered first).
 * Already paused, it reads 调整暂停 and its second action resumes. 暂停到 08:00 names the
 * actual day (今天 / 明天).
 */
@Composable
internal fun PauseSheet(
    formats: Formats,
    now: Long,
    pausedUntil: Long,
    includeOff: Boolean,
    onPause: (Long) -> Unit,
    onResume: () -> Unit,
    onTurnOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    var choice by rememberSaveable { mutableStateOf(PauseChoice.ONE_HOUR) }
    val oneHour = SettingsActions.oneHourFrom(now)
    val morning = SettingsActions.nextMorning(now)
    val paused = pausedUntil > now && !includeOff
    SettingsSheet(onDismiss) {
        SheetHeader(
            title = stringResource(
                when {
                    includeOff -> R.string.pg_pause_or_off_title
                    paused -> R.string.rs_pause_adjust
                    else -> R.string.pg_pause_title
                }
            ),
            description = if (paused) {
                stringResource(R.string.rs_pause_current, formats.clockWithDay(pausedUntil, now))
            } else {
                stringResource(R.string.pg_pause_desc)
            },
        )
        SheetOption(
            selected = choice == PauseChoice.ONE_HOUR,
            title = stringResource(R.string.pg_pause_1h),
            description = stringResource(R.string.pg_pause_resumes_at, formats.clockWithDay(oneHour, now)),
            onClick = { choice = PauseChoice.ONE_HOUR },
        )
        SheetOption(
            selected = choice == PauseChoice.MORNING,
            title = stringResource(if (sameDay(morning, now)) R.string.rs_pause_morning_today else R.string.rs_pause_morning_tomorrow),
            description = stringResource(R.string.pg_pause_resumes_in, formats.duration(morning - now)),
            onClick = { choice = PauseChoice.MORNING },
        )
        if (includeOff) {
            SheetOption(
                selected = choice == PauseChoice.OFF,
                title = stringResource(R.string.pg_turn_off_fully),
                description = stringResource(R.string.pg_turn_off_fully_desc),
                onClick = { choice = PauseChoice.OFF },
            )
        }
        SheetActions(
            primary = stringResource(if (choice == PauseChoice.OFF) R.string.pg_turn_off_confirm else R.string.pg_pause_confirm),
            onPrimary = {
                when (choice) {
                    PauseChoice.ONE_HOUR -> onPause(oneHour)
                    PauseChoice.MORNING -> onPause(morning)
                    PauseChoice.OFF -> onTurnOff()
                }
                onDismiss()
            },
            secondary = stringResource(if (paused) R.string.pg_resume_now else R.string.cancel),
            onSecondary = {
                if (paused) onResume()
                onDismiss()
            },
        )
    }
}

/** 主题 (redesign SHEETS.theme): picking an option applies it and closes. */
@Composable
internal fun ThemeSheet(selected: ThemeMode, onSelect: (ThemeMode) -> Unit, onDismiss: () -> Unit) {
    SettingsSheet(onDismiss) {
        SheetHeader(title = stringResource(R.string.pg_theme))
        ThemeMode.entries.forEach { mode ->
            SheetOption(
                selected = mode == selected,
                title = themeLabel(mode),
                description = if (mode == ThemeMode.SYSTEM) stringResource(R.string.rs_theme_system_desc) else null,
                onClick = { onSelect(mode) },
            )
        }
    }
}

/** Name of a drill scenario (the 模拟演练 sheet lives in the shell; kept for reuse). */
@Composable
internal fun drillTitle(scenario: DrillScenario.Scenario): String = when (scenario.id) {
    "lushan" -> stringResource(R.string.pg_drill_lushan)
    "near" -> stringResource(R.string.pg_drill_near)
    "far" -> stringResource(R.string.pg_drill_far)
    else -> scenario.name
}

@Composable
internal fun drillDescription(scenario: DrillScenario.Scenario): String? = when (scenario.id) {
    "lushan" -> stringResource(R.string.pg_drill_lushan_desc)
    "near" -> stringResource(R.string.pg_drill_near_desc)
    "far" -> stringResource(R.string.pg_drill_far_desc)
    else -> null
}
