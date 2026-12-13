package com.github.mytv.myearthquakealert.ui.about

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mytv.myearthquakealert.BuildConfig
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.UpdateChannel
import com.github.mytv.myearthquakealert.data.model.UpdateInfo
import com.github.mytv.myearthquakealert.service.ActiveAlertHolder
import com.github.mytv.myearthquakealert.ui.haptics.hapticClick
import com.github.mytv.myearthquakealert.ui.about.AboutViewModel.UpdateState
import com.github.mytv.myearthquakealert.ui.adaptive.LayoutKind
import com.github.mytv.myearthquakealert.ui.adaptive.LocalResolvedLayout
import com.github.mytv.myearthquakealert.ui.components.rememberAnimationsEnabled
import com.github.mytv.myearthquakealert.ui.settings.components.Pill
import com.github.mytv.myearthquakealert.ui.settings.components.focusHighlight
import com.github.mytv.myearthquakealert.ui.settings.components.rememberFormats
import com.github.mytv.myearthquakealert.ui.theme.Numerals
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import com.github.mytv.myearthquakealert.ui.theme.status
import com.github.mytv.myearthquakealert.update.SessionInstaller
import com.github.mytv.myearthquakealert.update.UpdateFailure
import com.github.mytv.myearthquakealert.update.WaitReason
import com.github.mytv.myearthquakealert.update.formatFileSize

@Composable
fun channelLabel(channel: UpdateChannel): String = when (channel) {
    UpdateChannel.STABLE -> stringResource(R.string.pg_channel_stable)
    UpdateChannel.PREVIEW -> stringResource(R.string.pg_channel_preview)
}

/**
 * App identity (redesign .ident): the cookie-shaped mark, the app name and
 * "版本 1.0（116）· 稳定版", centred; [description] adds the one-line app description.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppIdentity(channel: UpdateChannel, modifier: Modifier = Modifier, description: String? = null) {
    Column(
        modifier.fillMaxWidth().padding(start = Spacing.page, end = Spacing.page, top = 8.dp, bottom = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(84.dp)
                .clip(MaterialShapes.Cookie12Sided.toShape())
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_pg_earthquake), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(40.dp))
        }
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
        )
        Text(
            stringResource(R.string.pg_version_line, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, channelLabel(channel)),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!description.isNullOrEmpty()) {
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp).widthIn(max = 300.dp),
            )
        }
    }
}

/** Tone of the update card (redesign .uc / .uc.ok / .uc.err). */
private enum class CardTone { INFO, OK, ERROR }

/** One button of the card's action row (.uc-a): equal widths, the primary one filled. */
private class CardAction(
    val label: String,
    val onClick: () -> Unit,
    val primary: Boolean = false,
    val enabled: Boolean = true,
    val icon: ImageVector? = null,
)

/**
 * The state card of 关于与更新 (redesign UC, 17 states): 已是最新 / 尚未检查 / 检查中 / 已知有新版 /
 * 可更新 / 移动数据 / 等待 Wi-Fi / 等待网络 / 连接中断 / 下载中 / 已暂停 / 校验中 / 可安装 /
 * 预警进行中 / 需要安装权限 / 安装中 / 失败. On TV the primary action takes the focus and the
 * download progress moves to the bottom-right overlay ([UpdateProgressOverlay]).
 */
