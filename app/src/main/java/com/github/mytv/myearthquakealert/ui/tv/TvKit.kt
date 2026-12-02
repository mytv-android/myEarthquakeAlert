package com.github.mytv.myearthquakealert.ui.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.theme.Numerals
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The fixed dark palette of the 10-foot screens (redesign c_alert_tv.css and the TV shell
 * section of c4_more.css). Focus is shown by inverting a surface (light fill, dark text) or,
 * on buttons, by a light-blue ring around them.
 */
object TvColors {
    /** Under the full-bleed map (.tvh). */
    val Map = Color(0xFF0A0F14)
    /** 地震 and 设置 pages (.tvbg). */
    val Page = Color(0xFF0E1217)
    /** 设置你的位置 (.tvl). */
    val Picker = Color(0xFF0E1318)
    /** Dialogs (.tvdlg). */
    val Dialog = Color(0xFF1A2027)
    val Ink = Color(0xFFEEF1F4)
    val Ink2 = Color(0xFFC5CDD5)
    val Muted = Color(0xFFAFB9C3)
    val Faint = Color(0xFF8D98A3)
    val Hint = Color(0xFF7F8A95)
    val Placeholder = Color(0xFF6F7A85)
    /** A focused surface: inverted. */
    val Focus = Color(0xFFEEF1F4)
    val OnFocus = Color(0xFF10151A)
    val OnFocusMuted = Color(0xFF4B5560)
    /** The selected tab or row while the focus is elsewhere. */
    val Selected = Color(0x24FFFFFF)
    /** Pills and secondary buttons. */
    val Chip = Color(0x14FFFFFF)
    /** Input rows and city tiles. */
    val Field = Color(0x0FFFFFFF)
    /** A focused input row or dialog row. */
    val FieldFocus = Color(0x1AFFFFFF)
    /** Detail panes on the page background. */
    val Pane = Color(0x0DFFFFFF)
    /** Quake cards over the map (.tvc). */
    val Card = Color(0xC7141B22)
    /** Focus ring of buttons. */
    val Ring = Color(0xFF9BCBF9)
    val Ok = Color(0xFF7FD3A0)
    val Warn = Color(0xFFF2C063)
    val Error = Color(0xFFF2B8B5)
    val FixChip = Color(0xFF1D4A70)
    val OnFixChip = Color(0xFFD2E4F7)
    /** Base of the gradients that keep text readable over the map. */
    val Scrim = Color(0xFF070A0D)
}

/** A text style in sp with no letter spacing (the theme's body styles carry some). */
internal fun tvText(size: Float, weight: FontWeight = FontWeight.Normal, line: Float = 1.35f): TextStyle =
    TextStyle(fontSize = size.sp, fontWeight = weight, lineHeight = (size * line).sp, letterSpacing = 0.sp)

/** Condensed numerals (redesign --fn) at [size] sp. */
internal fun tvNumerals(size: Float, weight: FontWeight = FontWeight.Normal, line: Float = 1.0f): TextStyle =
    TextStyle(
        fontFamily = Numerals,
        fontSize = size.sp,
        fontWeight = weight,
        lineHeight = (size * line).sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    )

/** "11月8日 星期日" / "Sunday, Nov 8" in the device locale. */
internal fun tvDateLine(epochMillis: Long): String {
    val locale = Locale.getDefault()
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMdEEEE")
    return SimpleDateFormat(pattern, locale).format(Date(epochMillis))
}

/**
 * Requests the focus until [isFocused] reports it. When the focused element of the page
 * before was removed, the first request can be overtaken by the view moving the focus to
 * its first item (the 概览 tab); asking again a frame later settles it.
 */
internal suspend fun FocusRequester.requestFocusSettled(isFocused: () -> Boolean, attempts: Int = 4) {
    repeat(attempts) {
        withFrameNanos { }
        if (isFocused()) return
        runCatching { requestFocus() }
        withFrameNanos { }
    }
}

