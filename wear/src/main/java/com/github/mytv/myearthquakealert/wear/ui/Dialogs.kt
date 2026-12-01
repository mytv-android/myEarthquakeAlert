package com.github.mytv.myearthquakealert.wear.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.ConfirmationDialog
import androidx.wear.compose.material3.ConfirmationDialogDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SuccessConfirmationDialog
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.confirmationDialogCurvedText
import com.github.mytv.myearthquakealert.wear.R
import com.github.mytv.myearthquakealert.wear.data.CommandOutcome
import com.github.mytv.myearthquakealert.wear.data.WatchStore
import com.github.mytv.myearthquakealert.wear.data.WearPaths
import com.github.mytv.myearthquakealert.wear.data.WireCommandResult

/**
 * Success / failure confirmation of the last 暂停 / 恢复 / 开启 command sent to the phone
 * (design wdlg): success is the curved text along the bezel with a check (已暂停 1 小时 ✓) and
 * dismisses itself; failure is a red icon, what went wrong and the next step
 * (手机未连接 · 靠近手机或打开蓝牙后再试).
 */
@Composable
fun CommandOutcomeDialog() {
    val outcome by WatchStore.commandOutcome.collectAsStateWithLifecycle()
    // Keep the last outcome so the dialog can animate out after it was consumed.
    var shown by remember { mutableStateOf<CommandOutcome?>(null) }
    LaunchedEffect(outcome) { outcome?.let { shown = it } }
    val current = outcome
    val last = shown
    val style = ConfirmationDialogDefaults.curvedTextStyle
    val successText = last?.let { stringResource(successText(it.command)) } ?: ""
    SuccessConfirmationDialog(
        visible = current != null && current.ok,
        onDismissRequest = { current?.let { WatchStore.consumeOutcome(it.id) } },
        curvedText = { confirmationDialogCurvedText(successText, style) },
    )
    val failure = failureText(last?.error)
    FailureDialog(
        visible = current != null && !current.ok,
        onDismissRequest = { current?.let { WatchStore.consumeOutcome(it.id) } },
        title = stringResource(failure.first),
        next = stringResource(failure.second),
        noPhone = last?.error == CommandOutcome.ERR_NO_PHONE,
    )
}

/** Red icon, the reason and the next step; stays a little longer so it can be read. */
@Composable
fun FailureDialog(visible: Boolean, onDismissRequest: () -> Unit, title: String, next: String, noPhone: Boolean) {
    ConfirmationDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        text = {
            Text(
                title,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                next,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
            )
        },
        colors = ConfirmationDialogDefaults.failureColors(),
        durationMillis = FAILURE_MS,
    ) {
        if (noPhone) {
            ConfirmationDialogDefaults.ConnectionFailureIcon()
        } else {
            Icon(painterResource(R.drawable.ic_warning), contentDescription = null, modifier = Modifier.size(36.dp))
        }
    }
}

private const val FAILURE_MS = 6_000L

private fun successText(command: String): Int = when (command) {
    WearPaths.CMD_PAUSE -> R.string.done_paused
    WearPaths.CMD_RESUME -> R.string.done_resumed
    else -> R.string.done_started
}

/** What went wrong and what to do next. */
private fun failureText(error: String?): Pair<Int, Int> = when (error) {
    CommandOutcome.ERR_NO_PHONE -> R.string.err_no_phone to R.string.next_no_phone
    CommandOutcome.ERR_NO_REPLY -> R.string.err_no_reply to R.string.next_no_reply
    WireCommandResult.ERR_OFF -> R.string.err_off to R.string.next_off
    WireCommandResult.ERR_BACKGROUND -> R.string.err_background to R.string.next_background
    WireCommandResult.ERR_TIMEOUT -> R.string.err_timeout to R.string.next_later
    else -> R.string.err_failed to R.string.next_later
}
