package com.github.mytv.myearthquakealert.ui.settings.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.ui.components.StatusShape
import com.github.mytv.myearthquakealert.ui.components.phaseStyle
import com.github.mytv.myearthquakealert.ui.theme.Spacing

/**
 * The status card of 后台监测 (redesign .stbig): the phase shape, the phase title with its
 * explanation, the 后台持续监测 switch, then either a row of text pills (心跳 · 延迟 · 时钟)
 * or a paragraph. Tinted 14 % with the phase colour.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonitorCard(
    phase: MonitorPhase,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    pills: List<String> = emptyList(),
    note: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val tint = phaseStyle(phase).container
    val target = if (phase == MonitorPhase.OFF) colors.surfaceContainerLow else tint.copy(alpha = 0.14f).compositeOver(colors.surfaceContainerLow)
    val container by animateColorAsState(target, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "monitorCard")
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)
            .clip(RoundedCornerShape(28.dp))
            .background(container)
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatusShape(phase, size = 56.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.Medium),
                    color = colors.onSurface,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            SettingSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
        if (pills.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pills.forEach { CardPill(it) }
            }
        } else if (!note.isNullOrEmpty()) {
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp),
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

@Composable
private fun CardPill(text: String) {
    Box(
        Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