@Composable
fun UpdateStateCard(
    viewModel: AboutViewModel,
    channel: UpdateChannel,
    wifiOnly: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.updateState.collectAsStateWithLifecycle()
    val alert by ActiveAlertHolder.activeAlert.collectAsStateWithLifecycle()
    val tv = LocalResolvedLayout.current.kind == LayoutKind.TV
    var silentInstallExpected by remember(context) { mutableStateOf(SessionInstaller.silentInstallExpected(context)) }
    var canRequestInstalls by remember(context) { mutableStateOf(SessionInstaller.canRequestInstalls(context)) }
    var meteredConfirm by remember { mutableStateOf<UpdateInfo?>(null) }
    val primaryFocus = remember { FocusRequester() }

    LifecycleResumeEffect(context) {
        silentInstallExpected = SessionInstaller.silentInstallExpected(context)
        canRequestInstalls = SessionInstaller.canRequestInstalls(context)
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { viewModel.onInstallPageOpened() }
    LaunchedEffect(state) { viewModel.onShown(state) }
    // TV: focus lands on 立即更新 / 立即安装 (design §8 电视).
    val focusKey = state.let { it is UpdateState.Available || (it is UpdateState.ReadyToInstall && !it.deferred) }
    LaunchedEffect(tv, focusKey, state::class) {
        if (tv && focusKey) runCatching { primaryFocus.requestFocus() }
    }
    val startDownload: (UpdateInfo) -> Unit = { info -> if (wifiOnly && isMetered(context)) meteredConfirm = info else viewModel.downloadUpdate(info) }
    val cancel = stringResource(R.string.cancel)
    val cancelDownload = stringResource(R.string.pg_update_cancel_download)
    val frame: @Composable (CardTone, ImageVector, String, List<CardAction>, @Composable ColumnScope.() -> Unit) -> Unit =
        { tone, icon, heading, actions, body -> UpdateCard(tone, icon, heading, actions, primaryFocus, modifier, body) }

    when (val s = state) {
        UpdateState.Idle, UpdateState.UpToDate -> IdleCard(viewModel, s, channel, primaryFocus, modifier)
        UpdateState.Checking -> frame(CardTone.INFO, Icons.Filled.Sync, stringResource(R.string.update_checking), emptyList()) {
            SpinnerText(stringResource(R.string.pg_update_checking_desc))
        }
        is UpdateState.Available -> frame(
            CardTone.INFO,
            Icons.Filled.NewReleases,
            stringResource(R.string.update_available),
            listOf(
                CardAction(stringResource(R.string.update_later), { viewModel.dismiss(UpdateState.Available(s.updateInfo)) }),
                CardAction(stringResource(if (tv) R.string.update_now else R.string.pg_update_download_install), { startDownload(s.updateInfo) }, primary = true),
            ),
        ) {
            VersionLine(s.updateInfo)
            CardMeta(updateMeta(s.updateInfo))
            val notes = s.updateInfo.notes.filter { it.isNotBlank() }
            if (notes.isNotEmpty()) {
                Column(Modifier.padding(top = 10.dp)) {
                    notes.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp)) }
                }
            }
        }
        is UpdateState.Waiting -> {
            val (icon, heading, desc) = when (s.reason) {
                WaitReason.UNMETERED -> Triple(Icons.Filled.Wifi, R.string.upd_waiting_wifi, R.string.upd_waiting_wifi_desc)
                WaitReason.NETWORK -> Triple(Icons.Filled.SignalWifiOff, R.string.upd_waiting_network, R.string.upd_waiting_network_desc)
                WaitReason.RETRY -> Triple(Icons.Filled.SyncProblem, R.string.upd_waiting_retry, R.string.upd_waiting_retry_desc)
                WaitReason.STARTING -> Triple(Icons.Filled.Downloading, R.string.upd_waiting_starting, R.string.pg_update_monitoring_continues)
            }
            frame(
                CardTone.INFO,
                icon,
                stringResource(heading),
                buildList {
                    add(CardAction(cancelDownload, viewModel::cancelDownload))
                    if (s.reason == WaitReason.UNMETERED) {
                        add(CardAction(stringResource(R.string.pg_update_download_anyway), { viewModel.downloadUpdate(s.info, allowMetered = true) }, primary = true))
                    }
                },
            ) {
                VersionLine(s.info)
                if (s.downloaded > 0 && s.total > 0) {
                    val percent = (s.downloaded * 100 / s.total).toInt().coerceIn(0, 100)
                    ProgressLine(stringResource(R.string.pg_update_progress, percent, formatFileSize(s.downloaded), formatFileSize(s.total)))
                }
                CardText(stringResource(desc))
            }
        }
        is UpdateState.Downloading -> frame(
            CardTone.INFO,
            Icons.Filled.Downloading,
            stringResource(R.string.pg_update_downloading),
            listOf(
                CardAction(cancelDownload, viewModel::cancelDownload),
                CardAction(stringResource(R.string.upd_pause), viewModel::pauseDownload),
            ),
        ) {
            VersionLine(s.info)
            if (!tv) WavyBar(s.progress / 100f)
            ProgressLine(
                stringResource(R.string.pg_update_progress, s.progress, formatFileSize(s.downloaded), formatFileSize(s.total)),
                if (s.speed > 0) stringResource(R.string.update_download_speed, formatFileSize(s.speed)) else null,
            )
            CardText(stringResource(if (tv) R.string.upd_tv_progress_hint else R.string.pg_update_monitoring_continues))
        }
        is UpdateState.Paused -> frame(
            CardTone.INFO,
            Icons.Filled.PauseCircle,
            stringResource(R.string.upd_paused_title),
            listOf(
                CardAction(cancelDownload, viewModel::cancelDownload),
                CardAction(stringResource(R.string.upd_resume), viewModel::resumeDownload, primary = true),
            ),
        ) {
            VersionLine(s.info)
            Bar(s.progress / 100f)
            CardText(stringResource(R.string.upd_paused_desc, s.progress, formatFileSize(s.downloaded), formatFileSize(s.total)))
        }
        is UpdateState.Verifying -> frame(CardTone.INFO, Icons.Filled.Verified, stringResource(R.string.pg_update_verifying), emptyList()) {
            VersionLine(s.updateInfo)
            SpinnerText(stringResource(R.string.pg_update_verifying_desc))
        }
        is UpdateState.ReadyToInstall -> frame(
            CardTone.INFO,
            Icons.Filled.Verified,
            stringResource(R.string.pg_update_verified),
            buildList {
                if (!s.deferred && alert == null) add(CardAction(stringResource(R.string.update_later), viewModel::deferInstall))
                add(CardAction(stringResource(R.string.pg_update_install_now), viewModel::installUpdate, primary = true, enabled = alert == null))
            },
        ) {
            VersionLine(s.info)
            if (alert != null) {
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(R.string.upd_alert_active),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            } else if (s.deferred) {
                CardText(stringResource(R.string.upd_ready_deferred))
            } else {
                CardText(stringResource(if (silentInstallExpected) R.string.upd_install_expected_silent else R.string.upd_install_expected_confirm))
                CardText(stringResource(R.string.upd_verified_detail, stringResource(R.string.pg_update_verified_desc)))
                CardText(stringResource(R.string.pg_update_install_note))
                if (!canRequestInstalls) CardText(stringResource(R.string.upd_permission_first))
            }
        }
        is UpdateState.NeedsInstallPermission -> frame(
            CardTone.INFO,
            Icons.Filled.Shield,
            stringResource(R.string.pg_update_permission_title),
            listOf(
                CardAction(cancel, { viewModel.dismiss(s) }),
                CardAction(stringResource(R.string.pg_update_grant), { viewModel.requestInstallPermission(context) }, primary = true),
            ),
        ) {
            VersionLine(s.info)
            CardText(stringResource(R.string.upd_permission_explain))
            CardText(stringResource(R.string.pg_update_permission_desc))
        }
        is UpdateState.WaitingSystemInstall -> frame(
            CardTone.INFO,
            Icons.Filled.InstallMobile,
            stringResource(R.string.upd_external_title),
            listOf(
                CardAction(cancel, viewModel::dismissSystemInstall),
                CardAction(stringResource(R.string.upd_external_reopen), viewModel::reopenSystemInstaller, primary = true),
            ),
        ) {
            VersionLine(s.info)
            CardText(stringResource(if (s.automatic) R.string.upd_external_fallback_desc else R.string.upd_external_desc))
        }
        is UpdateState.Installing -> frame(
            CardTone.INFO,
            Icons.Filled.InstallMobile,
            stringResource(R.string.upd_installing_title),
            if (s.canContinue) listOf(CardAction(stringResource(R.string.upd_continue_install), { viewModel.continueInstall(context) }, primary = true)) else emptyList(),
        ) {
            VersionLine(s.info)
            SpinnerText(
                stringResource(
                    when {
                        s.canContinue -> R.string.upd_installing_desc
                        silentInstallExpected -> R.string.upd_installing_silent
                        else -> R.string.upd_installing_preparing
                    }
                )
            )
        }
        is UpdateState.Error -> {
            val heading = when (s.stage) {
                UpdateState.Stage.CHECK -> R.string.upd_err_title_check
                UpdateState.Stage.DOWNLOAD -> R.string.upd_err_title_download
                UpdateState.Stage.VERIFY -> R.string.upd_err_title_verify
                UpdateState.Stage.INSTALL -> R.string.upd_err_title_install
            }
            val reinstall = s.stage == UpdateState.Stage.INSTALL && s.failure != UpdateFailure.FILE_MISSING && s.failure != UpdateFailure.SHA256
            frame(
                CardTone.ERROR,
                Icons.Filled.Error,
                stringResource(heading),
                listOf(
                    CardAction(cancel, { viewModel.dismiss(s) }),
                    CardAction(
                        stringResource(if (reinstall) R.string.pg_update_install_again else R.string.update_retry),
                        {
                            when {
                                s.stage == UpdateState.Stage.CHECK -> viewModel.checkForUpdate()
                                reinstall -> viewModel.retryInstall()
                                else -> s.retryInfo?.let(startDownload) ?: viewModel.checkForUpdate()
                            }
                        },
                        primary = true,
                    ),
                ),
            ) {
                s.retryInfo?.let { CardMeta(displayVersion(it.versionName, it.versionCode)) }
                CardText(failureText(s.failure, s.detail))
                if (!s.failure.hasArgument && !s.detail.isNullOrBlank()) CardMeta(s.detail)
            }
        }
    }

    meteredConfirm?.let { info ->
        MeteredDialog(
            size = formatFileSize(info.size),
            onWait = { meteredConfirm = null; viewModel.downloadUpdate(info, allowMetered = false) },
            onDownload = { meteredConfirm = null; viewModel.downloadUpdate(info, allowMetered = true) },
            onDismiss = { meteredConfirm = null },
        )
    }
}

