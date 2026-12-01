package com.github.mytv.myearthquakealert.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CrisisAlert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tablet
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.LayoutOverride
import com.github.mytv.myearthquakealert.ui.adaptive.LayoutKind
import com.github.mytv.myearthquakealert.ui.adaptive.LayoutSource
import com.github.mytv.myearthquakealert.ui.adaptive.SessionLayout
import com.github.mytv.myearthquakealert.ui.components.LayoutThumbnail
import com.github.mytv.myearthquakealert.ui.main.LocalShellNavigator
import com.github.mytv.myearthquakealert.ui.settings.components.BoardDivider
import com.github.mytv.myearthquakealert.ui.settings.components.BoardRadioRow
import com.github.mytv.myearthquakealert.ui.settings.components.InfoNote
import com.github.mytv.myearthquakealert.ui.settings.components.NoteInset
import com.github.mytv.myearthquakealert.ui.settings.components.RowActionIcon
import com.github.mytv.myearthquakealert.ui.settings.components.RowValue
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsBoard
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsPageScaffold
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.SwitchSettingsRow
import com.github.mytv.myearthquakealert.ui.theme.Spacing

private fun kindIcon(kind: LayoutKind): ImageVector = when (kind) {
    LayoutKind.PHONE -> Icons.Filled.Smartphone
    LayoutKind.MEDIUM -> Icons.Filled.VerticalSplit
    LayoutKind.TABLET -> Icons.Filled.Tablet
    LayoutKind.TV -> Icons.Filled.Tv
    LayoutKind.KIOSK -> Icons.Filled.ViewQuilt
}

/**
 * 设置 › 显示 › 界面布局 (redesign VIEWS.layout): the five layouts with thumbnails, what 自动
 * decides on this device, the fold options, 仅本次会话 (the shell's one 切换布局 sheet) and
 * 恢复默认.
 */
@Composable
internal fun LayoutPage(env: SettingsEnv, onBack: (() -> Unit)?) {
    val settings = env.settings
    val layout = env.layout
    val actions = env.actions
    val navigator = LocalShellNavigator.current
    val session by SessionLayout.override.collectAsStateWithLifecycle()
    val isDefault = settings.layoutOverride == LayoutOverride.AUTO && settings.spanHinge && settings.tabletopSplit && !settings.singleScreen && session == null

    SettingsPageScaffold(title = stringResource(R.string.pg_layout), onBack = onBack) {
        item(key = "options") {
            Box(Modifier.padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)) {
                SettingsBoard(Modifier.selectableGroup()) {
                    LayoutOverride.entries.forEachIndexed { index, option ->
                        if (index > 0) BoardDivider()
                        BoardRadioRow(
                            title = overrideLabel(option),
                            description = overrideDescription(option),
                            selected = settings.layoutOverride == option,
                            onSelect = { actions.edit { updateLayoutOverride(option) } },
                            trailing = { LayoutThumbnail(option) },
                        )
                    }
                }
            }
        }
        item(key = "auto") {
            val facts = layoutFacts(layout)
            val effective = if (layout.source != LayoutSource.AUTO) {
                "\n" + stringResource(R.string.pg_layout_effective, layoutKindLabel(layout.kind), layoutSourceLabel(layout.source))
            } else {
                ""
            }
            InfoNote(
                title = stringResource(R.string.pg_layout_current_auto, layoutKindLabel(layout.autoKind)),
                text = facts + effective,
                icon = kindIcon(layout.autoKind),
                modifier = NoteInset,
            )
        }
        item(key = "fold") {
            SettingsGroup(stringResource(R.string.pg_group_fold)) {
                row {
                    SwitchSettingsRow(
                        title = stringResource(R.string.pg_span_hinge),
                        subtitle = stringResource(R.string.pg_span_hinge_desc),
                        checked = settings.spanHinge,
                        onCheckedChange = { on -> actions.edit { updateSpanHinge(on) } },
                    )
                }
                row {
                    SwitchSettingsRow(
                        title = stringResource(R.string.pg_tabletop_split),
                        subtitle = stringResource(R.string.pg_tabletop_split_desc),
                        checked = settings.tabletopSplit,
                        onCheckedChange = { on -> actions.edit { updateTabletopSplit(on) } },
                    )
                }
                row {
                    SwitchSettingsRow(
                        title = stringResource(R.string.pg_single_screen),
                        subtitle = stringResource(R.string.pg_single_screen_desc),
                        checked = settings.singleScreen,
                        onCheckedChange = { on -> actions.edit { updateSingleScreen(on) } },
                    )
                }
            }
        }
        item(key = "session") {
            SettingsGroup(stringResource(R.string.pg_group_session)) {
                row {
                    val current = session
                    SettingsRow(
                        title = stringResource(R.string.pg_layout_session),
                        subtitle = if (current != null) {
                            stringResource(R.string.pg_layout_session_active, overrideLabel(current))
                        } else {
                            stringResource(R.string.pg_layout_session_idle)
                        },
                        onClick = navigator.chooseLayout,
                        trailing = { RowValue(if (current != null) overrideLabel(current) else stringResource(R.string.rs_layout_session_none)) },
                    )
                }
                row {
                    SettingsRow(
                        title = stringResource(R.string.pg_layout_reset),
                        subtitle = stringResource(R.string.pg_layout_reset_desc),
                        enabled = !isDefault,
                        onClick = {
                            SessionLayout.override.value = null
                            actions.edit {
                                updateLayoutOverride(LayoutOverride.AUTO)
                                updateSpanHinge(true)
                                updateTabletopSplit(true)
                                updateSingleScreen(false)
                            }
                        },
                        trailing = { RowActionIcon(Icons.Filled.RestartAlt) },
                    )
                }
            }
        }
        item(key = "alert") { InfoNote(stringResource(R.string.pg_layout_alert_note), NoteInset, icon = Icons.Filled.CrisisAlert) }
    }
}
