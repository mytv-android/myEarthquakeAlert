package com.github.mytv.myearthquakealert.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChinaDatumTest {

    @Test
    fun knownWgs84PointsLandOnTheirGcj02Counterparts() {
        // Golden vectors from the eviltransform reference implementation.
        assertPoint(31.1774276, 121.5272106, 31.17530398364597, 121.531541859215) // Shanghai
        assertPoint(22.543847, 113.912316, 22.540796131694766, 113.9171764808363) // Shenzhen
        assertPoint(39.911954, 116.377817, 39.91334545536069, 116.38404722455657) // Beijing
    }

    @Test
    fun placesOutsideChinaAreNotShifted() {
        val (lat, lon) = MapDatum.GCJ02.toDisplay(51.5074, -0.1278) // London
        assertEquals(51.5074, lat, 0.0)
        assertEquals(-0.1278, lon, 0.0)
    }

    @Test
    fun wgs84NeverMovesAPoint() {
        val (lat, lon) = MapDatum.WGS84.toDisplay(30.5728, 104.0668)
        assertEquals(30.5728, lat, 0.0)
        assertEquals(104.0668, lon, 0.0)
    }

    @Test
    fun theShiftInsideChinaIsTheExpectedFewHundredMetres() {
        val (lat, lon) = MapDatum.GCJ02.toDisplay(30.5728, 104.0668) // Chengdu
        val dLatKm = (lat - 30.5728) * 111.0
        val dLonKm = (lon - 104.0668) * 111.0 * Math.cos(Math.toRadians(30.5728))
        val distanceM = Math.hypot(dLatKm, dLonKm) * 1000.0
        assertTrue("shift was ${distanceM}m", distanceM in 200.0..800.0)
    }

    private fun assertPoint(wgsLat: Double, wgsLon: Double, gcjLat: Double, gcjLon: Double) {
        val (lat, lon) = MapDatum.GCJ02.toDisplay(wgsLat, wgsLon)
        assertEquals(gcjLat, lat, 1e-5)
        assertEquals(gcjLon, lon, 1e-5)
    }
}
