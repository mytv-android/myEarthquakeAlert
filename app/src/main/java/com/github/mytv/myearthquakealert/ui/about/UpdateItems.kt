package com.github.mytv.myearthquakealert.ui.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.UpdateChannel
import com.github.mytv.myearthquakealert.data.repository.GithubMirror
import com.github.mytv.myearthquakealert.data.repository.UpdateRepository
import com.github.mytv.myearthquakealert.ui.components.SheetHeader
import com.github.mytv.myearthquakealert.ui.components.SheetOption
import com.github.mytv.myearthquakealert.ui.settings.components.RowActionIcon
import com.github.mytv.myearthquakealert.ui.settings.components.RowChevron
import com.github.mytv.myearthquakealert.ui.settings.components.RowOk
import com.github.mytv.myearthquakealert.ui.settings.components.RowValue
import com.github.mytv.myearthquakealert.ui.settings.components.SegmentedChoice
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsSheet
import com.github.mytv.myearthquakealert.ui.settings.components.SwitchSettingsRow

/** Settings of the update flow shown on 设置 › 关于与更新. */
data class UpdatePreferences(
    val autoCheck: Boolean,
    val wifiOnly: Boolean,
    val channel: UpdateChannel,
    /** Pinned GitHub mirror; [GithubMirror.AUTO] probes every route. */
    val githubMirror: GithubMirror = GithubMirror.AUTO,
)

/**
 * 关于与更新 (redesign VIEWS.update): identity, the state card, 更新设置 (with the GitHub 镜像源
 * row and its sheet), changelog and licences.
 */
fun LazyListScope.updateItems(
    viewModel: AboutViewModel,
    preferences: UpdatePreferences,
    onAutoCheckChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onChannelChange: (UpdateChannel) -> Unit,
    onGithubMirrorChange: (GithubMirror) -> Unit = {},
    onOpenUrl: (String) -> Unit,
    onOpenAbout: (() -> Unit)?,
) {
    item(key = "upd-id") { AppIdentity(preferences.channel) }
    item(key = "upd-card") { UpdateStateCard(viewModel, preferences.channel, preferences.wifiOnly) }
    item(key = "upd-settings") {
        UpdateSettingsGroup(
            preferences = preferences,
            onAutoCheckChange = onAutoCheckChange,
            onWifiOnlyChange = onWifiOnlyChange,
            onChannelChange = onChannelChange,
            onGithubMirrorChange = onGithubMirrorChange,
        )
    }
    item(key = "upd-links") {
        SettingsGroup(stringResource(R.string.pg_more)) {
            row {
                SettingsRow(
                    title = stringResource(R.string.pg_about_changelog),
                    subtitle = stringResource(R.string.pg_about_changelog_value),
                    onClick = { onOpenUrl(UpdateRepository.RELEASES_URL) },
                    trailing = { RowActionIcon(Icons.AutoMirrored.Filled.OpenInNew) },
                )
            }
            if (onOpenAbout != null) {
                row {
                    SettingsRow(
                        title = stringResource(R.string.pg_about_licenses_sources),
                        onClick = onOpenAbout,
                        trailing = { RowChevron() },
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateSettingsGroup(
    preferences: UpdatePreferences,
    onAutoCheckChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onChannelChange: (UpdateChannel) -> Unit,
    onGithubMirrorChange: (GithubMirror) -> Unit,
) {
    var mirrors by rememberSaveable { mutableStateOf(false) }
    SettingsGroup(stringResource(R.string.pg_update_settings)) {
        row {
            SwitchSettingsRow(
                title = stringResource(R.string.pg_update_auto_check),
                subtitle = stringResource(R.string.pg_update_auto_desc),
                checked = preferences.autoCheck,
                onCheckedChange = onAutoCheckChange,
            )
        }
        row {
            SwitchSettingsRow(
                title = stringResource(R.string.pg_update_wifi_only),
                subtitle = stringResource(R.string.pg_update_wifi_only_desc),
                checked = preferences.wifiOnly,
                onCheckedChange = onWifiOnlyChange,
            )
        }
        row { ChannelRow(preferences.channel, onChannelChange) }
        row {
            SettingsRow(
                title = stringResource(R.string.pg_update_github_mirror),
                subtitle = mirrorDescription(preferences.githubMirror),
                onClick = { mirrors = true },
                trailing = { RowValue(preferences.githubMirror.label) },
            )
        }
        row {
            SettingsRow(
                title = stringResource(R.string.pg_update_verification),
                subtitle = stringResource(R.string.pg_update_verification_desc),
                trailing = { RowOk() },
            )
        }
    }
    if (mirrors) {
        MirrorSheet(
            selected = preferences.githubMirror,
            onSelect = { onGithubMirrorChange(it); mirrors = false },
            onDismiss = { mirrors = false },
        )
    }
}

/** 更新通道: title and explanation, then the two channels as equal segments (redesign .srow.tall). */
@Composable
private fun ChannelRow(channel: UpdateChannel, onChannelChange: (UpdateChannel) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
        Text(
            stringResource(R.string.pg_update_channel),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
        )
        Text(
            stringResource(if (channel == UpdateChannel.PREVIEW) R.string.pg_channel_preview_desc else R.string.pg_channel_stable_desc),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SegmentedChoice(
            options = UpdateChannel.entries.map { it to channelLabel(it) },
            selected = channel,
            onSelect = onChannelChange,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/**
 * What a mirror does. The update code does not keep the measured latency of each route (the
 * probe results are an internal five-minute cache), so the sheet shows this instead.
 */
@Composable
private fun mirrorDescription(mirror: GithubMirror): String = when (mirror) {
    GithubMirror.AUTO -> stringResource(R.string.pg_update_github_mirror_auto)
    GithubMirror.DIRECT -> stringResource(R.string.pg_update_github_mirror_direct)
    else -> if (mirror.proxiesApi) {
        stringResource(R.string.rs_mirror_pinned)
    } else {
        stringResource(R.string.rs_mirror_pinned_download)
    }
}

/** GitHub 镜像源 (redesign SHEETS.mirror): one option per route; picking applies and closes. */
@Composable
private fun MirrorSheet(selected: GithubMirror, onSelect: (GithubMirror) -> Unit, onDismiss: () -> Unit) {
    SettingsSheet(onDismiss) {
        SheetHeader(
            title = stringResource(R.string.pg_update_github_mirror),
            description = stringResource(R.string.rs_mirror_sheet_desc),
        )
        GithubMirror.entries.forEach { mirror ->
            SheetOption(
                selected = mirror == selected,
                title = mirror.label,
                description = mirrorDescription(mirror),
                onClick = { onSelect(mirror) },
            )
        }
    }
}
