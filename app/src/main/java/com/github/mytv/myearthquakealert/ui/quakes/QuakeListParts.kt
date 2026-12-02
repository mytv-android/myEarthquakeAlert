@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.github.mytv.myearthquakealert.ui.quakes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.components.SheetHeader
import com.github.mytv.myearthquakealert.ui.components.SheetOption
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.haptics.appSelectable
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.main.SheetOptions
import com.github.mytv.myearthquakealert.ui.main.ShellSheet
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.status

/*
 * Pieces of the 地震 list (redesign VIEWS.quakes): the 56 dp top bar, the search field that
 * replaces the page header, the filter chips, sticky day headers, the list states (QST) and
 * the 排序 sheet.
 */

/** Card colour on the page background (redesign --surface on --paper). */
@Composable
internal fun quakeCardSurface(): Color {
    val c = MaterialTheme.colorScheme
    return if (c.surface.luminance() > 0.5f) c.surfaceContainerLowest else c.surfaceContainerLow
}

/** 56 dp bar above the page header: 排序 and 搜索 at the end (redesign .topbar). */
@Composable
internal fun QuakesTopBar(onSort: () -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Spacer(Modifier.weight(1f))
        IconButton(onClick = hapticClick(onSort), modifier = Modifier.tvFocusHighlight(CircleShape)) {
            Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = stringResource(R.string.ui_sort), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = hapticClick(onSearch), modifier = Modifier.tvFocusHighlight(CircleShape)) {
            Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.ui_search), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The search field that takes the place of the top bar and the page header while searching
 * (redesign .srch / .sfield): 48 dp pill, clear button inside, 取消 next to it.
 */
@Composable
internal fun QuakeSearchBar(query: String, onQueryChange: (String) -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val hint = stringResource(R.string.ui_search_hint)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surfaceContainerHigh)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.onSurfaceVariant)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .semantics { contentDescription = hint },
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(hint, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), color = colors.onSurfaceVariant, maxLines = 1)
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = hapticClick { onQueryChange("") }, modifier = Modifier.size(40.dp).tvFocusHighlight(CircleShape)) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.ui_clear), tint = colors.onSurfaceVariant)
                }
            }
        }
        TextButton(onClick = hapticClick(onCancel), modifier = Modifier.height(40.dp).tvFocusHighlight(RoundedCornerShape(20.dp))) {
            Text(stringResource(R.string.cancel), style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
        }
    }
}

/**
 * A 40 dp filter chip (redesign .chip): outlined when off, primary-soft with a check when on.
 * [role] [Role.RadioButton] for one-of-many filters, [Role.Checkbox] for multi-select ones;
 * [mono] sets the label in monospace (log tags, redesign .chip.mono).
 */
@Composable
fun PillChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    mono: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val feedbackClick = hapticClick(onClick)
    val select = if (role == Role.Checkbox) {
        Modifier.toggleable(value = selected, role = role, onValueChange = { feedbackClick() })
    } else {
        Modifier.appSelectable(selected = selected, role = role, onClick = feedbackClick)
    }
    Row(
        modifier
            .height(40.dp)
            .tvFocusHighlight(shape)
            .clip(shape)
            .then(if (selected) Modifier.background(colors.secondaryContainer) else Modifier.border(1.dp, colors.outline.copy(alpha = 0.5f), shape))
            .then(select)
            .padding(start = if (selected) 12.dp else 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(18.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = if (mono) 13.sp else 14.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = if (mono) FontFamily.Monospace else MaterialTheme.typography.labelLarge.fontFamily,
            ),
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** 全部 / M4+ / 国内 / 500 km 内 (redesign .chips), one of them selected. */
@Composable
internal fun QuakeFilterChips(selected: QuakeFilter, onSelect: (QuakeFilter) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(start = Spacing.page, end = Spacing.page, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QuakeFilter.entries.forEach { filter ->
            PillChip(
                selected = selected == filter,
                label = stringResource(
                    when (filter) {
                        QuakeFilter.ALL -> R.string.ui_filter_all
                        QuakeFilter.M4 -> R.string.ui_filter_m4
                        QuakeFilter.DOMESTIC -> R.string.ui_filter_domestic
                        QuakeFilter.NEARBY -> R.string.ui_filter_nearby
                    },
                ),
                onClick = { onSelect(filter) },
            )
        }
    }
}

/** Sticky day heading of the time-sorted list (redesign .day). */
@Composable
internal fun DayHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = Spacing.page, end = Spacing.page, top = 22.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

/**
 * One list state (redesign QST / .empty): a 44 dp icon — or the loading indicator when
 * [icon] is null — one line of text and at most one text button.
 */
@Composable
fun QuakeListState(
    icon: Painter?,
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon == null) {
            LoadingIndicator(Modifier.size(44.dp))
        } else {
            Icon(icon, contentDescription = null, tint = colors.outline, modifier = Modifier.size(44.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
        )
        if (action != null && onAction != null) {
            TextButton(onClick = hapticClick(onAction), modifier = Modifier.heightIn(min = 40.dp).tvFocusHighlight(RoundedCornerShape(20.dp))) {
                Text(action, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
            }
        }
    }
}

/** 刷新失败: the previous list stays below this note (redesign .warnnote). */
@Composable
internal fun RefreshFailedNote(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val warn = MaterialTheme.status.warn
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(warn.copy(alpha = 0.16f).compositeOver(quakeCardSurface()))
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.History, contentDescription = null, tint = warn, modifier = Modifier.size(22.dp))
        Text(
            stringResource(R.string.ui_refresh_failed),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 22.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        TextButton(onClick = hapticClick(onRetry), modifier = Modifier.tvFocusHighlight(RoundedCornerShape(20.dp))) {
            Text(stringResource(R.string.retry), style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp))
        }
    }
}

fun sortLabel(sort: QuakeSort): Int = when (sort) {
    QuakeSort.TIME -> R.string.ui_sort_time
    QuakeSort.MAGNITUDE -> R.string.ui_sort_magnitude
    QuakeSort.DISTANCE -> R.string.ui_sort_distance
}

/** 排序 as a single-choice sheet (replaces the old dropdown); 按距离 needs a location. */
@Composable
internal fun QuakeSortSheet(current: QuakeSort, hasLocation: Boolean, onSelect: (QuakeSort) -> Unit, onDismiss: () -> Unit) {
    ShellSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.ui_sort))
        SheetOptions {
            QuakeSort.entries.forEach { sort ->
                val enabled = sort != QuakeSort.DISTANCE || hasLocation
                SheetOption(
                    selected = sort == current,
                    title = stringResource(sortLabel(sort)),
                    description = stringResource(
                        when {
                            !enabled -> R.string.rd_q_sort_distance_off
                            sort == QuakeSort.TIME -> R.string.rd_q_sort_time_desc
                            sort == QuakeSort.MAGNITUDE -> R.string.rd_q_sort_magnitude_desc
                            else -> R.string.rd_q_sort_distance_desc
                        },
                    ),
                    enabled = enabled,
                    onClick = { onSelect(sort) },
                )
            }
        }
    }
}
