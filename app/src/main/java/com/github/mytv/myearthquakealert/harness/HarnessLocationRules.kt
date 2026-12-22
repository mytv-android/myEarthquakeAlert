package com.github.mytv.myearthquakealert.harness

import com.github.mytv.myearthquakealert.ui.map.ChinaCities
import com.github.mytv.myearthquakealert.ui.map.ChinaCity
import java.math.BigDecimal

internal object HarnessLocationRules {
    const val MAX_NAME_LENGTH = 40

    fun parseLatitude(raw: Any?): Double = parseCoordinate(raw, "纬度 latitude", 90.0)

    fun parseLongitude(raw: Any?): Double = parseCoordinate(raw, "经度 longitude", 180.0)

    private fun parseCoordinate(raw: Any?, label: String, limit: Double): Double {
        val value = when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()
            else -> null
        } ?: throw HarnessException("$label 必须是数字")
        if (value.isNaN() || value.isInfinite()) {
            throw HarnessException("$label 必须是有限数字")
        }
        if (value < -limit || value > limit) {
            throw HarnessException("$label 超出范围：应在 -${formatNumber(limit)} 到 ${formatNumber(limit)} 之间")
        }
        return value
    }

    fun parseName(raw: Any?): String {
        if (raw == null) return ""
        if (raw !is String) throw HarnessException("地点名称 name 必须是字符串")
        val trimmed = raw.trim()
        if (trimmed.length > MAX_NAME_LENGTH) {
            throw HarnessException("地点名称最多 $MAX_NAME_LENGTH 个字符（当前 ${trimmed.length} 个）")
        }
        if (trimmed.any { it.isISOControl() }) {
            throw HarnessException("地点名称不能包含换行或控制字符")
        }
        return trimmed
    }

    fun formatCoordinates(latitude: Double, longitude: Double): String =
        "${formatNumber(latitude)}, ${formatNumber(longitude)}"

    private fun formatNumber(value: Double): String {
        if (value == 0.0) return "0"
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    }

    /**
     * Searches only the app's bundled city presets (the same list the phone/TV manual
     * pickers use). This is not an online geocoder and never invents coordinates.
     */
    fun findPresets(
        query: String,
        limit: Int = 8,
        cities: List<ChinaCity> = ChinaCities.all,
    ): List<ChinaCity> {
        val raw = query.trim()
        if (raw.isEmpty() || limit <= 0) return emptyList()
        val variants = buildList {
            add(raw)
            if (raw.length > 1 && raw.endsWith("市")) add(raw.dropLast(1))
            if (raw.length > 1 && raw.endsWith("省")) add(raw.dropLast(1))
        }.filter { it.isNotBlank() }.distinct()
        fun matches(city: ChinaCity): Boolean = variants.any { value ->
            city.name.contains(value, ignoreCase = true) ||
                city.nameEn.contains(value, ignoreCase = true) ||
                city.province.contains(value, ignoreCase = true) ||
                city.provinceEn.contains(value, ignoreCase = true) ||
                city.displayName(false).contains(value, ignoreCase = true)
        }
        fun isExact(city: ChinaCity): Boolean = variants.any { value ->
            city.name.equals(value, ignoreCase = true) ||
                city.nameEn.equals(value, ignoreCase = true) ||
                city.displayName(false).equals(value, ignoreCase = true)
        }
        val matched = cities.filter(::matches)
        val exact = matched.filter(::isExact)
        val rest = matched.filterNot(::isExact).sortedBy { if (it.capital) 0 else 1 }
        return (exact + rest).take(limit)
    }
}
