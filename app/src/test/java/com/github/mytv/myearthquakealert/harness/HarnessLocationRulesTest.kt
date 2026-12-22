package com.github.mytv.myearthquakealert.harness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HarnessLocationRulesTest {

    @Test
    fun coordinatesAcceptNumbersAndNumericStringsWithinRange() {
        assertEquals(30.573, HarnessLocationRules.parseLatitude(30.573), 0.0)
        assertEquals(104.066, HarnessLocationRules.parseLongitude(" 104.066 "), 0.0)
        assertEquals(-90.0, HarnessLocationRules.parseLatitude(-90), 0.0)
        assertEquals(180.0, HarnessLocationRules.parseLongitude("180"), 0.0)
        assertEquals(0.0, HarnessLocationRules.parseLongitude(0), 0.0)
    }

    @Test
    fun coordinatesRejectMissingInvalidAndOutOfRangeValues() {
        listOf(null, "", "abc", Double.NaN, Double.POSITIVE_INFINITY, 90.1, -90.1).forEach { raw ->
            val result = runCatching { HarnessLocationRules.parseLatitude(raw) }
            assertTrue("latitude $raw should be rejected", result.isFailure)
        }
        listOf(null, "", "abc", Double.NaN, 180.1, -180.1).forEach { raw ->
            val result = runCatching { HarnessLocationRules.parseLongitude(raw) }
            assertTrue("longitude $raw should be rejected", result.isFailure)
        }
        val outOfRange = runCatching { HarnessLocationRules.parseLatitude(91) }.exceptionOrNull()
        assertEquals("纬度 latitude 超出范围：应在 -90 到 90 之间", outOfRange?.message)
    }

    @Test
    fun nameIsTrimmedBoundedAndSingleLine() {
        assertEquals("", HarnessLocationRules.parseName(null))
        assertEquals("成都", HarnessLocationRules.parseName("  成都  "))
        assertEquals("a".repeat(40), HarnessLocationRules.parseName("a".repeat(40)))
        assertTrue(runCatching { HarnessLocationRules.parseName("a".repeat(41)) }.isFailure)
        assertTrue(runCatching { HarnessLocationRules.parseName("成都\n高新") }.isFailure)
        assertTrue(runCatching { HarnessLocationRules.parseName(123) }.isFailure)
    }

    @Test
    fun coordinatesFormatWithoutTrailingZerosOrScientificNotation() {
        assertEquals("30.573, 104.066", HarnessLocationRules.formatCoordinates(30.573, 104.066))
        assertEquals("30, -104.5", HarnessLocationRules.formatCoordinates(30.0, -104.5))
        assertEquals("0, 0", HarnessLocationRules.formatCoordinates(0.0, -0.0))
    }

    @Test
    fun presetSearchOnlyMatchesBundledCities() {
        val chengdu = HarnessLocationRules.findPresets("成都")
        assertEquals("成都", chengdu.first().name)
        assertEquals(30.573, chengdu.first().latitude, 0.0)
        assertEquals("成都", HarnessLocationRules.findPresets("成都市").first().name)
        assertEquals("成都", HarnessLocationRules.findPresets("Chengdu").first().name)

        val sichuan = HarnessLocationRules.findPresets("四川", limit = 20)
        assertTrue(sichuan.isNotEmpty())
        assertTrue(sichuan.all { it.province == "四川" })
        assertEquals(1, HarnessLocationRules.findPresets("四川", limit = 1).size)

        val englishProvince = HarnessLocationRules.findPresets("sichuan", limit = 5)
        assertTrue(englishProvince.isNotEmpty())
        assertTrue(englishProvince.all { it.provinceEn == "Sichuan" })

        assertTrue(HarnessLocationRules.findPresets("不存在的城市").isEmpty())
        assertTrue(HarnessLocationRules.findPresets(" ").isEmpty())
    }

    @Test
    fun locationAgentsAndSkillAreWired() {
        val expectedTools = setOf(
            "location.get_config", "location.find_preset", "location.set_manual", "location.set_auto",
        )
        val companion = HarnessAgents.byId(HarnessAgents.COMPANION)!!
        val place = HarnessAgents.byId(HarnessAgents.PLACE)!!
        assertTrue(companion.toolNames.orEmpty().containsAll(expectedTools))
        assertTrue(place.toolNames.orEmpty().containsAll(expectedTools))
        assertTrue("manage-manual-location" in companion.skillIds)
        assertTrue("manage-manual-location" in place.skillIds)
        assertNotNull(HarnessAgents.skill("manage-manual-location"))
        assertTrue(companion.systemPrompt.contains("不存在任意城市名搜索或地理编码"))
        assertTrue(place.systemPrompt.contains("地点名称仅作为显示标签"))
    }
}
