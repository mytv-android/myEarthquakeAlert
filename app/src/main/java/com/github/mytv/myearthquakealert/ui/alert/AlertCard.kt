package com.github.mytv.myearthquakealert.ui.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.service.AlertData

/**
 * Floating alert card (KINDS.float): REMIND tier and narrow overlay windows, shown over
 * whatever is in use. The countdown on the left in condensed numerals, then 演练 · 地震预警
 * · 第 n 报, the place with the magnitude, intensity and distance; below, 静音 · 关闭 · 查看
 * in equal widths with 查看 (the primary action) on the right. The window is full width in
 * portrait and 66 % wide in landscape (AlertOverlayService sizes it; the card fills it).
 */
@Composable
internal fun AlertCard(
    alert: AlertData,
    timeline: AlertTimeline,
    muted: Boolean,
    showMute: Boolean,
    onClose: () -> Unit,
    onDetails: () -> Unit,
    onMute: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(28.dp)
    val title = stringResource(R.string.pg_alert_card_title)
    val countdown = countdownDescription(timeline)

    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AlertColors.Card)
            .semantics { paneTitle = title }
            .padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardCountdown(timeline, Modifier.clearAndSetSemantics { contentDescription = countdown })
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (alert.isSimulation) DrillTag()
                    Text(
                        title,
                        color = AlertColors.Text,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        reportLabel(alert.event),
                        color = AlertColors.Muted,
                        fontSize = 12.5.sp,
                        style = tabularStyle(),
                        maxLines = 1,
                    )
                }
                Text(
                    placeMagnitudeText(alert.event),
                    color = AlertColors.Text,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Medium,
                    style = tabularStyle(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    intensityDistanceText(alert),
                    color = AlertColors.Muted,
                    fontSize = 13.5.sp,
                    style = tabularStyle(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showMute) {
                MuteAlertButton(
                    muted = muted,
                    onClick = onMute,
                    modifier = Modifier.weight(1f),
                    height = 44.dp,
                    fontSize = 14.5.sp,
                    showIcon = false,
                )
            }
            SoftAlertButton(
                label = stringResource(R.string.pg_alert_close),
                onClick = onClose,
                modifier = Modifier.weight(1f),
                height = 44.dp,
                fontSize = 14.5.sp,
            )
            PrimaryAlertButton(
                label = stringResource(R.string.pg_alert_details),
                onClick = onDetails,
                modifier = Modifier.weight(1f),
                height = 44.dp,
                fontSize = 14.5.sp,
                focusRequester = focusRequester,
            )
        }
    }
}

/** "17 秒" on one baseline (prototype `.fc-l`); 已到达 once the waves arrived. */
@Composable
private fun CardCountdown(timeline: AlertTimeline, modifier: Modifier = Modifier) {
    if (timeline.sArrived) {
        val size = fixedSp(26.dp)
        Text(
            stringResource(R.string.pg_alert_arrived),
            color = AlertColors.Text,
            fontSize = size,
            lineHeight = size * 1.2f,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = modifier,
        )
    } else {
        Row(modifier) {
            Text(
                timeline.sCountdown.toString(),
                color = AlertColors.Text,
                style = fixedNumerals(58.dp),
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .widthIn(min = 66.dp)
                    .alignByBaseline(),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                stringResource(R.string.pg_alert_seconds),
                color = AlertColors.Soft,
                fontSize = 15.sp,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}
