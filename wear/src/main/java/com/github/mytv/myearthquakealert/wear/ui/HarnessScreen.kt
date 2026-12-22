package com.github.mytv.myearthquakealert.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OpenOnPhoneDialog
import androidx.wear.compose.material3.OpenOnPhoneDialogDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.openOnPhoneDialogCurvedText
import com.github.mytv.myearthquakealert.wear.R
import com.github.mytv.myearthquakealert.wear.data.PhoneLink
import com.github.mytv.myearthquakealert.wear.data.WatchHarnessMessage
import com.github.mytv.myearthquakealert.wear.data.WatchStore
import com.github.mytv.myearthquakealert.wear.data.WireHarnessTool
import com.github.mytv.myearthquakealert.wear.ui.theme.LoadingShape
import com.github.mytv.myearthquakealert.wear.ui.theme.StatusTones
import com.github.mytv.myearthquakealert.wear.ui.theme.WatchColors
import kotlinx.coroutines.launch

private val QUICK_PROMPTS = listOf(
    R.string.harness_prompt_diag,
    R.string.harness_prompt_status,
    R.string.harness_prompt_quakes,
    R.string.harness_prompt_policy,
)

/**
 * 手表 › myHarness: sends short questions to the phone relay and shows the relayed answer
 * with tool receipts. API keys stay on the phone; write tools are refused here and must be
 * approved in the phone app. Custom questions can be composed on the phone in one tap.
 */
@Composable
fun HarnessScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by WatchStore.harness.collectAsStateWithLifecycle()
    val phone by WatchStore.phoneConnected.collectAsStateWithLifecycle()
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    var openedOnPhone by remember { mutableStateOf(false) }
    var phoneFailed by remember { mutableStateOf(false) }

    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item {
                ListHeader(modifier = Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.harness_title))
                }
            }
            item {
                Text(
                    stringResource(if (phone == false) R.string.harness_sub_off else R.string.harness_sub),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).transformedHeight(this, spec),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = WatchColors.Sub,
                )
            }
            if (state.messages.isNotEmpty()) {
                item {
                    ListHeader(modifier = Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                        Text(stringResource(R.string.harness_chat))
                    }
                }
                items(state.messages, key = { it.id }) { message ->
                    MessageCard(message, Modifier.fillMaxWidth().transformedHeight(this, spec))
                }
            } else {
                item {
                    Text(
                        stringResource(R.string.harness_empty),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).transformedHeight(this, spec),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        color = WatchColors.Sub,
                    )
                }
            }
            item {
                ListHeader(modifier = Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.harness_quick))
                }
            }
            items(QUICK_PROMPTS, key = { it }) { prompt ->
                val text = stringResource(prompt)
                Button(
                    onClick = { scope.launch { PhoneLink.sendHarness(context, text) } },
                    enabled = !state.sending,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    icon = { Icon(painterResource(R.drawable.ic_earthquake), contentDescription = null) },
                    label = { Text(text, maxLines = 2) },
                )
            }
            if (state.messages.isNotEmpty()) {
                item {
                    Button(
                        onClick = { WatchStore.clearHarness() },
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        icon = { Icon(painterResource(R.drawable.ic_phone_off), contentDescription = null) },
                        label = { Text(stringResource(R.string.harness_clear)) },
                    )
                }
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            if (PhoneLink.openOnPhone(context, PhoneLink.ROUTE_HARNESS)) openedOnPhone = true else phoneFailed = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    icon = { Icon(painterResource(R.drawable.ic_phone), contentDescription = null) },
                    label = { Text(stringResource(R.string.harness_open_phone)) },
                )
            }
        }
    }

    val phoneStyle = OpenOnPhoneDialogDefaults.curvedTextStyle
    val continueText = stringResource(R.string.open_on_phone)
    OpenOnPhoneDialog(
        visible = openedOnPhone,
        onDismissRequest = { openedOnPhone = false },
        curvedText = { openOnPhoneDialogCurvedText(continueText, phoneStyle) },
    )
    FailureDialog(
        visible = phoneFailed,
        onDismissRequest = { phoneFailed = false },
        title = stringResource(R.string.err_no_phone),
        next = stringResource(R.string.next_no_phone),
        noPhone = true,
    )
}

@Composable
private fun MessageCard(message: WatchHarnessMessage, modifier: Modifier = Modifier) {
    val container = when {
        message.error -> Color(0xFF2A1517)
        message.fromUser -> WatchColors.Chip
        else -> Color(0xFF14181C)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            if (message.fromUser) "你" else "myHarness",
            style = MaterialTheme.typography.labelSmall,
            color = if (message.fromUser) WatchColors.Sub else MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        if (message.toolCalls.isNotEmpty()) {
            message.toolCalls.forEach { tool -> ToolRow(tool) }
        }
        when {
            message.running && message.text.isBlank() -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LoadingShape(MaterialTheme.colorScheme.primary, Modifier.size(16.dp))
                Text(
                    stringResource(R.string.harness_thinking),
                    style = MaterialTheme.typography.bodySmall,
                    color = WatchColors.Sub,
                    maxLines = 2,
                )
            }
            message.text.isNotBlank() -> {
                val rendered = remember(message.text, message.fromUser, message.error) {
                    if (message.fromUser || message.error) {
                        AnnotatedString(message.text)
                    } else {
                        buildWatchMarkdown(message.text)
                    }
                }
                Text(
                    rendered,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (message.error) WatchColors.RedEdge else WatchColors.Text,
                )
            }
            else -> Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun ToolRow(tool: WireHarnessTool) {
    val statusLabel = when (tool.status) {
        "RUNNING" -> R.string.harness_tool_running
        "DENIED" -> R.string.harness_tool_denied
        "ERROR" -> R.string.harness_tool_error
        else -> R.string.harness_tool_done
    }
    val tone = when (tool.status) {
        "RUNNING" -> StatusTones.Warn.content
        "DENIED", "ERROR" -> StatusTones.Err.content
        else -> StatusTones.Ok.content
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.padding(top = 5.dp).size(6.dp).clip(CircleShape).background(tone))
        Column(Modifier.weight(1f)) {
            Text(
                "${tool.label.ifBlank { tool.name }} · ${stringResource(statusLabel)}",
                style = MaterialTheme.typography.labelSmall,
                color = WatchColors.Text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            tool.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyExtraSmall,
                    color = WatchColors.Sub,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
