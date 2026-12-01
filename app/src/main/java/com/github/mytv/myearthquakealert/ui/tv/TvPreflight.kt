package com.github.mytv.myearthquakealert.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.ui.components.requirementTitle
import com.github.mytv.myearthquakealert.ui.overview.preflightRequirements
import com.github.mytv.myearthquakealert.ui.settings.fixLabel

/**
 * 开启后台监测 on the TV (redesign TVPRE, .tvdlg): the same requirements as the phone
 * preflight, one focusable row each — OK on a missing one opens its fix — then 开机自动启动
 * (OK toggles it), a note when something is missing, and 取消 / 开启监测. Missing items
 * never block switching on. With [alreadyOn] it is the 送达检查 of a running service.
 */
@Composable
internal fun TvPreflightDialog(
    missing: Set<DeliveryRequirement>,
    locationAuto: Boolean,
    bootStart: Boolean,
    onFix: (DeliveryRequirement) -> Unit,
    onBootStartChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    alreadyOn: Boolean = false,
) {
    val rows = preflightRequirements(missing, locationAuto)
    val firstMissing = rows.firstOrNull { it in missing }
    val missingFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Focus starts on the first thing to fix, or on 开启监测 when nothing is missing.
        runCatching { (if (firstMissing != null) missingFocus else confirmFocus).requestFocus() }
    }

    TvDialog(onDismiss = onDismiss) {
        TvDialogTitle(stringResource(if (alreadyOn) R.string.ui_preflight_title_fix else R.string.ui_preflight_title))
        TvDialogText(stringResource(R.string.rd_tv_preflight_desc))
        Column(
            Modifier
                .weight(1f, fill = false)
                .padding(top = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            rows.forEach { r ->
                val met = r !in missing
                RequirementRow(
                    title = requirementTitle(r),
                    onClick = { if (!met) onFix(r) },
                    focusRequester = if (r == firstMissing) missingFocus else null,
                ) {
                    if (met) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.ui_preflight_ok),
                            tint = TvColors.Ok,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Box(
                            Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(TvColors.FixChip)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(fixLabel(r), style = tvText(14f, FontWeight.Medium), color = TvColors.OnFixChip)
                        }
                    }
                }
            }
            RequirementRow(
                title = stringResource(R.string.boot_start),
                onClick = { onBootStartChange(!bootStart) },
            ) {
                Switch(
                    checked = bootStart,
                    onCheckedChange = null,
                    modifier = Modifier.focusProperties { canFocus = false },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = TvColors.Ring,
                        checkedThumbColor = TvColors.OnFocus,
                        uncheckedTrackColor = TvColors.Chip,
                        uncheckedThumbColor = TvColors.Muted,
                        uncheckedBorderColor = TvColors.Muted,
                    ),
                )
            }
        }
        val missingRequired = rows.count { it in missing && it.required }
        val missingTotal = rows.count { it in missing }
        if (missingTotal > 0) {
            Text(
                stringResource(
                    if (missingRequired > 0) R.string.ui_preflight_missing_required else R.string.ui_preflight_missing_optional,
                    missingTotal,
                ),
                style = tvText(14f, line = 1.5f),
                color = TvColors.Warn,
                modifier = Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp),
            )
        }
        TvDialogActions {
            if (!alreadyOn) TvButton(stringResource(R.string.cancel), onClick = onDismiss)
            TvButton(
                stringResource(if (alreadyOn) R.string.ui_done else R.string.ui_turn_on),
                onClick = onConfirm,
                primary = true,
                focusRequester = confirmFocus,
            )
        }
    }
}

/** One focusable row of the check (.tvdlg li): 52 dp, white inset ring and lift when focused. */
@Composable
private fun RequirementRow(
    title: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    trailing: @Composable () -> Unit,
) {
    TvSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        content = TvColors.Ink,
        focusedContainer = TvColors.FieldFocus,
        focusedContent = TvColors.Ink,
        focusedBorder = TvColors.Ink,
        focusRequester = focusRequester,
    ) {
        Row(
            Modifier.fillMaxWidth().align(Alignment.CenterStart).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = tvText(17f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            trailing()
        }
    }
}
