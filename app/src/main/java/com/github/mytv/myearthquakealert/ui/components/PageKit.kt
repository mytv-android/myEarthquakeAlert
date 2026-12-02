package com.github.mytv.myearthquakealert.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.ui.haptics.appSelectable
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.theme.Spacing

/*
 * Building blocks of the redesign (docs/design/eew-ui-redesign.html): one thing per screen,
 * double whitespace, tap instead of drag. Screens compose these instead of restyling
 * Material defaults one by one.
 */

/** Page title + optional one-line description (redesign .ph): 32 sp bold, 24 dp sides. */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    contentPadding: PaddingValues = PaddingValues(start = Spacing.page, end = Spacing.page, top = 6.dp, bottom = 20.dp),
) {
    Column(modifier.fillMaxWidth().padding(contentPadding)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 21.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/**
 * Section heading with an optional text button on the right (redesign .sec-h): 20 sp,
 * 28 dp above, a 40 dp tall link. [contentPadding] defaults to the page gutter.
 */
@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    link: String? = null,
    onLink: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(start = Spacing.page, end = 12.dp, top = Spacing.section, bottom = 4.dp),
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(contentPadding).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (link != null && onLink != null) {
            TextButton(onClick = hapticClick(onLink), modifier = Modifier.height(40.dp).tvFocusHighlight(RoundedCornerShape(20.dp))) {
                Text(link, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
            }
        }
    }
}

/**
 * A setting decided by tapping one of a few equal-width options (redesign .choice/.opts),
 * replacing sliders and steppers: heading, one-line explanation, then 48 dp pills.
 */
@Composable
fun ChoiceGroup(
    title: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: (Int) -> Boolean = { true },
    contentPadding: PaddingValues = PaddingValues(start = Spacing.page, end = Spacing.page, top = 30.dp),
) {
    Column(modifier.fillMaxWidth().padding(contentPadding)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!description.isNullOrEmpty()) {
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        ChoiceRow(options, selected, onSelect, Modifier.padding(top = 14.dp), enabled)
    }
}

/** Just the equal-width option pills of [ChoiceGroup]. */
@Composable
fun ChoiceRow(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (Int) -> Boolean = { true },
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, label ->
            ChoicePill(label, i == selected, enabled(i), { onSelect(i) })
        }
    }
}

@Composable
private fun RowScope.ChoicePill(label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .weight(1f)
            .height(Spacing.choice)
            .alpha(if (enabled) 1f else 0.32f)
            .tvFocusHighlight(shape)
            .clip(shape)
            .then(if (on) Modifier.background(colors.primary) else Modifier.border(1.dp, colors.outline.copy(alpha = 0.5f), shape))
            .appSelectable(selected = on, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, fontFeatureSettings = "tnum"),
            color = if (on) colors.onPrimary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * One choice in a bottom sheet (redesign .popt): 72 dp, radio on the left, title and
 * optional description, selected row tinted with the primary-soft container.
 */
@Composable
fun SheetOption(
    selected: Boolean,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusHighlight(shape)
            .clip(shape)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .appSelectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .heightIn(min = Spacing.sheetOption)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioDot(selected)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
                color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            )
            if (!description.isNullOrEmpty()) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
                    color = colors.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

/** 22 dp radio mark used by [SheetOption]. */
@Composable
fun RadioDot(selected: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val ring = if (selected) colors.primary else colors.outline
    Box(
        modifier
            .size(22.dp)
            .border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(colors.primary))
    }
}

/** Title and description at the top of a bottom sheet (redesign .sheet h2 / p). */
@Composable
fun SheetHeader(title: String, modifier: Modifier = Modifier, description: String? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!description.isNullOrEmpty()) {
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 21.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )
        } else {
            Box(Modifier.height(14.dp))
        }
    }
}

/**
 * Full-width primary action (56 dp) with an optional text button under it — the end of
 * every sheet and pre-flight in the redesign (.btn-f / .btn-t).
 */
@Composable
fun SheetActions(
    primary: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
    primaryEnabled: Boolean = true,
) {
    Column(modifier.fillMaxWidth().padding(top = 20.dp)) {
        Button(
            onClick = hapticClick(onPrimary),
            enabled = primaryEnabled,
            modifier = Modifier.fillMaxWidth().height(Spacing.primaryButton).tvFocusHighlight(RoundedCornerShape(28.dp)),
        ) {
            Text(primary, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
        }
        if (secondary != null && onSecondary != null) {
            TextButton(
                onClick = hapticClick(onSecondary),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(48.dp).tvFocusHighlight(RoundedCornerShape(24.dp)),
            ) {
                Text(secondary, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
            }
        }
    }
}
