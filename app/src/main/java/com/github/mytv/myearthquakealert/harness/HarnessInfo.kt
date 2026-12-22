package com.github.mytv.myearthquakealert.harness

import com.github.mytv.myearthquakealert.BuildConfig

object HarnessInfo {
    /** HTTP User-Agent contract: myHarness/<versionName>.<versionCode>(myEarthquakeAlert). */
    fun userAgent(): String =
        "myHarness/${BuildConfig.VERSION_NAME}.${BuildConfig.VERSION_CODE}(myEarthquakeAlert)"

    fun displayVersion(): String = "${BuildConfig.VERSION_NAME}.${BuildConfig.VERSION_CODE}"
}
