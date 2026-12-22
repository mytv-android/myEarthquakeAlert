package com.github.mytv.myearthquakealert.ui.harness

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.mytv.myearthquakealert.harness.HarnessToolRisk
import com.github.mytv.myearthquakealert.ui.tv.TvColors
import com.github.mytv.myearthquakealert.ui.tv.tvText

@Immutable
data class HarnessPalette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val ink: Color,
    val muted: Color,
    val border: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val ok: Color,
    val warn: Color,
    val error: Color,
)

@Composable
fun rememberHarnessPalette(tv: Boolean): HarnessPalette {
    val scheme = MaterialTheme.colorScheme
    val dark = tv || scheme.background.luminance() < 0.5f
    return if (tv) {
        HarnessPalette(
            background = TvColors.Page,
            surface = TvColors.Dialog,
            surfaceHigh = Color(0xFF232B34),
            ink = TvColors.Ink,
            muted = TvColors.Muted,
            border = Color(0x33FFFFFF),
            primary = TvColors.Ring,
            onPrimary = Color(0xFF0E1217),
            primaryContainer = Color(0xFF1D4A70),
            onPrimaryContainer = Color(0xFFD2E4F7),
            errorContainer = Color(0xFF4B2224),
            onErrorContainer = TvColors.Error,
            ok = TvColors.Ok,
            warn = TvColors.Warn,
            error = TvColors.Error,
        )
    } else {
        HarnessPalette(
            background = scheme.background,
            surface = scheme.surfaceContainerLow,
            surfaceHigh = scheme.surfaceContainerHigh,
            ink = scheme.onSurface,
            muted = scheme.onSurfaceVariant,
            border = scheme.outlineVariant.copy(alpha = 0.5f),
            primary = scheme.primary,
            onPrimary = scheme.onPrimary,
            primaryContainer = scheme.primaryContainer,
            onPrimaryContainer = scheme.onPrimaryContainer,
            errorContainer = scheme.errorContainer,
            onErrorContainer = scheme.onErrorContainer,
            ok = if (dark) Color(0xFF7FD3A0) else Color(0xFF217A4B),
            warn = if (dark) Color(0xFFF2C063) else Color(0xFF8A5A00),
            error = scheme.error,
        )
    }
}

@Composable
fun HarnessButton(
    text: String,
    onClick: () -> Unit,
    palette: HarnessPalette,
    tv: Boolean,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    compact: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(if (tv) 14.dp else 16.dp)
    val container = when {
        !enabled -> palette.surfaceHigh.copy(alpha = 0.45f)
        focused && tv -> TvColors.Focus
        primary -> palette.primary
        else -> palette.surfaceHigh
    }
    val contentColor = when {
        !enabled -> palette.muted
        focused && tv -> TvColors.OnFocus
        primary -> palette.onPrimary
        else -> palette.ink
    }
    val borderColor = when {
        focused -> palette.primary
        else -> palette.border
    }
    Row(
        modifier
            .clip(shape)
            .background(container, shape)
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(
                horizontal = if (compact) 10.dp else if (tv) 18.dp else 14.dp,
                vertical = if (compact) 8.dp else if (tv) 12.dp else 9.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(if (tv) 20.dp else 18.dp),
            )
        }
        Text(
            text = text,
            color = contentColor,
            style = if (tv) tvText(17f, FontWeight.Medium) else MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun HarnessCard(
    palette: HarnessPalette,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(shape)
            .background(palette.surface, shape)
            .border(1.dp, palette.border, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun HarnessRiskPill(risk: HarnessToolRisk, palette: HarnessPalette, tv: Boolean) {
    val (bg, fg) = when (risk) {
        HarnessToolRisk.READ -> palette.primaryContainer to palette.onPrimaryContainer
        HarnessToolRisk.RUN -> palette.surface to palette.warn
        HarnessToolRisk.WRITE -> palette.errorContainer to palette.onErrorContainer
    }
    val shape = RoundedCornerShape(10.dp)
    Text(
        text = risk.label,
        color = fg,
        style = if (tv) tvText(12f, FontWeight.Medium) else MaterialTheme.typography.labelSmall,
        modifier = Modifier
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, palette.border, shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
fun HarnessField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    palette: HarnessPalette,
    modifier: Modifier = Modifier,
    tv: Boolean = false,
    placeholder: String? = null,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    password: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        label = { Text(label) },
        placeholder = if (placeholder != null) {
            { Text(placeholder) }
        } else {
            null
        },
        singleLine = singleLine,
        maxLines = maxLines,
        textStyle = if (tv) tvText(18f) else MaterialTheme.typography.bodyLarge,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.ink,
            unfocusedTextColor = palette.ink,
            disabledTextColor = palette.muted,
            focusedContainerColor = palette.surface,
            unfocusedContainerColor = palette.surface,
            disabledContainerColor = palette.surfaceHigh,
            cursorColor = palette.primary,
            focusedBorderColor = palette.primary,
            unfocusedBorderColor = palette.border,
            disabledBorderColor = palette.border,
            focusedLabelColor = palette.primary,
            unfocusedLabelColor = palette.muted,
            disabledLabelColor = palette.muted,
            focusedPlaceholderColor = palette.muted,
            unfocusedPlaceholderColor = palette.muted,
        ),
    )
}
