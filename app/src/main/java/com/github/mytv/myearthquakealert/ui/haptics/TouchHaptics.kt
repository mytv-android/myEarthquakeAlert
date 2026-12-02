package com.github.mytv.myearthquakealert.ui.haptics

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role

/** The app-level touch feedback used by clickable and selectable surfaces. */
fun interface AppHapticFeedback {
    fun performClick()

    companion object {
        val None = AppHapticFeedback { }
    }
}

val LocalAppHapticFeedback = staticCompositionLocalOf { AppHapticFeedback.None }

/**
 * Applies the user's touch-feedback choice to the whole composition. The platform adapter
 * uses the same light click effect as Android controls and still follows the system's
 * haptic-feedback setting. Overriding [LocalHapticFeedback] also keeps Material controls
 * that request Compose haptics in sync with the switch.
 */
@Composable
fun AppTouchFeedbackProvider(enabled: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    val platformFeedback = remember(view) { ViewAppHapticFeedback(view) }
    val feedback = remember(platformFeedback, enabled) {
        if (enabled) platformFeedback else AppHapticFeedback.None
    }
    val composeFeedback = remember(feedback) { ComposeAppHapticFeedback(feedback) }
    CompositionLocalProvider(
        LocalAppHapticFeedback provides feedback,
        LocalHapticFeedback provides composeFeedback,
        content = content,
    )
}

/** A light tap, matching the feedback of a standard Android button. */
private class ViewAppHapticFeedback(private val view: View) : AppHapticFeedback {
    private var lastClickAt = 0L

    override fun performClick() {
        val now = SystemClock.uptimeMillis()
        // A Material control may request Compose haptics as well as our callback wrapper.
        if (now - lastClickAt < CLICK_DEBOUNCE_MS) return
        lastClickAt = now
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONTEXT_CLICK
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(type)
    }

    private companion object {
        const val CLICK_DEBOUNCE_MS = 50L
    }
}

private class ComposeAppHapticFeedback(private val feedback: AppHapticFeedback) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        feedback.performClick()
    }
}

/** [clickable] with the app-wide touch-feedback setting applied. */
@Composable
fun Modifier.appClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier {
    val feedback = LocalAppHapticFeedback.current
    return clickable(enabled = enabled, onClickLabel = onClickLabel, role = role) {
        feedback.performClick()
        onClick()
    }
}

/** [selectable] with the app-wide touch-feedback setting applied. */
@Composable
fun Modifier.appSelectable(
    selected: Boolean,
    enabled: Boolean = true,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier {
    val feedback = LocalAppHapticFeedback.current
    return selectable(selected = selected, enabled = enabled, role = role) {
        feedback.performClick()
        onClick()
    }
}

/** Wraps a Material button, switch or chip callback with touch feedback. */
@Composable
fun hapticClick(onClick: () -> Unit): () -> Unit {
    val feedback = LocalAppHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    return remember(feedback) {
        {
            feedback.performClick()
            currentOnClick()
        }
    }
}

/** Wraps a callback that carries a value, such as a switch's `onCheckedChange`. */
@Composable
fun <T> hapticClick(onClick: (T) -> Unit): (T) -> Unit {
    val feedback = LocalAppHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    return remember(feedback) {
        { value: T ->
            feedback.performClick()
            currentOnClick(value)
        }
    }
}
