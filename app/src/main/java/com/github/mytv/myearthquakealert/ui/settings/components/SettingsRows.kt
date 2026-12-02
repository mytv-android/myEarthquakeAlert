package com.github.mytv.myearthquakealert.ui.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.ui.components.RadioDot
import com.github.mytv.myearthquakealert.ui.haptics.appClickable
import com.github.mytv.myearthquakealert.ui.haptics.appSelectable
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.status

/*
 * The settings row kit of the redesign (.sgrp / .sbox / .srow). The trailing element says
 * what a tap does: a chevron opens a page, grey value text opens a choice, a coloured icon
 * runs an action, a switch toggles.
 */

/** Collects the rows of one [SettingsGroup]; dividers are drawn between them. */
class SettingsGroupScope internal constructor() {
    internal val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/**
 * A titled block of rows (redesign .sgrp): 14 sp primary heading, a 24 dp rounded board
 * inset 16 dp from the screen edge, 28 dp below. [headerTrailing] sits right of the
 * heading (送达检查 · 2 项待处理).
 */
@Composable
fun SettingsGroup(
    title: String?,
    modifier: Modifier = Modifier,
    headerTrailing: (@Composable () -> Unit)? = null,
    footnote: String? = null,
    content: SettingsGroupScope.() -> Unit,
) {
    val scope = SettingsGroupScope().apply(content)
    Column(modifier.fillMaxWidth().padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)) {
        if (!title.isNullOrEmpty()) GroupHeading(title, headerTrailing)
        SettingsBoard {
            scope.rows.forEachIndexed { index, row ->
                if (index > 0) RowDivider()
                row()
            }
        }
        if (!footnote.isNullOrEmpty()) {
            Text(
                footnote,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 23.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp),
            )
        }
    }
}

/** Heading of a group without rows under it (redesign `<section class="sgrp"><h2>`). */
@Composable
fun GroupHeading(title: String, trailing: (@Composable () -> Unit)? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** The rounded board rows sit on (redesign .sbox). */
@Composable
fun SettingsBoard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) { content() }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(Modifier.padding(start = 20.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

/**
 * One settings row (redesign .srow): 68 dp, title 16 sp, one line of grey subtitle.
 * [selected] tints it with the secondary container (two-pane settings), [current] with a
 * lighter version of it (the 当前 case of 开机自动启动). [singleLine] truncates the subtitle,
 * as on the settings root.
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    current: Boolean = false,
    singleLine: Boolean = false,
    role: Role = Role.Button,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        selected -> colors.secondaryContainer
        current -> colors.secondaryContainer.copy(alpha = 0.6f)
        else -> Color.Transparent
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(background)
            .then(
                if (onClick != null) {
                    Modifier.focusHighlight(RectangleShape).appClickable(enabled = enabled, role = role, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .alpha(if (enabled) 1f else 0.42f)
            .heightIn(min = Spacing.settingsRow)
            .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
                color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp, fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke(this)
    }
}

/**
 * A row that opens a page and carries its own switch (redesign .navsw): the row opens,
 * a hairline separates the switch, which is a second focus target.
 */
@Composable
fun NavSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    switchEnabled: Boolean = true,
    singleLine: Boolean = false,
) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        SettingsRow(
            title = title,
            subtitle = subtitle,
            onClick = onClick,
            selected = selected,
            singleLine = singleLine,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            trailing = { RowChevron() },
        )
        Box(Modifier.fillMaxHeight().padding(vertical = 18.dp).width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        Box(Modifier.padding(start = 18.dp, end = 16.dp), contentAlignment = Alignment.Center) {
            SettingSwitch(checked = checked, enabled = switchEnabled, onCheckedChange = if (switchEnabled) onCheckedChange else null)
        }
    }
}

/** A row whose whole surface toggles [checked] (one D-pad target per setting). */
@Composable
fun SwitchSettingsRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        onClick = { onCheckedChange(!checked) },
        enabled = enabled,
        role = Role.Switch,
        modifier = modifier,
        trailing = { SettingSwitch(checked = checked, enabled = enabled) },
    )
}

/** › : the row opens a page. */
@Composable
fun RowChevron() {
    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
}

/** Grey value text: the row opens a choice. */
@Composable
fun RowValue(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

/** Coloured icon: the row runs an action. */
@Composable
fun RowActionIcon(icon: ImageVector, contentDescription: String? = null) {
    Icon(icon, contentDescription = contentDescription, tint = MaterialTheme.colorScheme.primary)
}

/** Green check: the requirement is met. */
@Composable
fun RowOk() {
    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.status.ok, modifier = Modifier.size(24.dp))
}

/** Small tonal button that fixes the row (授予 / 去开启 / 去设置 / 立即恢复). */
@Composable
fun RowFix(text: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = hapticClick(onClick),
        modifier = Modifier.height(36.dp).focusHighlight(RoundedCornerShape(18.dp)),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
    }
}

/** Small filled label: 当前 (primary) or 新版本 (error). */
@Composable
fun RowPill(text: String, container: Color, content: Color) {
    Box(
        Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(container)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = content, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
    }
}

/**
 * A single choice on a board (redesign .rbox .popt): 76 dp, radio, title, explanation and an
 * optional trailing element (试听, a layout thumbnail). Put several in a selectable group.
 */
@Composable
fun BoardRadioRow(
    title: String,
    description: String?,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .background(if (selected) colors.secondaryContainer.copy(alpha = 0.7f) else Color.Transparent)
            .focusHighlight(RectangleShape)
            .appSelectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 76.dp)
            .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioDot(selected)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
                color = colors.onSurface,
            )
            if (!description.isNullOrEmpty()) {
                Text(description, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp), color = colors.onSurfaceVariant)
            }
        }
        trailing?.invoke()
    }
}

/** Hairline between rows placed on a [SettingsBoard] by hand. */
@Composable
fun BoardDivider() = RowDivider()

/** 40 dp tonal circle with an icon, the leading element of history and acknowledgement rows (.ric). */
@Composable
fun RowIcon(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}