/** 使用移动数据下载？ (redesign SHEETS.metered): 等待 Wi-Fi or 仍然下载. */
@Composable
private fun MeteredDialog(size: String, onWait: () -> Unit, onDownload: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(stringResource(R.string.pg_update_metered_title)) },
        text = {
            Text(
                stringResource(R.string.pg_update_metered_desc, size),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 25.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(onClick = hapticClick(onDownload), modifier = Modifier.focusHighlight(PillShape)) {
                Text(stringResource(R.string.pg_update_download_anyway))
            }
        },
        dismissButton = {
            TextButton(onClick = hapticClick(onWait), modifier = Modifier.focusHighlight(PillShape)) {
                Text(stringResource(R.string.upd_wait_wifi))
            }
        },
    )
}

@Composable
private fun IdleCard(viewModel: AboutViewModel, state: UpdateState, channel: UpdateChannel, primaryFocus: FocusRequester, modifier: Modifier) {
    val formats = rememberFormats()
    val lastCheckedAt by viewModel.lastCheckedAt.collectAsStateWithLifecycle()
    val known by viewModel.knownUpdate.collectAsStateWithLifecycle()
    val knownUpdate = known
    if (knownUpdate != null && state == UpdateState.Idle) {
        UpdateCard(
            CardTone.INFO,
            Icons.Filled.NewReleases,
            stringResource(R.string.update_available),
            listOf(CardAction(stringResource(R.string.pg_update_fetch), viewModel::checkForUpdate, primary = true)),
            primaryFocus,
            modifier,
        ) {
            VersionText(displayVersion(knownUpdate.versionName, knownUpdate.versionCode), prerelease = false)
            CardText(stringResource(R.string.pg_update_known_hint))
        }
        return
    }
    val checked = lastCheckedAt > 0L
    UpdateCard(
        CardTone.OK,
        Icons.Filled.CheckCircle,
        stringResource(if (checked) R.string.update_up_to_date else R.string.pg_update_never_checked),
        listOf(CardAction(stringResource(R.string.check_update), viewModel::checkForUpdate)),
        primaryFocus,
        modifier,
    ) {
        CardText(
            if (checked) {
                stringResource(R.string.pg_update_last_check, formats.dayTime(lastCheckedAt, System.currentTimeMillis(), seconds = false), channelLabel(channel))
            } else {
                stringResource(R.string.pg_update_auto_desc)
            }
        )
    }
}

