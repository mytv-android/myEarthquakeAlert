package com.github.mytv.myearthquakealert.ui.main

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CrisisAlert
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.LayoutOverride
import com.github.mytv.myearthquakealert.ui.adaptive.LayoutKind
import com.github.mytv.myearthquakealert.ui.adaptive.Posture
import com.github.mytv.myearthquakealert.ui.adaptive.ResolvedLayout
import com.github.mytv.myearthquakealert.ui.components.LayoutThumbnail
import com.github.mytv.myearthquakealert.ui.components.SheetHeader
import com.github.mytv.myearthquakealert.ui.components.SheetOption

@Composable
fun layoutKindLabel(kind: LayoutKind): String = stringResource(
    when (kind) {
        LayoutKind.PHONE -> R.string.ui_layout_phone
        LayoutKind.MEDIUM -> R.string.ui_layout_medium
        LayoutKind.TABLET -> R.string.ui_layout_tablet
        LayoutKind.TV -> R.string.ui_layout_tv
        LayoutKind.KIOSK -> R.string.ui_layout_kiosk
    },
)

@Composable
private fun overrideTitle(o: LayoutOverride): String = stringResource(
    when (o) {
        LayoutOverride.AUTO -> R.string.ui_layout_auto
        LayoutOverride.PHONE -> R.string.ui_layout_phone
        LayoutOverride.TABLET -> R.string.ui_layout_tablet
        LayoutOverride.TV -> R.string.ui_layout_tv
        LayoutOverride.KIOSK -> R.string.ui_layout_kiosk
    },
)

/** "自动" / "手机" … — the stored layout as 不临时切换 names it (no "（推荐）"). */
@Composable
private fun overrideLabel(o: LayoutOverride): String =
    if (o == LayoutOverride.AUTO) stringResource(R.string.rd_layout_auto_plain) else overrideTitle(o)

@Composable
private fun overrideDescription(o: LayoutOverride): String = stringResource(
    when (o) {
        LayoutOverride.AUTO -> R.string.ui_layout_auto_desc
        LayoutOverride.PHONE -> R.string.ui_layout_phone_desc
        LayoutOverride.TABLET -> R.string.ui_layout_tablet_desc
        LayoutOverride.TV -> R.string.ui_layout_tv_desc
        LayoutOverride.KIOSK -> R.string.ui_layout_kiosk_desc
    },
)

/**
 * 切换布局 (redesign SHEETS.layout) — the one layout sheet behind the overview menu, the
 * rail item, the TV Menu key and 设置 › 界面布局 › 仅本次会话. The choice applies for this
 * session only ([com.github.mytv.myearthquakealert.ui.adaptive.SessionLayout]); 不临时切换
 * (`null`) goes back to [stored], the layout chosen in 设置.
 */
@Composable
fun LayoutChooserSheet(
    stored: LayoutOverride,
    session: LayoutOverride?,
    onSelect: (LayoutOverride?) -> Unit,
    onDismiss: () -> Unit,
) {
    ShellSheet(onDismiss) {
        SheetHeader(stringResource(R.string.ui_switch_layout), description = stringResource(R.string.ui_layout_session_desc))
        SheetOptions {
            SheetOption(
                selected = session == null,
                title = stringResource(R.string.rd_layout_none),
                description = stringResource(R.string.rd_layout_none_desc, overrideLabel(stored)),
                onClick = { onSelect(null) },
            )
            LayoutOverride.entries.forEach { option ->
                SheetOption(
                    selected = session == option,
                    title = overrideTitle(option),
                    description = overrideDescription(option),
                    onClick = { onSelect(option) },
                    trailing = { LayoutThumbnail(option) },
                )
            }
        }
        SheetNote(stringResource(R.string.ui_layout_alert_note), icon = Icons.Outlined.CrisisAlert)
    }
}

/** "紧凑宽度 · 390 × 870 dp · 竖屏 · 触摸" (design scrLayout). */
@Composable
fun autoDetails(layout: ResolvedLayout): String {
    val width = stringResource(
        when {
            layout.widthDp < 600 -> R.string.ui_width_compact
            layout.widthDp < 840 -> R.string.ui_width_medium
            else -> R.string.ui_width_expanded
        },
    )
    val posture = stringResource(
        when (layout.posture) {
            Posture.BOOK -> R.string.ui_posture_book
            Posture.TABLETOP -> R.string.ui_posture_tabletop
            Posture.DUAL -> R.string.ui_posture_dual
            Posture.FLAT -> if (layout.heightDp >= layout.widthDp) R.string.ui_orientation_portrait else R.string.ui_orientation_landscape
        },
    )
    val input = stringResource(
        when {
            layout.isTelevision -> R.string.ui_input_dpad
            layout.isTouch -> R.string.ui_input_touch
            else -> R.string.ui_input_keyboard
        },
    )
    return stringResource(R.string.ui_layout_details, width, layout.widthDp, layout.heightDp, posture, input)
}
