package com.github.mytv.myearthquakealert.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.ui.about.UpdatePreferences
import com.github.mytv.myearthquakealert.ui.about.aboutItems
import com.github.mytv.myearthquakealert.ui.about.updateItems
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsPageScaffold

/** 设置 › 关于与更新 (redesign VIEWS.update). */
@Composable
internal fun UpdatePage(env: SettingsEnv, onBack: (() -> Unit)?, onOpenAbout: () -> Unit) {
    val settings = env.settings
    val actions = env.actions
    SettingsPageScaffold(title = stringResource(R.string.pg_about_update), onBack = onBack, showHeader = false) {
        updateItems(
            viewModel = env.updateViewModel,
            preferences = UpdatePreferences(
                settings.updateAutoCheck,
                settings.updateWifiOnly,
                settings.updateChannel,
                settings.updateGithubMirror,
            ),
            onAutoCheckChange = { on -> actions.edit { updateUpdateAutoCheck(on) } },
            onWifiOnlyChange = { on -> actions.edit { updateUpdateWifiOnly(on) } },
            onChannelChange = { channel -> actions.edit { updateUpdateChannel(channel) } },
            onGithubMirrorChange = { mirror -> actions.edit { updateUpdateGithubMirror(mirror) } },
            onOpenUrl = actions::openUrl,
            onOpenAbout = onOpenAbout,
        )
    }
}

/** 设置 › 开源许可与数据来源: identity, data sources and attribution, licences. */
@Composable
internal fun AboutPage(env: SettingsEnv, onBack: (() -> Unit)?) {
    SettingsPageScaffold(title = stringResource(R.string.pg_about_licenses_sources), onBack = onBack, showHeader = false) {
        aboutItems(env.settings.updateChannel, env.actions::openUrl)
    }
}
