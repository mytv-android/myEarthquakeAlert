package com.github.mytv.myearthquakealert.ui.theme

import androidx.compose.ui.graphics.toArgb
import com.github.mytv.myearthquakealert.data.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {

    @Test
    fun systemThemeFollowsSystemNightMode() {
        assertFalse(isDarkFor(ThemeMode.SYSTEM, systemDark = false))
        assertTrue(isDarkFor(ThemeMode.SYSTEM, systemDark = true))
    }

    @Test
    fun explicitThemeOverridesSystemNightMode() {
        assertFalse(isDarkFor(ThemeMode.LIGHT, systemDark = true))
        assertTrue(isDarkFor(ThemeMode.DARK, systemDark = false))
    }

    @Test
    fun splashSurfaceMatchesLightScheme() {
        assertEquals(0xFFF7F9FB.toInt(), EeqLightColorScheme.surface.toArgb())
    }

    @Test
    fun splashSurfaceMatchesDarkScheme() {
        assertEquals(0xFF0F1419.toInt(), EeqDarkColorScheme.surface.toArgb())
    }
}
