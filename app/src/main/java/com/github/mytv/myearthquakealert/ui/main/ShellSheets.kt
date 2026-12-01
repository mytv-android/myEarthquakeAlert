package com.github.mytv.myearthquakealert.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.domain.DrillScenario
import com.github.mytv.myearthquakealert.ui.components.SheetActions
import com.github.mytv.myearthquakealert.ui.components.SheetHeader
import com.github.mytv.myearthquakealert.ui.components.SheetOption
import com.github.mytv.myearthquakealert.ui.theme.status

/**
 * Bottom sheet frame shared by every sheet of the redesign (.sheet): fully expanded, 20 dp
 * sides, 26 dp below the last action, scrolls when taller than the window.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShellSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 26.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            content = content,
        )
    }
}

/** The options of a sheet, 4 dp apart, announced as one radio group. */
@Composable
fun SheetOptions(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

/**
 * Note under the options of a sheet: informational (.infonote, primary icon) or a warning
 * (.warnnote, amber tint and icon).
 */
@Composable
fun SheetNote(
    text: String,
    modifier: Modifier = Modifier,
    warning: Boolean = false,
    icon: ImageVector = if (warning) Icons.Outlined.Warning else Icons.Outlined.Info,
) {
    val colors = MaterialTheme.colorScheme
    val warn = MaterialTheme.status.warn
    val base = colors.surfaceContainerLowest
    Surface(
        modifier = modifier.fillMaxWidth().padding(top = 14.dp),
        shape = RoundedCornerShape(if (warning) 18.dp else 20.dp),
        color = if (warning) warn.copy(alpha = 0.16f).compositeOver(base) else base,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = if (warning) warn else colors.primary, modifier = Modifier.size(22.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp),
                color = if (warning) colors.onSurface else colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 模拟演练 (redesign SHEETS.drill): one sheet for the overview menu, the rail button and
 * 设置 › 工具. [onStart] runs the chosen scenario through the real alert path.
 */
@Composable
fun DrillSheet(onStart: (DrillScenario.Scenario) -> Unit, onDismiss: () -> Unit) {
    var choice by rememberSaveable { mutableStateOf(DrillScenario.Scenario.LUSHAN) }
    ShellSheet(onDismiss) {
        SheetHeader(stringResource(R.string.pg_drill_title), description = stringResource(R.string.pg_drill_desc))
        SheetOptions {
            DrillScenario.Scenario.entries.forEach { scenario ->
                SheetOption(
                    selected = scenario == choice,
                    title = drillTitle(scenario),
                    description = drillDescription(scenario),
                    onClick = { choice = scenario },
                )
            }
        }
        SheetActions(
            primary = stringResource(R.string.pg_drill_run),
            onPrimary = { onStart(choice) },
            secondary = stringResource(R.string.cancel),
            onSecondary = onDismiss,
        )
    }
}

@Composable
private fun drillTitle(scenario: DrillScenario.Scenario): String = when (scenario) {
    DrillScenario.Scenario.LUSHAN -> stringResource(R.string.pg_drill_lushan)
    DrillScenario.Scenario.NEAR -> stringResource(R.string.pg_drill_near)
    DrillScenario.Scenario.FAR -> stringResource(R.string.pg_drill_far)
}

@Composable
private fun drillDescription(scenario: DrillScenario.Scenario): String = when (scenario) {
    DrillScenario.Scenario.LUSHAN -> stringResource(R.string.pg_drill_lushan_desc)
    DrillScenario.Scenario.NEAR -> stringResource(R.string.pg_drill_near_desc)
    DrillScenario.Scenario.FAR -> stringResource(R.string.pg_drill_far_desc)
}
