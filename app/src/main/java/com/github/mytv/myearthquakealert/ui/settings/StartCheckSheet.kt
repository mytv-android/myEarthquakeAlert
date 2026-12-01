package com.github.mytv.myearthquakealert.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.ui.components.SheetActions
import com.github.mytv.myearthquakealert.ui.components.SheetHeader
import com.github.mytv.myearthquakealert.ui.settings.components.BoardDivider
import com.github.mytv.myearthquakealert.ui.settings.components.RowFix
import com.github.mytv.myearthquakealert.ui.settings.components.RowOk
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsBoard
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsSheet
import com.github.mytv.myearthquakealert.ui.settings.components.SwitchSettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.WarnNote

/** Label of the button that resolves [requirement]. */
@Composable
internal fun fixLabel(requirement: DeliveryRequirement): String = stringResource(
    when (requirement) {
        DeliveryRequirement.NOTIFICATIONS, DeliveryRequirement.LOCATION -> R.string.pg_fix_grant
        DeliveryRequirement.OVERLAY, DeliveryRequirement.FULL_SCREEN_INTENT -> R.string.pg_fix_enable
        DeliveryRequirement.BATTERY_OPTIMIZATION, DeliveryRequirement.DND_ACCESS, DeliveryRequirement.AUTO_START -> R.string.pg_fix_settings
    }
)

/** Trailing element of a requirement row: a check when met, a small tonal fix button when not. */
@Composable
internal fun RequirementStatus(requirement: DeliveryRequirement, met: Boolean, onFix: (DeliveryRequirement) -> Unit) {
    if (met) RowOk() else RowFix(fixLabel(requirement)) { onFix(requirement) }
}

/**
 * 开启后台监测 (redesign SHEETS.preflight): what decides whether alerts get through, each with
 * its fix, plus 开机自动启动. Missing items never block switching on; the note says what
 * switching on now means.
 */
@Composable
internal fun StartCheckSheet(env: SettingsEnv, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val formats = env.formats
    val rows = StartCheckRequirements.filter { it != DeliveryRequirement.FULL_SCREEN_INTENT || Build.VERSION.SDK_INT >= 34 }
    val missing = rows.filter { it in env.missing }
    val hard = missing.any { it.required }
    SettingsSheet(onDismiss) {
        SheetHeader(
            title = stringResource(R.string.pg_start_check_title),
            description = stringResource(R.string.pg_start_check_desc),
        )
        SettingsBoard {
            rows.forEachIndexed { index, requirement ->
                if (index > 0) BoardDivider()
                SettingsRow(
                    title = formats.requirementLabel(requirement),
                    subtitle = formats.requirementDescription(requirement),
                    trailing = { RequirementStatus(requirement, requirement !in env.missing, env.actions::fix) },
                )
            }
            BoardDivider()
            SwitchSettingsRow(
                title = stringResource(R.string.boot_start),
                subtitle = stringResource(R.string.boot_start_on_direct),
                checked = env.settings.bootStart,
                onCheckedChange = { on -> env.actions.edit { updateBootStart(on) } },
            )
        }
        if (missing.isNotEmpty()) {
            WarnNote(
                text = if (hard) {
                    stringResource(R.string.pg_start_check_missing, missing.size)
                } else {
                    stringResource(R.string.rs_start_missing_optional, missing.size)
                },
                modifier = Modifier.padding(top = 14.dp),
            )
        }
        SheetActions(
            primary = stringResource(R.string.pg_start_check_confirm),
            onPrimary = onConfirm,
            secondary = stringResource(R.string.cancel),
            onSecondary = onDismiss,
        )
    }
}