/** A ring [gap] outside the element (redesign: box-shadow 0 0 0 3px bg, 0 0 0 6px #9BCBF9). */
internal fun Modifier.outerRing(show: Boolean, shape: Shape, color: Color = TvColors.Ring, gap: Dp = 3.dp, width: Dp = 3.dp): Modifier =
    if (!show) {
        this
    } else {
        drawBehind {
            val offset = (gap + width / 2).toPx()
            val outline = shape.createOutline(Size(size.width + 2 * offset, size.height + 2 * offset), layoutDirection, this)
            translate(-offset, -offset) { drawOutline(outline, color, style = Stroke(width.toPx())) }
        }
    }

/**
 * A D-pad focusable, clickable surface. Its content colour follows the focus; [onFocus]
 * runs when it gains focus (lists whose selection follows the focus).
 */
@Composable
internal fun TvSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    container: Color = Color.Transparent,
    content: Color = TvColors.Ink2,
    focusedContainer: Color = TvColors.Focus,
    focusedContent: Color = TvColors.OnFocus,
    focusedScale: Float = 1f,
    /** Inset ring while focused (dialog rows, input rows). */
    focusedBorder: Color? = null,
    /** Ring outside the surface while focused (buttons). */
    focusedRing: Boolean = false,
    /** A ring shown whether focused or not (picked city, invalid input). */
    border: Color? = null,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocus: (() -> Unit)? = null,
    body: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) focusedScale else 1f, label = "tvSurfaceScale")
    val ring = when {
        focused && focusedBorder != null -> focusedBorder
        else -> border
    }
    Box(
        modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { if (it.isFocused) onFocus?.invoke() }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .outerRing(focused && focusedRing, shape)
            .clip(shape)
            .background(if (focused) focusedContainer else container)
            .then(if (ring != null) Modifier.border(2.dp, ring, shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = hapticClick(onClick)),
    ) {
        CompositionLocalProvider(LocalContentColor provides if (focused) focusedContent else content) { body(focused) }
    }
}

/**
 * Pill button of the TV dialogs and the location picker (.tvdlg-a button, .tvl footer):
 * secondary on a faint fill, [primary] light; the focused one gets the light-blue ring.
 */
@Composable
internal fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    icon: ImageVector? = null,
    height: Dp = 48.dp,
    fontSize: Float = 16f,
    focusRequester: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(height / 2)
    TvSurface(
        onClick = onClick,
        modifier = modifier.height(height),
        shape = shape,
        container = if (primary) TvColors.Focus else TvColors.Chip,
        content = if (primary) TvColors.OnFocus else TvColors.Ink2,
        focusedContainer = if (primary) TvColors.Focus else TvColors.Selected,
        focusedContent = if (primary) TvColors.OnFocus else TvColors.Ink,
        focusedScale = 1.04f,
        focusedRing = true,
        focusRequester = focusRequester,
    ) {
        Row(
            Modifier.align(Alignment.Center).padding(horizontal = if (primary) 24.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text,
                style = tvText(fontSize, if (primary) FontWeight.SemiBold else FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The OK key cap of a hint (.tv-ok kbd). */
@Composable
internal fun TvKeyCap(text: String) {
    Box(
        Modifier
            .border(1.5.dp, LocalContentColor.current, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(text, style = tvText(12f, FontWeight.SemiBold, 1.3f))
    }
}

/**
 * A 10-foot dialog (.tv-dim + .tvdlg): 520 dp, 28 dp corners on #1A2027; the window dims
 * what is behind it. Back dismisses it.
 */
@Composable
internal fun TvDialog(onDismiss: () -> Unit, width: Dp = 520.dp, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .width(width)
                .heightIn(max = 500.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(TvColors.Dialog)
                .padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 24.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides TvColors.Ink) { content() }
        }
    }
}

@Composable
internal fun TvDialogTitle(text: String) {
    Text(text, style = tvText(26f, FontWeight.SemiBold, 1.3f), color = TvColors.Ink)
}

@Composable
internal fun TvDialogText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = tvText(15f, line = 1.6f), color = TvColors.Muted, modifier = modifier.padding(top = 8.dp))
}

/** Dialog buttons, right-aligned (.tvdlg-a). */
@Composable
internal fun TvDialogActions(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
