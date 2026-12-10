package com.github.mytv.myearthquakealert.ui.map

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Datum the current basemap is drawn in.
 *
 * Everything the app stores is WGS-84 (device fixes, quake epicentres, city coordinates),
 * but Autonavi publishes its raster tiles in GCJ-02 ("火星坐标"): inside mainland China the
 * imagery is shifted several hundred metres from the WGS-84 position. Overlays therefore
 * have to receive the same shift before they are drawn, or the user's dot and the epicentre
 * land on the wrong street at street-level zoom.
 *
 * OSM tiles and the bundled offline outline are WGS-84, so nothing is moved there.
 */
enum class MapDatum {
    WGS84,
    GCJ02;

    fun toDisplay(latitude: Double, longitude: Double): Pair<Double, Double> =
        if (this == GCJ02) Gcj02.toGcj02(latitude, longitude) else latitude to longitude
}

/** The standard GCJ-02 transform, applied only inside the area it covers. */
internal object Gcj02 {
    private const val A = 6378245.0
    private const val EE = 0.00669342162296594323
    private const val PI = Math.PI

    fun toGcj02(latitude: Double, longitude: Double): Pair<Double, Double> {
        if (outsideChina(latitude, longitude)) return latitude to longitude
        val dLat = transformLat(longitude - 105.0, latitude - 35.0)
        val dLon = transformLon(longitude - 105.0, latitude - 35.0)
        val radLat = latitude / 180.0 * PI
        val sinLat = sin(radLat)
        val magic = 1 - EE * sinLat * sinLat
        val sqrtMagic = sqrt(magic)
        val latOffset = dLat * 180.0 / (A * (1 - EE) / (magic * sqrtMagic) * PI)
        val lonOffset = dLon * 180.0 / (A / sqrtMagic * cos(radLat) * PI)
        return latitude + latOffset to longitude + lonOffset
    }

    private fun outsideChina(latitude: Double, longitude: Double): Boolean =
        longitude < 72.004 || longitude > 137.8347 || latitude < 0.8293 || latitude > 55.8271

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }
}