@Composable
internal fun failureText(failure: UpdateFailure, detail: String?): String =
    if (failure.hasArgument) stringResource(failure.message, detail.orEmpty()) else stringResource(failure.message)

/** "1.0.17" in 40 sp condensed numerals, with the 预览版 badge for prereleases (redesign .uv). */
@Composable
private fun VersionLine(info: UpdateInfo) {
    VersionText(displayVersion(info.versionName, info.versionCode), info.prerelease)
}

@Composable
private fun VersionText(version: String, prerelease: Boolean) {
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            version,
            style = MaterialTheme.typography.displaySmall.copy(fontFamily = Numerals, fontSize = 40.sp, lineHeight = 40.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"),
        )
        if (prerelease) {
            Pill(stringResource(R.string.pg_channel_preview), MaterialTheme.status.warn, Color(0xFF2A1900))
        }
    }
}

@Composable
private fun updateMeta(info: UpdateInfo): String {
    val parts = buildList {
        if (info.size > 0) add(formatFileSize(info.size))
        info.publishedAt.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.pg_update_published, it.take(10))) }
        add(stringResource(if (info.prerelease) R.string.pg_channel_preview else R.string.pg_channel_stable))
    }
    return parts.joinToString(" · ")
}

private val PillShape = RoundedCornerShape(50)

