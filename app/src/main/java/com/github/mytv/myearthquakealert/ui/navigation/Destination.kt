package com.github.mytv.myearthquakealert.ui.navigation

/**
 * The routable destinations. Navigation lists only [primary] (概览 / 地震 / 设置), identical
 * on every device; [DIAGNOSTICS] opens as a sub-page with a back arrow. Only the navigation
 * component that hosts them changes.
 */
enum class Destination(val route: String) {
    OVERVIEW("overview"),
    QUAKES("quakes"),
    DIAGNOSTICS("diagnostics"),
    SETTINGS("settings");

    companion object {
        /** Intent extra on MainActivity selecting the start destination (e.g. from the 诊断 notification action). */
        const val EXTRA = "com.github.mytv.myearthquakealert.DESTINATION"

        /** Optional settings sub-page with [EXTRA] = settings, e.g. "update" from 发现新版本. */
        const val EXTRA_PAGE = "com.github.mytv.myearthquakealert.SETTINGS_PAGE"

        fun fromRoute(route: String?): Destination? = entries.firstOrNull { it.route == route }

        /**
         * What the bottom bar / rail / TV tabs list (redesign: navigation holds destinations
         * only, 4 → 3). [DIAGNOSTICS] stays routable — health row, 设置 › 工具 and the 诊断
         * notification action open it as a sub-page with a back arrow.
         */
        val primary: List<Destination> = listOf(OVERVIEW, QUAKES, SETTINGS)
    }
}
