package com.github.mytv.myearthquakealert.ui.diagnostics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.diagnostics.AvailabilitySlot
import com.github.mytv.myearthquakealert.diagnostics.SlotStatus
import com.github.mytv.myearthquakealert.ui.haptics.appClickable
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.components.tvFocusHighlight
import com.github.mytv.myearthquakealert.ui.theme.status

/** Number of 15-minute cells in the 24 h availability bar. */
const val AvailabilitySlots = 96

/**
 * 24 h availability bar (redesign .avail): 96 cells of 15 minutes, oldest first, 1 dp apart.
 * Missing cells (fewer published than 96) render as "off" on the left.
 */
@Composable
fun AvailabilityBar(
    slots: List<AvailabilitySlot>,
    modifier: Modifier = Modifier,
    height: Dp = 30.dp,
    description: String? = null,
) {
    val ok = MaterialTheme.status.ok.copy(alpha = 0.8f)
    val warn = MaterialTheme.status.warn
    val err = MaterialTheme.colorScheme.error
    val off = MaterialTheme.colorScheme.outlineVariant
    val cells = slots.takeLast(AvailabilitySlots)
    val padding = AvailabilitySlots - cells.size
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { if (description != null) contentDescription = description },
    ) {
        val gap = 1.dp.toPx()
        val w = (size.width - gap * (AvailabilitySlots - 1)) / AvailabilitySlots
        val r = CornerRadius(1.dp.toPx(), 1.dp.toPx())
        for (i in 0 until AvailabilitySlots) {
            val status = if (i < padding) SlotStatus.OFF else cells[i - padding].status
            val color = when (status) {
                SlotStatus.UP -> ok
                SlotStatus.DEGRADED -> warn
                SlotStatus.DOWN -> err
                SlotStatus.OFF -> off
            }
            drawRoundRect(color, topLeft = Offset(i * (w + gap), 0f), size = Size(w, size.height), cornerRadius = r)
        }
    }
}

/** Coloured status dot (redesign .dot). */
@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

/** Dot / value colour of a level: only abnormal values change colour (redesign 诊断). */
@Composable
internal fun levelAccent(level: MetricLevel): Color = when (level) {
    MetricLevel.GOOD -> MaterialTheme.status.ok
    MetricLevel.WARN -> MaterialTheme.status.warn
    MetricLevel.BAD -> MaterialTheme.colorScheme.error
    MetricLevel.UNKNOWN -> MaterialTheme.colorScheme.outline
}

@Composable
internal fun levelValueColor(level: MetricLevel): Color = when (level) {
    MetricLevel.WARN -> MaterialTheme.status.warn
    MetricLevel.BAD -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurface
}

/** 56 dp bar of a diagnostics page: back arrow (when [onBack]) and actions at the end. */
@Composable
internal fun DiagTopBar(onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(start = if (onBack != null) 4.dp else 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = hapticClick(onBack), modifier = Modifier.tvFocusHighlight(CircleShape)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.ui_back))
            }
        }
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** Section heading of the diagnostics page with an optional grey note on the right (redesign .sh). */
@Composable
internal fun DiagSectionTitle(title: String, modifier: Modifier = Modifier, note: String? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = 32.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (note != null) {
            Text(
                note,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A 62 dp row with a hairline under it (redesign .mx li). */
@Composable
internal fun DiagRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(line, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), strokeWidth = w)
            }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** One node of the 数据链路 (redesign .pipe li). */
data class PipeNode(val label: String, val value: String, val level: MetricLevel)

private fun nodeIcon(level: MetricLevel): ImageVector = when (level) {
    MetricLevel.GOOD -> Icons.Outlined.Check
    MetricLevel.WARN -> Icons.Outlined.PriorityHigh
    MetricLevel.BAD -> Icons.Outlined.Close
    MetricLevel.UNKNOWN -> Icons.Outlined.Remove
}

/** 数据源 → 连接 → 解析 → 评估 → 呈现: 24 dp nodes joined by a line, label and value under each. */
@Composable
fun PipelineStrip(nodes: List<PipeNode>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth()) {
        nodes.forEachIndexed { index, node ->
            val (container, content) = when (node.level) {
                MetricLevel.GOOD -> MaterialTheme.status.ok to MaterialTheme.status.onOk
                MetricLevel.WARN -> MaterialTheme.status.warn to MaterialTheme.status.onWarn
                MetricLevel.BAD -> colors.error to colors.onError
                MetricLevel.UNKNOWN -> colors.surfaceContainerHighest to colors.onSurfaceVariant
            }
            val link = if (node.level == MetricLevel.GOOD) MaterialTheme.status.ok.copy(alpha = 0.6f) else colors.outlineVariant
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .drawBehind {
                            if (index > 0) {
                                // From the previous node's edge to this node's edge.
                                val r = 12.dp.toPx()
                                drawLine(link, Offset(-size.width / 2 + r, center.y), Offset(size.width / 2 - r, center.y), strokeWidth = 2.dp.toPx())
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
                        Icon(nodeIcon(node.level), contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    node.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                    color = colors.onSurface,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    node.value,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** A 64 dp link row with a hairline above (redesign .rowlink): icon, title, grey value, ›. */
@Composable
internal fun DiagRowLink(icon: ImageVector, title: String, value: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(line, Offset(0f, w / 2), Offset(size.width, w / 2), strokeWidth = w)
            }
            .tvFocusHighlight(RoundedCornerShape(12.dp))
            .appClickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.onSurface)
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp), color = colors.onSurface, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.outline)
    }
}

/** Bottom notices of the diagnostics pages (redesign .toast): inverse surface, 16 dp corners. */
@Composable
internal fun DiagSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(
        hostState = state,
        modifier = modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(16.dp)
            .widthIn(max = 600.dp),
    ) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        )
    }
}
