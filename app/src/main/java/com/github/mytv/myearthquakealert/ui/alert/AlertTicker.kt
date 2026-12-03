@file:OptIn(ExperimentalComposeUiApi::class)

package com.github.mytv.myearthquakealert.ui.alert

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.service.AlertData
import com.github.mytv.myearthquakealert.ui.adaptive.requestFocusSettled
import com.github.mytv.myearthquakealert.ui.haptics.appClickable
import com.github.mytv.myearthquakealert.ui.map.EewMapStyle

/**
 * TV reminder (KINDS.tvalert): the programme keeps playing; a red subtitle bar runs along
 * the bottom edge and a small alert map sits in the top-right corner. The bar reads left to
 * right: the countdown on a darker block, one sentence (演练 · 地震预警 · place and magnitude,
 * then intensity, distance and what to do), then the keys. The bar holds focus, so OK
 * closes the alert; Back only closes it when 返回键关闭预警 is on.
 */
@Composable
internal fun AlertTicker(
    alert: AlertData,
    timeline: AlertTimeline,
    mapStyle: EewMapStyle,
    intenseThreshold: Int,
    allowBackDismiss: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    var userInteracted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // The bar is composed by now; retry only until the user starts navigating.
        focus.requestFocusSettled(isFocused = { userInteracted })
    }
    val mapShape = RoundedCornerShape(18.dp)
    val countdown = countdownDescription(timeline)
    val headline = listOf(stringResource(R.string.pg_alert_card_title), placeMagnitudeText(alert.event))
        .filter { it.isNotBlank() }
        .joinToString(" · ")
    val sentence = intensityDistanceText(alert) + " · " + stringResource(R.string.pg_alert_tv_tip)

    Box(
        modifier
            .fillMaxSize()
            .onPreviewKeyEvent {
                userInteracted = true
                false
            },
    ) {
        AlertMap(
            alert = alert,
            timeline = timeline,
            style = mapStyle,
            intenseThreshold = intenseThreshold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                .padding(top = 27.dp, end = 48.dp)
                .shadow(12.dp, mapShape)
                .size(width = 260.dp, height = 170.dp),
            shape = mapShape,
            border = BorderStroke(3.dp, Color.White.copy(alpha = 0.9f)),
            showAttribution = false,
            fitPaddingDp = 24,
        )

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(AlertColors.TickerBar)
                .focusRequester(focus)
                .appClickable(role = Role.Button, onClickLabel = stringResource(R.string.pg_alert_close), onClick = onDismiss)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .heightIn(min = 118.dp)
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ---- countdown block (prototype .tvcap .cd)
            Column(
                Modifier
                    .width(150.dp)
                    .fillMaxHeight()
                    .background(AlertColors.TickerCount)
                    .clearAndSetSemantics { contentDescription = countdown },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (timeline.sArrived) {
                    val size = fixedSp(30.dp)
                    Text(
                        stringResource(R.string.pg_alert_arrived),
                        color = Color.White,
                        fontSize = size,
                        lineHeight = size * 1.2f,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                } else {
                    Text(
                        timeline.sCountdown.toString(),
                        color = Color.White,
                        style = fixedNumerals(60.dp),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        stringResource(R.string.rd_alert_tv_cd_label),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(24.dp))

            // ---- one sentence
            Column(
                Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (alert.isSimulation) DrillTag(Modifier.padding(end = 10.dp))
                    Text(
                        headline,
                        color = Color.White,
                        fontSize = 24.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = tabularStyle(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    sentence,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    style = tabularStyle(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.width(24.dp))

            // ---- keys
            Text(
                stringResource(if (allowBackDismiss) R.string.pg_alert_tv_keys_back else R.string.pg_alert_tv_keys_keep),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.End,
            )
            Spacer(Modifier.width(48.dp))
        }
    }
}
