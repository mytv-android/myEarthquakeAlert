package com.github.mytv.myearthquakealert.ui.about

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.service.ActiveAlertHolder
import com.github.mytv.myearthquakealert.ui.about.AboutViewModel.UpdateState
import com.github.mytv.myearthquakealert.update.UpdateController
import com.github.mytv.myearthquakealert.update.formatFileSize

/** Fixed dark colours of the overlay (redesign .tvupd), the same in either theme. */
private object OverlayColors {
    val Container = Color(0xEB141B22)
    val Ink = Color(0xFFEEF1F4)
    val Muted = Color(0xFFAFB9C3)
    val Track = Color(0x24FFFFFF)
    val Bar = Color(0xFF9BCBF9)
}

/**
 * The 正在更新 overlay (redesign TVUPD, .tvupd): while the update card is in its 下载中 or
 * 校验中 state (UC down / verify) a 340 dp card sits at the bottom right of every screen —
 * "正在更新到 1.0.17", then the bar and "62% · 6.1 / 9.8 MB · 1.2 MB/s", or "核对安装包签名
 * 与完整性…" while verifying. Fixed dark, so it reads the same over the TV pages and a phone
 * screen; TV launchers show no notifications, so the TV shell always hosts it. Not
 * focusable; hidden while an alert is active.
 */
@Composable
fun UpdateProgressOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val states = remember(context) { UpdateUi.states(UpdateController.get(context)) }
    val state by states.collectAsStateWithLifecycle()
    val alert by ActiveAlertHolder.activeAlert.collectAsStateWithLifecycle()
    val visible = alert == null && (state is UpdateState.Downloading || state is UpdateState.Verifying)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.padding(end = 48.dp, bottom = 46.dp),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = OverlayColors.Container,
            contentColor = OverlayColors.Ink,
            shadowElevation = 12.dp,
            modifier = Modifier.width(340.dp),
        ) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                // Keep the last state while the card fades out.
                val s = state
                val info = (s as? UpdateState.Downloading)?.info ?: (s as? UpdateState.Verifying)?.updateInfo
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        if (s is UpdateState.Verifying) Icons.Filled.Verified else Icons.Filled.Downloading,
                        contentDescription = null,
                        tint = OverlayColors.Bar,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        stringResource(R.string.upd_tv_overlay_title, info?.let { displayVersion(it.versionName, it.versionCode) }.orEmpty()),
                        style = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
                    )
                }
                if (s is UpdateState.Downloading) {
                    val progress by animateFloatAsState(s.progress / 100f, label = "updateOverlayProgress")
                    Box(
                        Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(OverlayColors.Track),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(4.dp))
                                .background(OverlayColors.Bar),
                        )
                    }
                    val speed = if (s.speed > 0) " · " + stringResource(R.string.update_download_speed, formatFileSize(s.speed)) else ""
                    Text(
                        stringResource(R.string.pg_update_progress, s.progress, formatFileSize(s.downloaded), formatFileSize(s.total)) + speed,
                        style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp, fontFeatureSettings = "tnum"),
                        color = OverlayColors.Muted,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                } else {
                    Text(
                        stringResource(R.string.pg_update_verifying_desc),
                        style = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
                        color = OverlayColors.Muted,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}
