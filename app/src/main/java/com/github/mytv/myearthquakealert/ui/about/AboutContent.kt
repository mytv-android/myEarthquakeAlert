package com.github.mytv.myearthquakealert.ui.about

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.UpdateChannel
import com.github.mytv.myearthquakealert.data.repository.UpdateRepository
import com.github.mytv.myearthquakealert.ui.settings.components.RowActionIcon
import com.github.mytv.myearthquakealert.ui.settings.components.RowIcon
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsRow

const val LICENSE_URL = "https://github.com/mytv-android/myEarthquakeAlert/blob/main/LICENSE"
const val SOURCE_URL = "https://github.com/mytv-android/myEarthquakeAlert"

private data class LinkRow(val title: String, val subtitle: String, val url: String?, val thanks: Boolean = false)

/**
 * 开源许可与数据来源 (redesign VIEWS.about): identity with the app description, 数据来源,
 * 开源协议 and 致谢. A row with a link carries the coloured open-in-new icon.
 */
fun LazyListScope.aboutItems(channel: UpdateChannel, onOpenUrl: (String) -> Unit, showIdentity: Boolean = true) {
    if (showIdentity) {
        item(key = "about-id") { AppIdentity(channel, description = stringResource(R.string.app_description)) }
    }
    item(key = "about-sources") {
        LinkGroup(
            heading = stringResource(R.string.data_sources),
            rows = listOf(
                LinkRow(stringResource(R.string.data_source_eew), stringResource(R.string.pg_about_eew_value), "https://wolfx.jp/apidoc"),
                LinkRow(stringResource(R.string.rs_about_cwa), stringResource(R.string.pg_source_cwa), "https://www.cwa.gov.tw/"),
                LinkRow(stringResource(R.string.pg_about_catalog), stringResource(R.string.pg_about_catalog_value), "https://news.ceic.ac.cn/"),
                LinkRow(stringResource(R.string.data_source_map), stringResource(R.string.pg_about_map_value), "https://www.openstreetmap.org/copyright"),
                LinkRow(stringResource(R.string.data_source_algorithm), stringResource(R.string.pg_about_algorithm_value), "https://github.com/Lipomoea/kanameishi"),
            ),
            onOpenUrl = onOpenUrl,
        )
    }
    item(key = "about-license") {
        LinkGroup(
            heading = stringResource(R.string.license),
            rows = listOf(
                LinkRow(stringResource(R.string.pg_about_app_license), "Apache License 2.0", LICENSE_URL),
                LinkRow(stringResource(R.string.pg_about_source_code), "github.com/mytv-android/myEarthquakeAlert", SOURCE_URL),
                LinkRow(stringResource(R.string.pg_about_libraries), stringResource(R.string.pg_about_libraries_value), null),
                LinkRow(stringResource(R.string.pg_about_changelog), stringResource(R.string.pg_about_changelog_value), UpdateRepository.RELEASES_URL),
            ),
            onOpenUrl = onOpenUrl,
        )
    }
    item(key = "about-thanks") {
        LinkGroup(
            heading = stringResource(R.string.acknowledgments),
            rows = listOf(
                LinkRow(stringResource(R.string.acknowledgment_wolfx), stringResource(R.string.pg_about_thanks_wolfx), "https://wolfx.jp/", thanks = true),
                LinkRow(stringResource(R.string.acknowledgment_kanameishi), stringResource(R.string.pg_about_thanks_kanameishi), "https://github.com/Lipomoea/kanameishi", thanks = true),
                LinkRow(stringResource(R.string.acknowledgment_osm), stringResource(R.string.pg_about_thanks_osm), "https://www.openstreetmap.org/copyright", thanks = true),
                LinkRow(stringResource(R.string.acknowledgment_developers), stringResource(R.string.pg_about_thanks_devs), null, thanks = true),
            ),
            onOpenUrl = onOpenUrl,
        )
    }
}

@Composable
private fun LinkGroup(heading: String, rows: List<LinkRow>, onOpenUrl: (String) -> Unit) {
    SettingsGroup(heading) {
        rows.forEach { link ->
            row {
                SettingsRow(
                    title = link.title,
                    subtitle = link.subtitle,
                    onClick = link.url?.let { url -> { onOpenUrl(url) } },
                    leading = if (link.thanks) ({ RowIcon(Icons.Filled.Favorite) }) else null,
                    trailing = if (link.url != null) ({ RowActionIcon(Icons.AutoMirrored.Filled.OpenInNew) }) else null,
                )
            }
        }
    }
}