/**
 * The card frame (redesign .uc): 28 dp corners, 20 dp padding, heading with its icon, the body,
 * then the action row. INFO is the primary-soft container; OK and ERROR tint the surface.
 */
@Composable
private fun UpdateCard(
    tone: CardTone,
    icon: ImageVector,
    heading: String,
    actions: List<CardAction>,
    primaryFocus: FocusRequester,
    modifier: Modifier = Modifier,
    body: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val base = colors.surfaceContainerLow
    val (container, content, iconTint) = when (tone) {
        CardTone.INFO -> Triple(colors.secondaryContainer, colors.onSecondaryContainer, colors.onSecondaryContainer)
        CardTone.OK -> Triple(MaterialTheme.status.ok.copy(alpha = 0.16f).compositeOver(base), colors.onSurface, MaterialTheme.status.ok)
        CardTone.ERROR -> Triple(colors.error.copy(alpha = 0.14f).compositeOver(base), colors.onSurface, colors.error)
    }
    CompositionLocalProvider(LocalContentColor provides content) {
        Column(
            modifier
                .fillMaxWidth()
                .padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)
                .clip(RoundedCornerShape(28.dp))
                .background(container)
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                Text(heading, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
            }
            body()
            if (actions.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    actions.forEach { action ->
                        val focus = if (action.primary) Modifier.focusRequester(primaryFocus) else Modifier
                        Button(
                            onClick = hapticClick(action.onClick),
                            enabled = action.enabled,
                            colors = if (action.primary) {
                                ButtonDefaults.buttonColors()
                            } else {
                                ButtonDefaults.buttonColors(containerColor = content.copy(alpha = 0.10f), contentColor = content)
                            },
                            modifier = Modifier.weight(1f).height(48.dp).then(focus).focusHighlight(PillShape),
                        ) {
                            action.icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp).padding(end = 6.dp)) }
                            Text(action.label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp),
        color = LocalContentColor.current.copy(alpha = 0.9f),
        modifier = Modifier.padding(top = 10.dp),
    )
}

@Composable
private fun CardMeta(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
        color = LocalContentColor.current.copy(alpha = 0.75f),
        modifier = Modifier.padding(top = 10.dp),
    )
}

/** "62% · 6.1 / 9.8 MB" on the left and the speed on the right (redesign .uc .pr). */
@Composable
private fun ProgressLine(left: String, right: String? = null) {
    val color = LocalContentColor.current.copy(alpha = 0.85f)
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontFeatureSettings = "tnum")
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(left, style = style, color = color, modifier = Modifier.weight(1f))
        if (right != null) Text(right, style = style, color = color)
    }
}

/** A line with the 18 dp spinner in front (redesign .spin). */
@Composable
private fun SpinnerText(text: String) {
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current.copy(alpha = 0.8f), strokeWidth = 2.5.dp)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp),
            color = LocalContentColor.current.copy(alpha = 0.9f),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** 8 dp progress track tinted with the card's content colour (redesign .uc .bar). */
@Composable
private fun Bar(progress: Float) {
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(8.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = LocalContentColor.current.copy(alpha = 0.14f),
        strokeCap = StrokeCap.Round,
        drawStopIndicator = {},
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WavyBar(progress: Float) {
    val animate = rememberAnimationsEnabled()
    LinearWavyProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = LocalContentColor.current.copy(alpha = 0.14f),
        waveSpeed = if (animate) 20.dp else 0.dp,
    )
}

private fun isMetered(context: Context): Boolean =
    context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
