package com.github.mytv.myearthquakealert.harness

import android.os.Build
import com.github.mytv.myearthquakealert.MyEarthQuakeAlertApp
import com.github.mytv.myearthquakealert.data.model.AlertSound
import com.github.mytv.myearthquakealert.data.model.EewEvent
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.data.model.ThemeMode
import com.github.mytv.myearthquakealert.data.model.UpdateChannel
import com.github.mytv.myearthquakealert.data.repository.SettingsRepository
import com.github.mytv.myearthquakealert.data.repository.UserSettings
import com.github.mytv.myearthquakealert.data.source.EewSource
import com.github.mytv.myearthquakealert.diagnostics.Diagnostics
import com.github.mytv.myearthquakealert.diagnostics.HealthLevel
import com.github.mytv.myearthquakealert.diagnostics.SelfTestRunner
import com.github.mytv.myearthquakealert.domain.AlertEvaluator
import com.github.mytv.myearthquakealert.domain.SeismicCalculator
import com.github.mytv.myearthquakealert.map.offline.OfflineMapStore
import com.github.mytv.myearthquakealert.map.offline.OfflineMaps
import com.github.mytv.myearthquakealert.service.AlertTier
import com.github.mytv.myearthquakealert.service.EewHistory
import com.github.mytv.myearthquakealert.service.EewMonitorService
import com.github.mytv.myearthquakealert.service.MonitorPhase
import com.github.mytv.myearthquakealert.service.MonitorStatus
import com.github.mytv.myearthquakealert.ui.map.ChinaCities
import com.github.mytv.myearthquakealert.ui.map.EewMapStyle
import com.github.mytv.myearthquakealert.ui.quakes.QuakeCatalog
import com.github.mytv.myearthquakealert.ui.quakes.QuakeUi
import com.github.mytv.myearthquakealert.ui.quakes.QuakesViewModel
import com.github.mytv.myearthquakealert.ui.quakes.UserPoint
import com.github.mytv.myearthquakealert.util.LogExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class HarnessToolResult(
    val content: String,
    val isError: Boolean = false,
    val summary: String? = null,
    val detail: String? = null,
    val undo: HarnessUndo? = null,
    val denied: Boolean = false,
)

/**
 * The real on-device tools available to myHarness. Everything returns JSON derived from the
 * app's actual repositories/StateFlows; there is no shell, file, arbitrary Intent or SQL
 * surface. Writes are limited to a whitelist and always pass through user confirmation in
 * the engine.
 */
class HarnessTools(
    private val app: MyEarthQuakeAlertApp,
    private val quakesState: () -> QuakesViewModel.UiState,
    private val navigate: (HarnessNavRequest) -> Unit,
    private val currentScreen: () -> String,
) {

    private val specs: List<SettingSpec> by lazy { buildSettingSpecs() }
    private val specByKey: Map<String, SettingSpec> by lazy { specs.associateBy { it.key } }

    val definitions: List<HarnessToolDefinition> = buildDefinitions()

    fun definition(name: String): HarnessToolDefinition? = definitions.firstOrNull { it.name == name }

    fun isWrite(name: String): Boolean = name == "settings.apply_patch" || name == "monitor.set_enabled" ||
        name == "location.set_manual" || name == "location.set_auto"

    fun riskOf(name: String): HarnessToolRisk = when (name) {
        "settings.apply_patch", "monitor.set_enabled", "location.set_manual", "location.set_auto" -> HarnessToolRisk.WRITE
        "diagnostics.run_checks" -> HarnessToolRisk.RUN
        else -> HarnessToolRisk.READ
    }

    private fun buildSettingSpecs(): List<SettingSpec> {
        val repo = app.settingsRepository
        return listOf(
            SettingSpec("actionMinIntensity", "提醒最低本地烈度", "int", min = 0.0, max = 12.0, read = { it.actionMinIntensity }, write = { _, v -> repo.updateActionMinIntensity(v as Int) }),
            SettingSpec("actionMinMagnitude", "提醒最低震级", "double", min = 0.0, max = 10.0, read = { it.actionMinMagnitude }, write = { _, v -> repo.updateActionMinMagnitude(v as Double) }),
            SettingSpec("intenseThreshold", "强预警阈值（本地烈度）", "int", min = 0.0, max = 12.0, read = { it.intenseThreshold }, write = { _, v -> repo.updateIntenseThreshold(v as Int) }),
            SettingSpec("ttsEnabled", "语音播报", "boolean", read = { it.ttsEnabled }, write = { _, v -> repo.updateTtsEnabled(v as Boolean) }),
            SettingSpec("alarmBypassDnd", "警报越过勿扰", "boolean", read = { it.alarmBypassDnd }, write = { _, v -> repo.updateAlarmBypassDnd(v as Boolean) }),
            SettingSpec("allowDismissWithBack", "允许返回键关闭警报", "boolean", read = { it.allowDismissWithBack }, write = { _, v -> repo.updateAllowDismissWithBack(v as Boolean) }),
            SettingSpec(
                "alertSound", "警报音", "enum",
                enumValues = AlertSound.entries.map { it.name },
                enumLabels = mapOf("PRESET" to "预置警报音", "SYSTEM" to "系统通知音"),
                read = { it.alertSound.name },
                write = { _, v -> repo.updateAlertSound(AlertSound.valueOf(v as String)) },
            ),
            SettingSpec(
                "themeMode", "主题", "enum",
                enumValues = ThemeMode.entries.map { it.name },
                enumLabels = mapOf("SYSTEM" to "跟随系统", "LIGHT" to "浅色", "DARK" to "深色"),
                read = { it.themeMode.name },
                write = { _, v -> repo.updateThemeMode(ThemeMode.valueOf(v as String)) },
            ),
            SettingSpec("touchFeedbackEnabled", "触感反馈", "boolean", read = { it.touchFeedbackEnabled }, write = { _, v -> repo.updateTouchFeedbackEnabled(v as Boolean) }),
            SettingSpec("bootStart", "开机自动启动监测", "boolean", read = { it.bootStart }, write = { _, v -> repo.updateBootStart(v as Boolean) }),
            SettingSpec("spanHinge", "跨折叠屏铰链显示", "boolean", read = { it.spanHinge }, write = { _, v -> repo.updateSpanHinge(v as Boolean) }),
            SettingSpec("tabletopSplit", "桌面模式分屏", "boolean", read = { it.tabletopSplit }, write = { _, v -> repo.updateTabletopSplit(v as Boolean) }),
            SettingSpec("singleScreen", "折叠屏仅用单屏", "boolean", read = { it.singleScreen }, write = { _, v -> repo.updateSingleScreen(v as Boolean) }),
            SettingSpec(
                "mapStyle", "底图样式", "enum",
                enumValues = EewMapStyle.entries.map { it.name },
                enumLabels = mapOf("AMAP" to "高德标准", "AMAP_SAT" to "高德卫星", "OSM" to "OpenStreetMap"),
                read = { it.mapStyle.name },
                write = { _, v -> repo.updateMapStyle(EewMapStyle.fromName(v as String)) },
            ),
            SettingSpec("updateAutoCheck", "自动检查更新", "boolean", read = { it.updateAutoCheck }, write = { _, v -> repo.updateUpdateAutoCheck(v as Boolean) }),
            SettingSpec(
                "updateChannel", "更新渠道", "enum",
                enumValues = UpdateChannel.entries.map { it.name },
                enumLabels = mapOf("STABLE" to "稳定版", "PREVIEW" to "预览版"),
                read = { it.updateChannel.name },
                write = { _, v -> repo.updateUpdateChannel(UpdateChannel.valueOf(v as String)) },
            ),
            SettingSpec("updateWifiOnly", "仅 Wi-Fi 下载更新", "boolean", read = { it.updateWifiOnly }, write = { _, v -> repo.updateUpdateWifiOnly(v as Boolean) }),
        )
    }

    // ---------------------------------------------------------------- approval previews

    suspend fun previewApproval(call: LlmToolCall): HarnessApproval {
        val root = parseArgs(call.argumentsJson)
        return when (call.name) {
            "settings.apply_patch" -> previewSettingsPatch(root)
            "monitor.set_enabled" -> previewMonitorSwitch(root)
            "location.set_manual" -> previewManualLocation(root)
            "location.set_auto" -> previewAutoLocation(root)
            else -> HarnessApproval(title = "确认执行 ${call.name}", description = "myHarness 请求执行这个操作。")
        }
    }

    private suspend fun previewSettingsPatch(root: JSONObject): HarnessApproval {
        val plan = planSettingsPatch(root)
        val reason = root.optTrim("reason")
        val description = if (reason.isNotBlank()) {
            "原因：$reason\n确认后会立即影响后续预警与界面，可在修改完成后撤销本次修改。"
        } else {
            "myHarness 请求修改以下设置。确认后立即生效，可在结果中撤销本次修改。"
        }
        return HarnessApproval(
            title = "确认修改设置",
            description = description,
            lines = plan.changes.map {
                HarnessApprovalLine(
                    label = it.spec.label,
                    oldValue = formatSettingValue(it.spec, it.oldTyped),
                    newValue = formatSettingValue(it.spec, it.newTyped),
                )
            },
            risk = HarnessToolRisk.WRITE,
        )
    }

    private suspend fun previewMonitorSwitch(root: JSONObject): HarnessApproval {
        val enabled = parseBool(root.opt("enabled"), "enabled")
        val settings = currentSettings()
        val monitor = MonitorStatus.state.value
        val oldText = "${if (settings.serviceEnabled) "开启" else "关闭"}（当前：${monitor.phase.name}）"
        val newText = if (enabled) "开启后台监测" else "关闭后台监测"
        val reason = root.optTrim("reason")
        val impact = if (enabled) {
            "开启后会启动前台监测服务并立即接收预警；若缺少通知/悬浮窗等权限，系统会显示为受限并给出处理入口。"
        } else {
            "关闭后将停止实时监测与预警；应用内地震目录仍可手动刷新查询。"
        }
        return HarnessApproval(
            title = if (enabled) "确认开启后台监测" else "确认关闭后台监测",
            description = (if (reason.isNotBlank()) "原因：$reason\n" else "") + impact,
            lines = listOf(HarnessApprovalLine("后台监测", oldText, newText)),
            risk = HarnessToolRisk.WRITE,
        )
    }

    private suspend fun previewManualLocation(root: JSONObject): HarnessApproval {
        val plan = planManualLocation(root)
        val old = plan.settings
        val reason = root.optTrim("reason")
        val oldMode = if (old.locationMode == LocationMode.MANUAL) "手动指定" else "自动定位"
        val oldLat = old.manualLatitude
        val oldLon = old.manualLongitude
        val oldHasCoords = old.locationMode == LocationMode.MANUAL && oldLat != null && oldLon != null
        val oldName = if (oldHasCoords) old.manualLocationName.ifBlank { "未命名" } else "未设置"
        val oldCoords = if (oldHasCoords) {
            HarnessLocationRules.formatCoordinates(oldLat!!, oldLon!!)
        } else {
            "未设置"
        }
        val description = buildString {
            if (reason.isNotBlank()) appendLine("原因：$reason")
            append(
                "确认后位置来源切换为「手动指定」，并立即用于地震距离、本地烈度估算与后续预警判断。" +
                    "地点名称仅作为显示标签，应用不会按城市名搜索或解析坐标；可在修改后撤销本次修改。",
            )
        }
        return HarnessApproval(
            title = "确认设置手动位置",
            description = description,
            lines = listOf(
                HarnessApprovalLine("位置来源", oldMode, "手动指定"),
                HarnessApprovalLine("地点名称", oldName, plan.name.ifBlank { "未命名" }),
                HarnessApprovalLine(
                    "坐标（纬度, 经度）",
                    oldCoords,
                    HarnessLocationRules.formatCoordinates(plan.latitude, plan.longitude),
                ),
            ),
            risk = HarnessToolRisk.WRITE,
        )
    }

    private suspend fun previewAutoLocation(root: JSONObject): HarnessApproval {
        val settings = currentSettings()
        if (settings.locationMode == LocationMode.AUTO) {
            throw HarnessException("当前位置来源已经是自动定位，无需修改")
        }
        val reason = root.optTrim("reason")
        val lat = settings.manualLatitude
        val lon = settings.manualLongitude
        val oldDetail = if (lat != null && lon != null) {
            "手动指定 · ${settings.manualLocationName.ifBlank { "未命名" }}（${HarnessLocationRules.formatCoordinates(lat, lon)}）"
        } else {
            "手动指定（未设置坐标）"
        }
        val description = buildString {
            if (reason.isNotBlank()) appendLine("原因：$reason")
            append(
                "确认后位置来源切换为「自动定位」，应用将恢复使用设备定位（GPS/网络，失败时可能回退 IP）。" +
                    "已保存的手动位置会保留，方便以后切回手动指定；可在修改后撤销本次操作。",
            )
        }
        return HarnessApproval(
            title = "确认切换为自动定位",
            description = description,
            lines = listOf(HarnessApprovalLine("位置来源", oldDetail, "自动定位")),
            risk = HarnessToolRisk.WRITE,
        )
    }

    private data class ManualLocationPlan(
        val settings: UserSettings,
        val latitude: Double,
        val longitude: Double,
        val name: String,
    )

    private suspend fun planManualLocation(root: JSONObject): ManualLocationPlan {
        val settings = currentSettings()
        val latRaw = if (!root.has("latitude") || root.isNull("latitude")) null else root.opt("latitude")
        val lonRaw = if (!root.has("longitude") || root.isNull("longitude")) null else root.opt("longitude")
        val latitude = HarnessLocationRules.parseLatitude(latRaw)
        val longitude = HarnessLocationRules.parseLongitude(lonRaw)
        val name = HarnessLocationRules.parseName(if (!root.has("name") || root.isNull("name")) null else root.opt("name"))
        if (settings.locationMode == LocationMode.MANUAL &&
            settings.manualLatitude == latitude &&
            settings.manualLongitude == longitude &&
            settings.manualLocationName == name
        ) {
            throw HarnessException("手动位置与当前相同，无需修改")
        }
        return ManualLocationPlan(settings, latitude, longitude, name)
    }

    private fun locationSnapshot(settings: UserSettings): HarnessManualLocationSnapshot =
        HarnessManualLocationSnapshot(
            locationMode = settings.locationMode.name,
            latitude = settings.manualLatitude,
            longitude = settings.manualLongitude,
            name = settings.manualLocationName,
        )

    // ---------------------------------------------------------------- execution

    suspend fun execute(call: LlmToolCall): HarnessToolResult {
        val root = parseArgs(call.argumentsJson)
        return when (call.name) {
            "app.get_context" -> getContext()
            "app.open_page" -> openPage(root)
            "monitor.get_status" -> monitorStatus()
            "diagnostics.get_metrics" -> diagnosticsMetrics()
            "diagnostics.run_checks" -> runChecks()
            "diagnostics.query_events" -> queryEvents(root)
            "diagnostics.read_app_log" -> readAppLog(root)
            "settings.query" -> querySettings(root)
            "settings.apply_patch" -> applySettingsPatch(root)
            "monitor.set_enabled" -> setMonitorEnabled(root)
            "quake_history.query" -> queryQuakeHistory(root)
            "quakes.search" -> searchQuakes(root)
            "quakes.get" -> getQuake(root)
            "location.resolve" -> resolveLocation()
            "location.get_config" -> locationConfig()
            "location.find_preset" -> findLocationPreset(root)
            "location.set_manual" -> setManualLocation(root)
            "location.set_auto" -> setAutoLocation(root)
            "updates.check" -> checkUpdates()
            "impact.explain" -> explainImpact(root)
            "alert_policy.simulate" -> simulatePolicy(root)
            "sources.compare" -> compareSources()
            "offline_map.get_status" -> offlineMapStatus()
            "skill.load" -> loadSkill(root)
            "agent.ask" -> throw HarnessException("agent.ask 由协作引擎处理")
            else -> throw HarnessException("未知工具：${call.name}")
        }
    }

    suspend fun undo(changes: List<SettingsChange>): HarnessToolResult {
        val settings = currentSettings()
        val applied = JSONArray()
        val planned = changes.mapNotNull { change ->
            val spec = specByKey[change.key] ?: throw HarnessException("撤销失败：未知设置键 ${change.key}")
            val current = spec.read(settings)
            val currentText = canonicalValue(current)
            val expectedNew = spec.enumValues?.firstOrNull { it.equals(change.newValue, ignoreCase = true) } ?: change.newValue
            if (currentText != expectedNew && formatSettingValue(spec, current) != change.newValue) {
                throw HarnessException("撤销失败：${spec.label} 当前值已变化（现为 ${formatSettingValue(spec, current)}），未做任何修改")
            }
            val oldTyped = parseValue(spec, change.oldValue)
            Triple(spec, current, oldTyped)
        }
        planned.forEach { (spec, current, oldTyped) ->
            spec.write(settings, oldTyped)
            applied.put(
                JSONObject()
                    .put("key", spec.key)
                    .put("label", spec.label)
                    .put("from", formatSettingValue(spec, current))
                    .put("to", formatSettingValue(spec, oldTyped)),
            )
        }
        val result = JSONObject()
            .put("undone", applied)
            .put("revision", revisionOf(currentSettings()))
            .put("note", "已恢复上一次由 myHarness 修改的设置。")
        return HarnessToolResult(
            content = result.toString(),
            summary = "已撤销 ${applied.length()} 项设置修改",
            detail = result.toString(2),
        )
    }

    suspend fun undo(undo: HarnessUndo): HarnessToolResult {
        val snapshot = undo.previousLocation
        if (snapshot != null && undo.toolName.startsWith("location.")) {
            return undoLocation(snapshot)
        }
        return undo(undo.changes)
    }

    private suspend fun undoLocation(snapshot: HarnessManualLocationSnapshot): HarnessToolResult {
        val mode = LocationMode.entries.firstOrNull { it.name == snapshot.locationMode } ?: LocationMode.AUTO
        app.settingsRepository.restoreManualLocation(mode, snapshot.latitude, snapshot.longitude, snapshot.name)
        val after = currentSettings()
        val lat = after.manualLatitude
        val lon = after.manualLongitude
        val hasCoords = lat != null && lon != null
        val data = JSONObject()
            .put(
                "undone",
                JSONObject()
                    .put("location_mode", after.locationMode.name)
                    .put("has_manual_location", after.hasManualLocation)
                    .put("manual_name", if (after.manualLocationName.isNotBlank()) coarseName(after.manualLocationName) else JSONObject.NULL)
                    .put(
                        "manual_coarse_coordinates",
                        if (hasCoords) String.format(Locale.US, "%.1f, %.1f", lat, lon) else JSONObject.NULL,
                    ),
            )
            .put("revision", revisionOf(after))
            .put("note", "已恢复上一次由 myHarness 修改的位置设置。")
        val restoredDisplay = if (after.manualLocationName.isNotBlank()) {
            coarseName(after.manualLocationName)
        } else {
            "未命名"
        }
        val summary = when {
            after.locationMode == LocationMode.MANUAL && after.hasManualLocation ->
                "已撤销位置修改，恢复手动位置：$restoredDisplay"
            after.locationMode == LocationMode.MANUAL -> "已撤销位置修改，恢复为手动指定（未设置坐标）"
            else -> "已撤销位置修改，恢复自动定位"
        }
        return HarnessToolResult(
            content = data.toString(),
            summary = summary,
            detail = data.toString(2),
        )
    }

    private suspend fun getContext(): HarnessToolResult {
        val settings = currentSettings()
        val monitor = MonitorStatus.state.value
        val user = userPoint()
        val data = JSONObject()
        data.put("app", JSONObject()
            .put("name", "地震速报 / Earthquake Alert")
            .put("package", app.packageName)
            .put("version", HarnessInfo.displayVersion())
            .put("android_sdk", Build.VERSION.SDK_INT))
        data.put("current_screen", currentScreen())
        data.put("capabilities", JSONArray()
            .put("地震目录：中国地震台网自动测定/正式测定")
            .put("实时预警：后台监测服务、通知/悬浮卡/全屏预警")
            .put("本机预警记录：近 7 天、最多 200 条")
            .put("诊断与端到端自检")
            .put("设置：阈值、声音、播报、勿扰、主题、地图、布局、更新")
            .put("地图：底图样式、离线瓦片缓存")
            .put("位置：手动经纬度与自动定位；支持内置城市预设查询，不支持按城市名搜索或地理编码"))
        data.put("monitor", JSONObject()
            .put("phase", monitor.phase.name)
            .put("is_active", monitor.isActive)
            .put("connected_sources", monitor.connectedCount)
            .put("configured_sources", settings.enabledSources.size)
            .put("missing_requirements", JSONArray(monitor.missing.map { it.name })))
        data.put("thresholds", JSONObject()
            .put("actionMinIntensity", settings.actionMinIntensity)
            .put("actionMinMagnitude", settings.actionMinMagnitude)
            .put("intenseThreshold", settings.intenseThreshold))
        data.put("enabled_sources", JSONArray(settings.enabledSources.map { it.label }))
        data.put("service_enabled", settings.serviceEnabled)
        data.put("map_style", settings.mapStyle.name)
        data.put("update_channel", settings.updateChannel.name)
        data.put("user_location", user?.let { coarseLocationJson(it) } ?: JSONObject.NULL)
        val manualLat = settings.manualLatitude
        val manualLon = settings.manualLongitude
        data.put("location", JSONObject()
            .put("mode", settings.locationMode.name)
            .put("has_manual_location", settings.hasManualLocation)
            .put("manual_name", if (settings.manualLocationName.isNotBlank()) coarseName(settings.manualLocationName) else JSONObject.NULL)
            .put("manual_coarse_coordinates", if (manualLat != null && manualLon != null) String.format(Locale.US, "%.1f, %.1f", manualLat, manualLon) else JSONObject.NULL)
            .put("city_name_search_supported", false)
            .put("geocoding_supported", false))
        return HarnessToolResult(
            content = data.toString(),
            summary = "已读取应用上下文（${monitor.phase.name}，${currentScreen()}）",
            detail = data.toString(2),
        )
    }

    private fun openPage(root: JSONObject): HarnessToolResult {
        val route = root.optTrim("route").lowercase()
        val allowed = setOf("overview", "quakes", "settings", "diagnostics")
        if (route !in allowed) {
            throw HarnessException("不支持的页面：$route（可用：overview / quakes / settings / diagnostics）")
        }
        val rawPage = root.optTrim("page").lowercase()
        val pageAliases = mapOf("alerts" to "thresholds", "map" to "mapset", "update" to "update")
        val page = pageAliases[rawPage] ?: rawPage.takeIf { it.isNotBlank() }
        val allowedPages = setOf("monitor", "boot", "sources", "thresholds", "sound", "mapset", "layout", "location", "update", "about")
        if (route == "settings" && page != null && page !in allowedPages) {
            throw HarnessException("不支持的设置页：$page")
        }
        navigate(HarnessNavRequest(route = route, page = if (route == "settings") page else null))
        val data = JSONObject()
            .put("requested_route", route)
            .put("requested_page", page ?: JSONObject.NULL)
            .put("note", "导航请求已交给应用壳层；myHarness 窗口会在跳转时关闭。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "打开 ${route}${page?.let { " › $it" } ?: ""}",
            detail = data.toString(2),
        )
    }

    private fun monitorStatus(): HarnessToolResult {
        val state = MonitorStatus.state.value
        val now = System.currentTimeMillis()
        val data = JSONObject()
            .put("phase", state.phase.name)
            .put("is_active", state.isActive)
            .put("phase_since", epochIso(state.phaseSince))
            .put("running_since", state.runningSince?.let(::epochIso) ?: JSONObject.NULL)
            .put("paused", state.phase == MonitorPhase.PAUSED)
            .put("pause_until", if (state.pauseUntil > 0) epochIso(state.pauseUntil) else JSONObject.NULL)
            .put("connected_sources", state.connectedCount)
            .put("configured_sources", state.sources.size)
            .put("start_origin", state.startOrigin?.name ?: JSONObject.NULL)
            .put("missing_requirements", JSONArray(state.missing.map { it.name }))
        state.latestReport?.let { data.put("latest_report", reportJson(it)) }
        val sources = JSONArray()
        state.sources.forEach { health ->
            val item = JSONObject()
                .put("source", health.source.name)
                .put("label", health.source.label)
                .put("link", health.link.name)
                .put("last_frame_age_sec", health.lastFrameAt?.let { ((now - it).coerceAtLeast(0L) / 1000.0) } ?: JSONObject.NULL)
                .put("last_report_at", health.lastReportAt?.let(::epochIso) ?: JSONObject.NULL)
                .put("last_latency_ms", health.lastLatencyMs ?: JSONObject.NULL)
                .put("reconnect_attempt", health.reconnectAttempt)
                .put("next_retry_at", health.nextRetryAt?.let(::epochIso) ?: JSONObject.NULL)
                .put("consecutive_failures", health.consecutiveFailures)
            health.lastReport?.let { item.put("last_report", reportJson(it)) }
            sources.put(item)
        }
        data.put("sources", sources)
        data.put("note", "以上是进程内当前监测状态；服务未运行时 sources 为空。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "${state.phase.name} · ${state.connectedCount}/${state.sources.size} 源已连接" +
                if (state.missing.isNotEmpty()) " · 缺少 ${state.missing.size} 项条件" else "",
            detail = data.toString(2),
        )
    }

    private fun diagnosticsMetrics(): HarnessToolResult {
        val m = Diagnostics.metrics.value
        val data = JSONObject()
            .put("availability24h", m.availability24h ?: JSONObject.NULL)
            .put("reconnects24h", m.reconnects24h)
            .put("longestOutageMs", m.longestOutageMs)
            .put("heartbeatAgeMs", m.heartbeatAgeMs ?: JSONObject.NULL)
            .put("latencyP50Ms", m.latencyP50Ms ?: JSONObject.NULL)
            .put("latencyP95Ms", m.latencyP95Ms ?: JSONObject.NULL)
            .put("reportsToday", m.reportsToday)
            .put("clockOffsetMs", m.clockOffsetMs ?: JSONObject.NULL)
            .put("clockCheckedAt", m.clockCheckedAt?.let(::epochIso) ?: JSONObject.NULL)
            .put("locationSource", m.locationSource ?: JSONObject.NULL)
            .put("locationAccuracyM", m.locationAccuracyM ?: JSONObject.NULL)
            .put("locationAgeMs", m.locationAgeMs ?: JSONObject.NULL)
            .put("batteryOptimizationExempt", m.batteryOptimizationExempt ?: JSONObject.NULL)
            .put("standbyBucket", m.standbyBucket ?: JSONObject.NULL)
            .put("dataSaverOn", m.dataSaverOn ?: JSONObject.NULL)
            .put("watchdogLastRunAt", m.watchdogLastRunAt?.let(::epochIso) ?: JSONObject.NULL)
            .put("watchdogNextRunAt", m.watchdogNextRunAt?.let(::epochIso) ?: JSONObject.NULL)
            .put("bootStartDelaySec", m.bootStartDelaySec ?: JSONObject.NULL)
            .put("pipelineParseMs", m.pipelineParseMs ?: JSONObject.NULL)
            .put("pipelineEvaluateMs", m.pipelineEvaluateMs ?: JSONObject.NULL)
            .put("endToEndMs", m.endToEndMs ?: JSONObject.NULL)
            .put("heartbeatSamplesSec", JSONArray(m.heartbeatSamplesSec))
        return HarnessToolResult(
            content = data.toString(),
            summary = "24h 可用性 ${m.availability24h?.let { "${(it * 100).roundToInt()}%" } ?: "暂无"} · 重连 ${m.reconnects24h} 次",
            detail = data.toString(2),
        )
    }

    private suspend fun runChecks(): HarnessToolResult {
        val settings = currentSettings()
        val phase = MonitorStatus.state.value.phase
        val running = phase != MonitorPhase.OFF && phase != MonitorPhase.PAUSED
        val run = SelfTestRunner(app.applicationContext, app).run(settings, running)
        val steps = JSONArray()
        var pass = 0
        var warn = 0
        var fail = 0
        run.steps.forEach { step ->
            when (step.status.name) {
                "PASS" -> pass++
                "WARN" -> warn++
                "FAIL" -> fail++
            }
            steps.put(
                JSONObject()
                    .put("step", step.step.name)
                    .put("status", step.status.name)
                    .put("detail", step.detail)
                    .put("fix_action", step.fix?.name ?: JSONObject.NULL),
            )
        }
        val data = JSONObject()
            .put("started_at", epochIso(run.startedAt))
            .put("finished_at", run.finishedAt?.let(::epochIso) ?: JSONObject.NULL)
            .put("summary", JSONObject().put("pass", pass).put("warn", warn).put("fail", fail))
            .put("steps", steps)
            .put("note", "端到端自检是静默的，不会发出声音或真实警报；结果也会显示在设置 › 诊断中。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "自检完成：通过 $pass，警告 $warn，失败 $fail",
            detail = data.toString(2),
        )
    }

    private fun queryEvents(root: JSONObject): HarnessToolResult {
        val level = root.optTrim("level").uppercase()
        if (level.isNotBlank() && HealthLevel.entries.none { it.name == level }) {
            throw HarnessException("未知日志级别：$level")
        }
        val tag = root.optTrim("tag")
        val query = root.optTrim("query")
        val limit = optInt(root, "limit", 30).coerceIn(1, 100)
        val all = Diagnostics.log.value
        val matched = all.filter { e ->
            (level.isBlank() || e.level.name == level) &&
                (tag.isBlank() || e.tag.contains(tag, ignoreCase = true)) &&
                (query.isBlank() || e.message.contains(query, ignoreCase = true) || e.tag.contains(query, ignoreCase = true))
        }.sortedByDescending { it.time }.take(limit)
        val events = JSONArray()
        matched.forEach { e ->
            events.put(
                JSONObject()
                    .put("time", epochIso(e.time))
                    .put("level", e.level.name)
                    .put("tag", e.tag)
                    .put("message", redactSensitive(e.message)),
            )
        }
        val data = JSONObject()
            .put("total_in_store", all.size)
            .put("matched", matched.size)
            .put("events", events)
        return HarnessToolResult(
            content = data.toString(),
            summary = "匹配 ${matched.size} 条日志" + if (tag.isNotBlank()) "（tag $tag）" else "",
            detail = data.toString(2),
        )
    }

    private suspend fun readAppLog(root: JSONObject): HarnessToolResult {
        val level = root.optTrim("level").uppercase()
        if (level.isNotBlank() && HealthLevel.entries.none { it.name == level }) {
            throw HarnessException("未知日志级别：$level")
        }
        val tag = root.optTrim("tag")
        val query = root.optTrim("query")
        val limit = optInt(root, "limit", 50).coerceIn(1, 200)
        val includeCrashes = if (!root.has("include_crashes") || root.isNull("include_crashes")) {
            false
        } else {
            parseBool(root.opt("include_crashes"), "include_crashes")
        }
        val crashLimit = optInt(root, "crash_limit", 1).coerceIn(1, 3)
        val all = Diagnostics.log.value
        val matched = all.filter { e ->
            (level.isBlank() || e.level.name == level) &&
                (tag.isBlank() || e.tag.contains(tag, ignoreCase = true)) &&
                (query.isBlank() || e.message.contains(query, ignoreCase = true) || e.tag.contains(query, ignoreCase = true))
        }.sortedByDescending { it.time }.take(limit).sortedBy { it.time }
        val events = JSONArray()
        matched.forEach { e ->
            events.put(
                JSONObject()
                    .put("time", epochIso(e.time))
                    .put("level", e.level.name)
                    .put("tag", e.tag)
                    .put("message", redactSensitive(e.message)),
            )
        }
        val allCrashFiles = withContext(Dispatchers.IO) { LogExporter.crashLogFiles(app, 20) }
        val crashes = JSONArray()
        if (includeCrashes) {
            withContext(Dispatchers.IO) {
                allCrashFiles.takeLast(crashLimit).reversed().forEach { file ->
                    val raw = runCatching { file.readText() }.getOrElse { "读取失败：${it.message ?: it.javaClass.simpleName}" }
                    val clipped = raw.take(CRASH_MAX_CHARS)
                    crashes.put(
                        JSONObject()
                            .put("file", file.name)
                            .put("modified", epochIso(file.lastModified()))
                            .put("size_bytes", file.length())
                            .put("truncated", raw.length > clipped.length)
                            .put("content", redactSensitive(clipped)),
                    )
                }
            }
        }
        val data = JSONObject()
            .put("source", "应用内诊断事件日志（Diagnostics，最近 ${all.size} 条）与崩溃日志（crash_logs）")
            .put("total_events", all.size)
            .put("matched_events", matched.size)
            .put("order", "oldest_first")
            .put("events", events)
            .put("crashes_available", allCrashFiles.size)
            .put("crashes_included", includeCrashes)
            .put("crashes", crashes)
            .put(
                "hint",
                if (allCrashFiles.isNotEmpty() && !includeCrashes) {
                    "检测到 ${allCrashFiles.size} 份崩溃日志；设置 include_crashes=true 可读取最新崩溃堆栈。"
                } else {
                    "事件日志和崩溃日志均来自应用自身存储，不需要系统日志权限。"
                },
            )
        val summary = buildString {
            append("应用日志：匹配 ${matched.size} 条事件")
            if (includeCrashes) append("，读取 ${crashes.length()} 份崩溃日志")
            else if (allCrashFiles.isNotEmpty()) append("（另有 ${allCrashFiles.size} 份崩溃日志可用）")
        }
        return HarnessToolResult(
            content = data.toString(),
            summary = summary,
            detail = data.toString(2),
        )
    }

    private suspend fun querySettings(root: JSONObject): HarnessToolResult {
        val settings = currentSettings()
        val keysArray = root.optJSONArray("keys")
        val requested = keysArray?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { k -> k.isNotBlank() } }
        }
        requested?.firstOrNull { it !in specByKey }?.let {
            throw HarnessException("未知设置键：$it。可用键：${specs.joinToString(", ") { s -> s.key }}")
        }
        val selected = if (requested.isNullOrEmpty()) specs else requested.mapNotNull { specByKey[it] }
        val settingsJson = JSONObject()
        selected.forEach { spec ->
            val value = spec.read(settings)
            val fields = JSONObject()
                .put("label", spec.label)
                .put("type", spec.type)
                .put("value", value)
            if (spec.type == "enum") {
                fields.put("enum_values", JSONArray(spec.enumValues.orEmpty()))
                fields.put("enum_labels", JSONObject(spec.enumLabels))
            }
            if (spec.min != null && spec.max != null) {
                fields.put("min", spec.min).put("max", spec.max)
            }
            settingsJson.put(spec.key, fields)
        }
        val data = JSONObject()
            .put("revision", revisionOf(settings))
            .put("settings", settingsJson)
            .put("note", "settings.apply_patch 的 value 可传布尔、数字或字符串；枚举请使用 enum_values 中的值。修改前请核对 revision。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "已读取 ${selected.size} 项设置（${revisionOf(settings)}）",
            detail = data.toString(2),
        )
    }

    private suspend fun applySettingsPatch(root: JSONObject): HarnessToolResult {
        val plan = planSettingsPatch(root)
        plan.changes.forEach { change -> change.spec.write(plan.settings, change.newTyped) }
        val after = currentSettings()
        val applied = JSONArray()
        plan.changes.forEach { change ->
            applied.put(
                JSONObject()
                    .put("key", change.spec.key)
                    .put("label", change.spec.label)
                    .put("old", formatSettingValue(change.spec, change.oldTyped))
                    .put("new", formatSettingValue(change.spec, change.newTyped)),
            )
        }
        val data = JSONObject()
            .put("applied", applied)
            .put("revision", revisionOf(after))
            .put("note", "设置已立即生效，影响后续预警与界面。可撤销最近一次修改。")
        val changeSummary = plan.changes.joinToString("；") {
            "${it.spec.label} ${formatSettingValue(it.spec, it.oldTyped)} → ${formatSettingValue(it.spec, it.newTyped)}"
        }
        return HarnessToolResult(
            content = data.toString(),
            summary = "已修改 ${plan.changes.size} 项：$changeSummary",
            detail = data.toString(2),
            undo = HarnessUndo(
                label = "撤销设置修改（${plan.changes.joinToString("、") { it.spec.label }}）",
                changes = plan.changes.map { it.change },
                toolName = "settings.apply_patch",
            ),
        )
    }

    private fun parseMonitorEnabled(root: JSONObject): Boolean =
        parseBool(root.opt("enabled"), "enabled")

    private suspend fun setMonitorEnabled(root: JSONObject): HarnessToolResult {
        val enabled = parseMonitorEnabled(root)
        val settings = currentSettings()
        if (enabled) {
            if (!settings.serviceEnabled) app.settingsRepository.updateServiceEnabled(true)
            if (MonitorStatus.state.value.phase == MonitorPhase.PAUSED) {
                EewMonitorService.resume(app)
            } else {
                EewMonitorService.start(app)
            }
        } else {
            if (settings.serviceEnabled) app.settingsRepository.updateServiceEnabled(false)
            EewMonitorService.stop(app)
        }
        val data = JSONObject()
            .put("requested_enabled", enabled)
            .put("previous_settings_service_enabled", settings.serviceEnabled)
            .put("phase_immediately_after", MonitorStatus.state.value.phase.name)
            .put("note", "服务切换是异步的；稍后用 monitor.get_status 查看最终 phase。开启时若缺少投递条件可能进入 LIMITED。")
        return HarnessToolResult(
            content = data.toString(),
            summary = if (enabled) "已请求开启后台监测" else "已请求关闭后台监测",
            detail = data.toString(2),
        )
    }

    private fun queryQuakeHistory(root: JSONObject): HarnessToolResult {
        val days = optInt(root, "days", 7).coerceIn(1, 7)
        val minLocal = optDoubleOrNull(root, "min_local_csis")
        val minMag = optDoubleOrNull(root, "min_magnitude")
        val tier = root.optTrim("tier").uppercase()
        if (tier.isNotBlank() && AlertTier.entries.none { it.name == tier }) {
            throw HarnessException("未知预警层级：$tier（RECORD / REMIND / STRONG）")
        }
        val region = root.optTrim("region")
        val limit = optInt(root, "limit", 20).coerceIn(1, 50)
        val now = System.currentTimeMillis()
        val cutoff = now - days * QuakeCatalog.DAY_MS
        val all = EewHistory.records.value
        val matched = all.filter { record ->
            record.updatedAt >= cutoff &&
                (minLocal == null || record.localCsis >= minLocal) &&
                (minMag == null || record.event.magnitude >= minMag) &&
                (tier.isBlank() || record.tier.name == tier) &&
                (region.isBlank() || record.event.hypocenter.contains(region, ignoreCase = true))
        }.take(limit)
        val records = JSONArray()
        matched.forEach { record ->
            val event = record.event
            records.put(
                JSONObject()
                    .put("event_id", event.eventId)
                    .put("source", event.source)
                    .put("hypocenter", event.hypocenter)
                    .put("magnitude", event.magnitude)
                    .put("depth_km", event.depth ?: JSONObject.NULL)
                    .put("latitude", event.latitude)
                    .put("longitude", event.longitude)
                    .put("origin_time", event.originTime)
                    .put("report_time", event.reportTime)
                    .put("report_num", event.reportNum)
                    .put("max_intensity", event.maxIntensity)
                    .put("is_final", event.isFinal)
                    .put("tier", record.tier.name)
                    .put("local_csis", record.localCsis)
                    .put("distance_km", record.distanceKm)
                    .put("first_received_at", epochIso(record.firstReceivedAt))
                    .put("updated_at", epochIso(record.updatedAt))
                    .put("reports", record.reports),
            )
        }
        val data = JSONObject()
            .put("window_days", days)
            .put("records_in_store", all.size)
            .put("matched", matched.size)
            .put("records", records)
            .put("note", "EewHistory 最多保留 200 条、7 天；模拟演练不记录。记录缺失不代表没有地震。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "近 $days 天匹配 ${matched.size} 条预警记录",
            detail = data.toString(2),
        )
    }

    private suspend fun fetchCatalog(user: UserPoint?): List<QuakeUi> {
        val infos = try {
            app.eewRepository.getEarthquakeHistory()
        } catch (e: Exception) {
            throw HarnessException("获取地震目录失败：${e.message ?: e.javaClass.simpleName}", e)
        }
        return infos.mapNotNull { QuakeCatalog.fromInfo(it, user) }
            .sortedByDescending { it.epochMillis ?: Long.MIN_VALUE }
    }

    private suspend fun searchQuakes(root: JSONObject): HarnessToolResult {
        val query = root.optTrim("query")
        val minMag = optDoubleOrNull(root, "min_magnitude")
        val days = optInt(root, "days", 10).coerceIn(1, 30)
        val limit = optInt(root, "limit", 8).coerceIn(1, 20)
        val user = userPoint()
        val now = System.currentTimeMillis()
        val cutoff = now - days * QuakeCatalog.DAY_MS
        val all = fetchCatalog(user)
        val matched = all.filter { q ->
            (q.epochMillis == null || q.epochMillis >= cutoff) &&
                (minMag == null || q.magnitude >= minMag) &&
                (query.isBlank() || q.location.contains(query, ignoreCase = true) || q.time.contains(query))
        }.take(limit)
        val arr = JSONArray()
        matched.forEach { arr.put(quakeJson(it, includeArrival = false)) }
        val data = JSONObject()
            .put("source", "中国地震台网目录")
            .put("query", query)
            .put("window_days", days)
            .put("catalog_size", all.size)
            .put("matched", matched.size)
            .put("user_location", user?.let { coarseLocationJson(it) } ?: JSONObject.NULL)
            .put("quakes", arr)
            .put("note", "本地烈度/距离是使用当前用户位置的公式估算，不是官方发布。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "找到 ${matched.size} 条地震" + if (query.isNotBlank()) "（$query）" else "",
            detail = data.toString(2),
        )
    }

    private suspend fun getQuake(root: JSONObject): HarnessToolResult {
        val key = root.optTrim("key")
        val query = root.optTrim("query")
        if (key.isBlank() && query.isBlank()) throw HarnessException("quakes.get 需要 key 或 query")
        val user = userPoint()
        var all = quakesState().all
        if (all.isEmpty()) all = fetchCatalog(user)
        val found = if (key.isNotBlank()) {
            all.firstOrNull { it.key == key }
        } else {
            all.firstOrNull { it.location.contains(query, ignoreCase = true) || it.time.contains(query) }
        } ?: throw HarnessException("未找到匹配的地震：${key.ifBlank { query }}")
        val obj = quakeJson(found, includeArrival = true)
        val data = JSONObject()
            .put("quake", obj)
            .put("user_location", user?.let { coarseLocationJson(it) } ?: JSONObject.NULL)
            .put("note", "波达时间是从发震时刻起的传播时间估算，不是实时倒计时；本地烈度为公式估算。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "${found.location} M${found.magnitude} · ${found.time}",
            detail = data.toString(2),
        )
    }

    private suspend fun resolveLocation(): HarnessToolResult {
        val settings = currentSettings()
        val user = userPoint()
        val data = JSONObject()
            .put("location_mode", settings.locationMode.name)
            .put("manual_location_configured", settings.hasManualLocation)
        if (user == null) {
            data.put("available", false)
            data.put(
                "note",
                "当前没有可用位置。可授予定位权限后回到概览刷新，或在用户确认后用 location.set_manual 设置手动经纬度；" +
                    "应用不支持按城市名搜索或地理编码，城市名只能通过 location.find_preset 查询内置预设。",
            )
        } else {
            data.put("available", true)
            data.put("location", coarseLocationJson(user))
            data.put(
                "note",
                "隐私保护：myHarness 默认只返回城市级摘要，不返回精确坐标；手动位置可用 location.get_config 查看配置，用 location.set_manual 修改。",
            )
        }
        return HarnessToolResult(
            content = data.toString(),
            summary = if (user == null) "当前没有可用位置" else "位置：${coarseName(user.name)}（${user.source.name}）",
            detail = data.toString(2),
        )
    }

    private suspend fun locationConfig(): HarnessToolResult {
        val settings = currentSettings()
        val user = userPoint()
        val lat = settings.manualLatitude
        val lon = settings.manualLongitude
        val hasCoords = lat != null && lon != null
        val manualDisplay = if (settings.manualLocationName.isNotBlank()) {
            coarseName(settings.manualLocationName)
        } else {
            "未命名"
        }
        val manual = JSONObject()
            .put("has_coordinates", hasCoords)
            .put("name", if (settings.manualLocationName.isNotBlank()) manualDisplay else JSONObject.NULL)
            .put(
                "coarse_coordinates",
                if (hasCoords) String.format(Locale.US, "%.1f, %.1f", lat, lon) else JSONObject.NULL,
            )
            .put("precision", "约 10 km（城市级，精确坐标不在工具结果中返回）")
        val data = JSONObject()
            .put("location_mode", settings.locationMode.name)
            .put("has_manual_location", settings.hasManualLocation)
            .put("manual", manual)
            .put("current_location", user?.let { coarseLocationJson(it) } ?: JSONObject.NULL)
            .put("preset_city_count", ChinaCities.all.size)
            .put("supports_city_name_search", false)
            .put("supports_geocoding", false)
            .put(
                "note",
                "应用不支持按城市名搜索或在线地理编码；地点名称仅作为显示标签，不会解析为坐标。" +
                    "城市快捷选择仅限应用内置城市预设，可用 location.find_preset 查询；其他地点必须由用户提供经纬度，" +
                    "再用 location.set_manual 写入（会先确认并可撤销）。已保存的手动坐标只在本机用于距离、本地烈度估算与预警。",
            )
        val summary = when {
            settings.locationMode == LocationMode.MANUAL && settings.hasManualLocation ->
                "当前位置来源：手动指定 · $manualDisplay"
            settings.locationMode == LocationMode.MANUAL -> "当前位置来源：手动指定（未设置坐标）"
            else -> "当前位置来源：自动定位"
        }
        return HarnessToolResult(
            content = data.toString(),
            summary = summary,
            detail = data.toString(2),
        )
    }

    private fun findLocationPreset(root: JSONObject): HarnessToolResult {
        val query = root.optTrim("query")
        if (query.isBlank()) throw HarnessException("location.find_preset 需要 query（城市或省份名称关键词）")
        val limit = optInt(root, "limit", 8).coerceIn(1, 20)
        val matched = HarnessLocationRules.findPresets(query, limit)
        val presets = JSONArray()
        matched.forEach { city ->
            presets.put(
                JSONObject()
                    .put("name", city.name)
                    .put("name_en", city.nameEn)
                    .put("province", city.province)
                    .put("display_name", city.displayName(false))
                    .put("latitude", city.latitude)
                    .put("longitude", city.longitude)
                    .put("capital", city.capital),
            )
        }
        val data = JSONObject()
            .put("query", query)
            .put("matched", matched.size)
            .put("presets", presets)
            .put("supports_geocoding", false)
            .put(
                "note",
                "仅查询应用内置城市预设列表（电视城市选择器使用的固定列表；手机设置中的常用城市为其子集），不是在线城市搜索或地理编码。" +
                    "没有匹配时请让用户提供经纬度，不要猜测坐标；地点名称只是显示标签。",
            )
        return HarnessToolResult(
            content = data.toString(),
            summary = if (matched.isEmpty()) {
                "内置城市预设中未找到「$query」"
            } else {
                "内置城市预设匹配 ${matched.size} 个：${matched.joinToString("、") { it.name }}"
            },
            detail = data.toString(2),
        )
    }

    private suspend fun setManualLocation(root: JSONObject): HarnessToolResult {
        val plan = planManualLocation(root)
        app.settingsRepository.updateManualLocation(plan.latitude, plan.longitude, plan.name)
        val after = currentSettings()
        if (after.locationMode != LocationMode.MANUAL ||
            after.manualLatitude != plan.latitude ||
            after.manualLongitude != plan.longitude ||
            after.manualLocationName != plan.name
        ) {
            throw HarnessException("位置保存校验失败：读回的手动位置与请求不一致")
        }
        val displayName = plan.name.ifBlank { "未命名" }
        val coords = HarnessLocationRules.formatCoordinates(plan.latitude, plan.longitude)
        val data = JSONObject()
            .put(
                "applied",
                JSONObject()
                    .put("location_mode", after.locationMode.name)
                    .put("latitude", plan.latitude)
                    .put("longitude", plan.longitude)
                    .put("name", plan.name),
            )
            .put("revision", revisionOf(after))
            .put(
                "note",
                "位置来源已切换为手动指定，并立即用于地震距离、本地烈度估算与后续预警判断。地点名称只作为显示标签；可撤销最近一次修改。",
            )
        return HarnessToolResult(
            content = data.toString(),
            summary = "已设置手动位置：$displayName（$coords）",
            detail = data.toString(2),
            undo = HarnessUndo(
                label = "撤销位置修改（$displayName）",
                changes = emptyList(),
                toolName = "location.set_manual",
                previousLocation = locationSnapshot(plan.settings),
            ),
        )
    }

    private suspend fun setAutoLocation(root: JSONObject): HarnessToolResult {
        val before = currentSettings()
        if (before.locationMode == LocationMode.AUTO) {
            throw HarnessException("当前位置来源已经是自动定位，无需修改")
        }
        app.settingsRepository.updateLocationMode(LocationMode.AUTO)
        val after = currentSettings()
        if (after.locationMode != LocationMode.AUTO) {
            throw HarnessException("位置保存校验失败：读回的位置来源不是自动定位")
        }
        val manualLat = after.manualLatitude
        val manualLon = after.manualLongitude
        val data = JSONObject()
            .put("applied", JSONObject().put("location_mode", after.locationMode.name))
            .put("manual_coordinates_preserved", manualLat != null && manualLon != null)
            .put("revision", revisionOf(after))
            .put(
                "note",
                "位置来源已切换为自动定位；恢复使用设备定位（GPS/网络，失败时可能回退 IP）。已保存的手动位置保留。可撤销本次修改。",
            )
        return HarnessToolResult(
            content = data.toString(),
            summary = "已切换为自动定位",
            detail = data.toString(2),
            undo = HarnessUndo(
                label = "撤销位置修改（恢复手动位置）",
                changes = emptyList(),
                toolName = "location.set_auto",
                previousLocation = locationSnapshot(before),
            ),
        )
    }

    private suspend fun checkUpdates(): HarnessToolResult {
        val settings = currentSettings()
        val channel = settings.updateChannel
        val result = app.updateRepository.checkForUpdate(channel)
        return result.fold(
            onSuccess = { info ->
                val data = JSONObject()
                    .put("current_version", HarnessInfo.displayVersion())
                    .put("channel", channel.name)
                    .put("update_available", info != null)
                if (info != null) {
                    data.put(
                        "update",
                        JSONObject()
                            .put("version", "${info.versionName}.${info.versionCode}")
                            .put("version_name", info.versionName)
                            .put("version_code", info.versionCode)
                            .put("published_at", info.publishedAt)
                            .put("size_bytes", info.size)
                            .put("prerelease", info.prerelease)
                            .put("notes", JSONArray(info.notes)),
                    )
                }
                data.put("note", "只检查更新，不会自动下载或安装。")
                HarnessToolResult(
                    content = data.toString(),
                    summary = if (info == null) "已是最新版本（${HarnessInfo.displayVersion()}）" else "发现新版本 ${info.versionName}.${info.versionCode}",
                    detail = data.toString(2),
                )
            },
            onFailure = { error ->
                throw HarnessException("检查更新失败：${error.message ?: error.javaClass.simpleName}", error)
            },
        )
    }

    private suspend fun explainImpact(root: JSONObject): HarnessToolResult {
        val key = root.optTrim("quake_key")
        val query = root.optTrim("query")
        var mag = optDoubleOrNull(root, "magnitude")
        var depth = optDoubleOrNull(root, "depth_km")
        var lat = optDoubleOrNull(root, "latitude")
        var lon = optDoubleOrNull(root, "longitude")
        var distance = optDoubleOrNull(root, "distance_km")
        var quake: QuakeUi? = null
        if (key.isNotBlank() || query.isNotBlank()) {
            var all = quakesState().all
            if (all.isEmpty()) all = fetchCatalog(userPoint())
            quake = if (key.isNotBlank()) all.firstOrNull { it.key == key }
            else all.firstOrNull { it.location.contains(query, ignoreCase = true) || it.time.contains(query) }
        }
        if (quake != null) {
            if (mag == null) mag = quake.magnitude
            if (depth == null) depth = quake.depthKm
            if (lat == null) lat = quake.latitude
            if (lon == null) lon = quake.longitude
            if (distance == null) distance = quake.distanceKm
        }
        val user = userPoint()
        if (distance == null && lat != null && lon != null && user != null) {
            distance = SeismicCalculator.haversineDistance(user.latitude, user.longitude, lat, lon)
        }
        if (mag == null) throw HarnessException("缺少震级：请提供 quake_key/query 或 magnitude")
        if (distance == null) throw HarnessException("缺少距离：请先确保有可用位置（location.resolve），或直接提供 distance_km")
        val depthKm = depth ?: 10.0
        val local = SeismicCalculator.calcLocalIntensity(mag, depthKm, distance)
        val arrival = SeismicCalculator.calcWaveArrival(depthKm, distance)
        val data = JSONObject()
            .put("inputs", JSONObject()
                .put("magnitude", mag)
                .put("depth_km", depthKm)
                .put("distance_km", round1(distance))
                .put("quake", quake?.let { "${it.location} ${it.time}" } ?: JSONObject.NULL))
            .put("estimated_local_intensity", round1(local))
            .put("estimated_local_intensity_text", String.format(Locale.US, "%.1f", local))
            .put("estimated_p_wave_seconds", round1(arrival.pWaveSeconds))
            .put("estimated_s_wave_seconds", round1(arrival.sWaveSeconds))
            .put("estimated_p_wave_minutes", round1(arrival.pWaveSeconds / 60.0))
            .put("estimated_s_wave_minutes", round1(arrival.sWaveSeconds / 60.0))
            .put("user_location", user?.let { coarseLocationJson(it) } ?: JSONObject.NULL)
            .put("method", "SeismicCalculator.calcLocalIntensity / calcWaveArrival；基于震级、深度、震中距与当前用户位置。")
            .put("note", "本地烈度与波达时间均为估算值，不是官方发布，也不能预测地震。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "估算本地烈度约 ${String.format(Locale.US, "%.1f", local)} 度 · 震中距 ${distance.roundToInt()} km",
            detail = data.toString(2),
        )
    }

    private suspend fun simulatePolicy(root: JSONObject): HarnessToolResult {
        val settings = currentSettings()
        fun candidate(specKey: String, argName: String): Any {
            val spec = specByKey.getValue(specKey)
            val fallback = spec.read(settings)
            return if (root.has(argName) && !root.isNull(argName)) parseValue(spec, root.opt(argName)) else fallback
        }
        val minIntensity = candidate("actionMinIntensity", "min_intensity") as Int
        val minMagnitude = candidate("actionMinMagnitude", "min_magnitude") as Double
        val intense = candidate("intenseThreshold", "intense_threshold") as Int
        val days = optInt(root, "days", 7).coerceIn(1, 7)
        val now = System.currentTimeMillis()
        val cutoff = now - days * QuakeCatalog.DAY_MS
        val records = EewHistory.records.value.filter { it.updatedAt >= cutoff }
        val currentCounts = linkedMapOf<String, Int>()
        val candidateCounts = linkedMapOf<String, Int>()
        AlertTier.entries.forEach { currentCounts[it.name] = 0; candidateCounts[it.name] = 0 }
        val changes = JSONArray()
        records.forEach { record ->
            val currentTier = AlertEvaluator.tierOf(
                record.localCsis, record.event.magnitude,
                settings.actionMinMagnitude, settings.actionMinIntensity, settings.intenseThreshold,
            )
            val candidateTier = AlertEvaluator.tierOf(
                record.localCsis, record.event.magnitude,
                minMagnitude, minIntensity, intense,
            )
            currentCounts[currentTier.name] = currentCounts.getValue(currentTier.name) + 1
            candidateCounts[candidateTier.name] = candidateCounts.getValue(candidateTier.name) + 1
            if (currentTier != candidateTier) {
                changes.put(
                    JSONObject()
                        .put("event_id", record.event.eventId)
                        .put("hypocenter", record.event.hypocenter)
                        .put("magnitude", record.event.magnitude)
                        .put("local_csis", round1(record.localCsis))
                        .put("distance_km", round1(record.distanceKm))
                        .put("tier_now", currentTier.name)
                        .put("tier_candidate", candidateTier.name)
                        .put("first_received_at", epochIso(record.firstReceivedAt)),
                )
            }
        }
        val data = JSONObject()
            .put("window_days", days)
            .put("sample_count", records.size)
            .put("current_policy", JSONObject()
                .put("actionMinIntensity", settings.actionMinIntensity)
                .put("actionMinMagnitude", settings.actionMinMagnitude)
                .put("intenseThreshold", settings.intenseThreshold))
            .put("candidate_policy", JSONObject()
                .put("actionMinIntensity", minIntensity)
                .put("actionMinMagnitude", minMagnitude)
                .put("intenseThreshold", intense))
            .put("current_tier_counts", JSONObject(currentCounts as Map<*, *>))
            .put("candidate_tier_counts", JSONObject(candidateCounts as Map<*, *>))
            .put("changed_count", changes.length())
            .put("changes", changes)
            .put("rule", "STRONG: localCsis ≥ intenseThreshold（且阈值>0，永不被提醒阈值过滤）；REMIND: magnitude ≥ actionMinMagnitude（0=不限制）且 localCsis ≥ actionMinIntensity（0=不限制）；否则 RECORD。")
            .put("note", "样本仅为本机近 $days 天收到的预警记录，不代表未来地震或完整目录。")
        val summary = if (records.isEmpty()) "近 $days 天没有可模拟的预警记录" else
            "模拟 ${records.size} 条记录：${changes.length()} 条层级变化"
        return HarnessToolResult(
            content = data.toString(),
            summary = summary,
            detail = data.toString(2),
        )
    }

    private suspend fun compareSources(): HarnessToolResult {
        val settings = currentSettings()
        val state = MonitorStatus.state.value
        val metrics = Diagnostics.metrics.value
        val stateBySource = state.sources.associateBy { it.source }
        val now = System.currentTimeMillis()
        val list = JSONArray()
        var configuredCount = 0
        for (source in EewSource.entries) {
            if (source !in settings.enabledSources) continue
            configuredCount++
            val health = stateBySource[source]
            val item = JSONObject()
                .put("source", source.name)
                .put("label", source.label)
                .put("description", source.description)
                .put("link", health?.link?.name ?: "NOT_REPORTED")
                .put("last_frame_age_sec", health?.lastFrameAt?.let { ((now - it).coerceAtLeast(0L) / 1000.0) } ?: JSONObject.NULL)
                .put("last_latency_ms", health?.lastLatencyMs ?: JSONObject.NULL)
                .put("reconnect_attempt", health?.reconnectAttempt ?: 0)
                .put("consecutive_failures", health?.consecutiveFailures ?: 0)
                .put("last_report_at", health?.lastReportAt?.let(::epochIso) ?: JSONObject.NULL)
            health?.lastReport?.let { item.put("last_report", reportJson(it)) }
            list.put(item)
        }
        stateBySource.values.forEach { health ->
            if (health.source !in settings.enabledSources) {
                list.put(
                    JSONObject()
                        .put("source", health.source.name)
                        .put("label", health.source.label)
                        .put("link", health.link.name)
                        .put("note", "当前未启用（来自运行中的监测状态）"),
                )
            }
        }
        val data = JSONObject()
            .put("monitor_phase", state.phase.name)
            .put("observed_at", epochIso(now))
            .put("configured_sources", configuredCount)
            .put("connected_sources", state.connectedCount)
            .put("sources", list)
            .put("metrics_24h", JSONObject()
                .put("availability", metrics.availability24h ?: JSONObject.NULL)
                .put("reconnects", metrics.reconnects24h)
                .put("longest_outage_ms", metrics.longestOutageMs)
                .put("latency_p50_ms", metrics.latencyP50Ms ?: JSONObject.NULL)
                .put("latency_p95_ms", metrics.latencyP95Ms ?: JSONObject.NULL)
                .put("heartbeat_age_ms", metrics.heartbeatAgeMs ?: JSONObject.NULL)
                .put("reports_today", metrics.reportsToday))
            .put("note", "单次观察不一定稳定；对比多个源时应同时看当前链路、连续失败次数与 24 小时指标。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "已配置 $configuredCount 个源，当前 ${state.connectedCount} 个在线",
            detail = data.toString(2),
        )
    }

    private suspend fun offlineMapStatus(): HarnessToolResult {
        val settings = currentSettings()
        val style = settings.mapStyle
        val prefs = OfflineMapStore.get(app).read()
        val bytes = withContext(Dispatchers.IO) { OfflineMaps.storedBytes(app) }
        val area = prefs.area
        val data = JSONObject()
            .put("map_style", style.name)
            .put("supports_precache", OfflineMaps.supportsPrecache(style))
            .put("wifi_only", prefs.wifiOnly)
            .put("stored_cache_bytes", bytes)
            .put("cached_area", if (area == null) JSONObject.NULL else JSONObject()
                .put("style", area.style)
                .put("latitude", round1(area.latitude))
                .put("longitude", round1(area.longitude))
                .put("tiles", area.tiles)
                .put("total", area.total)
                .put("bytes", area.bytes)
                .put("updated_at", epochIso(area.updatedAt)))
            .put("last_failure_at", if (prefs.failedAt > 0) epochIso(prefs.failedAt) else JSONObject.NULL)
            .put("note", "OSM 底图不允许批量预缓存；缓存只代表离线底图瓦片，不包含实时路况、导航或街景。")
        return HarnessToolResult(
            content = data.toString(),
            summary = "${style.name} · 已缓存 ${area?.tiles ?: 0} 张瓦片 · ${bytes / 1024} KB",
            detail = data.toString(2),
        )
    }

    private fun loadSkill(root: JSONObject): HarnessToolResult {
        val id = root.optTrim("id")
        val skill = HarnessAgents.skill(id)
            ?: throw HarnessException("未知方法：$id。可用：${HarnessAgents.skills.joinToString(", ") { it.id }}")
        val data = JSONObject()
            .put("id", skill.id)
            .put("title", skill.title)
            .put("summary", skill.summary)
            .put("content", skill.content)
        return HarnessToolResult(
            content = data.toString(),
            summary = "已加载方法：${skill.title}",
            detail = skill.content,
        )
    }

    // ---------------------------------------------------------------- settings planning

    private suspend fun currentSettings(): UserSettings = app.settingsRepository.settings.first()

    private data class SettingSpec(
        val key: String,
        val label: String,
        val type: String,
        val min: Double? = null,
        val max: Double? = null,
        val enumValues: List<String>? = null,
        val enumLabels: Map<String, String> = emptyMap(),
        val read: (UserSettings) -> Any,
        val write: suspend (UserSettings, Any) -> Unit,
    )

    private data class PlannedChange(
        val spec: SettingSpec,
        val oldTyped: Any,
        val newTyped: Any,
        val change: SettingsChange,
    )

    private data class SettingsPlan(
        val settings: UserSettings,
        val changes: List<PlannedChange>,
    )

    private suspend fun planSettingsPatch(root: JSONObject): SettingsPlan {
        val settings = currentSettings()
        val expected = root.optTrim("expected_revision")
        if (expected.isNotBlank() && expected != revisionOf(settings)) {
            throw HarnessException("设置已变化：当前 revision 是 ${revisionOf(settings)}，请重新调用 settings.query 后再修改")
        }
        val patch = root.optJSONArray("patch") ?: throw HarnessException("缺少 patch 数组")
        if (patch.length() == 0) throw HarnessException("patch 不能为空")
        val seen = mutableSetOf<String>()
        val changes = mutableListOf<PlannedChange>()
        for (i in 0 until patch.length()) {
            val item = patch.optJSONObject(i) ?: throw HarnessException("patch[$i] 必须是对象")
            val key = item.optTrim("key")
            if (key.isBlank()) throw HarnessException("patch[$i] 缺少 key")
            if (!seen.add(key)) throw HarnessException("patch 中重复出现设置键：$key")
            val spec = specByKey[key] ?: throw HarnessException(
                if (key in LOCATION_PATCH_KEYS) {
                    "位置来源与手动位置不能通过 settings.apply_patch 修改；请先调用 location.get_config，" +
                        "然后使用 location.set_manual（纬度、经度，可选地点名称）或 location.set_auto。"
                } else {
                    "不支持通过 Harness 修改设置 $key；可修改：${specs.joinToString(", ") { it.key }}。" +
                        "位置来源与手动位置请用 location.set_manual / location.set_auto。"
                },
            )
            if (!item.has("value")) throw HarnessException("$key 缺少 value")
            val newTyped = parseValue(spec, item.opt("value"))
            val oldTyped = spec.read(settings)
            if (oldTyped == newTyped) continue
            val change = SettingsChange(
                key = spec.key,
                label = spec.label,
                oldValue = canonicalValue(oldTyped),
                newValue = canonicalValue(newTyped),
            )
            changes += PlannedChange(spec, oldTyped, newTyped, change)
        }
        if (changes.isEmpty()) throw HarnessException("所有新值都与当前设置相同，无需修改")
        return SettingsPlan(settings, changes)
    }

    private fun parseValue(spec: SettingSpec, raw: Any?): Any {
        fun fail(detail: String? = null): Nothing = throw HarnessException(
            "${spec.label}（${spec.key}）的新值无效：${detail ?: raw}" +
                when {
                    spec.min != null && spec.max != null -> "（范围 ${spec.min} ~ ${spec.max}）"
                    spec.enumValues != null -> "（可选：${spec.enumValues.joinToString(", ")}）"
                    else -> ""
                },
        )
        if (raw == null || raw == JSONObject.NULL) fail("不能为空")
        return when (spec.type) {
            "boolean" -> when (raw) {
                is Boolean -> raw
                is String -> when (raw.trim().lowercase()) {
                    "true", "1", "on", "yes" -> true
                    "false", "0", "off", "no" -> false
                    else -> fail()
                }
                is Number -> when (raw.toInt()) {
                    0 -> false
                    1 -> true
                    else -> fail()
                }
                else -> fail()
            }
            "int" -> {
                val d = when (raw) {
                    is Number -> raw.toDouble()
                    is String -> raw.trim().toDoubleOrNull() ?: fail()
                    else -> fail()
                }
                if (d.isNaN() || d.isInfinite() || d != Math.floor(d)) fail("必须是整数")
                val i = d.toInt()
                if (spec.min != null && i < spec.min) fail()
                if (spec.max != null && i > spec.max) fail()
                i
            }
            "double" -> {
                val d = when (raw) {
                    is Number -> raw.toDouble()
                    is String -> raw.trim().toDoubleOrNull() ?: fail()
                    else -> fail()
                }
                if (d.isNaN() || d.isInfinite()) fail()
                if (spec.min != null && d < spec.min) fail()
                if (spec.max != null && d > spec.max) fail()
                d
            }
            "enum" -> {
                val text = raw.toString().trim()
                spec.enumValues?.firstOrNull { it.equals(text, ignoreCase = true) } ?: fail()
            }
            else -> fail("未知设置类型")
        }
    }

    private fun canonicalValue(value: Any): String = when (value) {
        is Boolean -> value.toString()
        is Enum<*> -> value.name
        else -> value.toString()
    }

    private fun formatSettingValue(spec: SettingSpec, value: Any): String = when (spec.type) {
        "boolean" -> if (value as Boolean) "开启" else "关闭"
        "enum" -> spec.enumLabels[value as String] ?: value.toString()
        else -> value.toString()
    }

    private fun revisionOf(settings: UserSettings): String =
        "rev_" + Integer.toHexString(settings.hashCode())

    // ---------------------------------------------------------------- JSON helpers

    private fun parseArgs(raw: String): JSONObject = try {
        if (raw.isBlank()) JSONObject() else JSONObject(raw)
    } catch (e: Exception) {
        throw HarnessException("工具参数不是有效的 JSON 对象", e)
    }

    private fun redactSensitive(text: String): String {
        var out = text
        out = out.replace(Regex("(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+"), "Bearer <redacted>")
        out = out.replace(Regex("(?i)((?:api[_-]?key|access[_-]?token|refresh[_-]?token|token|secret|password|authorization)\\s*[=:]\\s*)[^\\s&,;]+"), "$1<redacted>")
        out = out.replace(Regex("(?i)([?&](?:key|api_key|token|access_token|secret)=)[^&\\s]+"), "$1<redacted>")
        out = out.replace(Regex("(?i)(\":\\s*\"Bearer\\s+)[^\"]+"), "$1<redacted>")
        out = out.replace(Regex("(?i)(\\b(?:lat|latitude|lon|lng|longitude|accuracy)\\s*[=:]\\s*)-?\\d+(?:\\.\\d+)?"), "$1<redacted>")
        return out
    }

    private fun parseBool(raw: Any?, name: String): Boolean = when (raw) {
        is Boolean -> raw
        is String -> when (raw.trim().lowercase()) {
            "true", "1", "on", "yes" -> true
            "false", "0", "off", "no" -> false
            else -> throw HarnessException("参数 $name 必须是布尔值")
        }
        is Number -> when (raw.toInt()) {
            0 -> false
            1 -> true
            else -> throw HarnessException("参数 $name 必须是布尔值")
        }
        else -> throw HarnessException("缺少布尔参数 $name")
    }

    private fun optDoubleOrNull(root: JSONObject, key: String): Double? {
        if (!root.has(key) || root.isNull(key)) return null
        return when (val v = root.opt(key)) {
            is Number -> v.toDouble()
            is String -> v.trim().toDoubleOrNull()
            else -> null
        }
    }

    private fun optInt(root: JSONObject, key: String, fallback: Int): Int {
        if (!root.has(key) || root.isNull(key)) return fallback
        return when (val v = root.opt(key)) {
            is Number -> v.toInt()
            is String -> v.trim().toDoubleOrNull()?.toInt() ?: fallback
            else -> fallback
        }
    }

    private fun reportJson(event: EewEvent): JSONObject = JSONObject()
        .put("event_id", event.eventId)
        .put("source", event.source)
        .put("hypocenter", event.hypocenter)
        .put("magnitude", event.magnitude)
        .put("depth_km", event.depth ?: JSONObject.NULL)
        .put("latitude", event.latitude)
        .put("longitude", event.longitude)
        .put("max_intensity", event.maxIntensity)
        .put("origin_time", event.originTime)
        .put("report_time", event.reportTime)
        .put("report_num", event.reportNum)
        .put("is_final", event.isFinal)

    private fun quakeJson(q: QuakeUi, includeArrival: Boolean): JSONObject {
        val obj = JSONObject()
            .put("key", q.key)
            .put("time", q.time)
            .put("epoch_ms", q.epochMillis ?: JSONObject.NULL)
            .put("location", q.location)
            .put("magnitude", q.magnitude)
            .put("depth_km", q.depthKm)
            .put("latitude", q.latitude)
            .put("longitude", q.longitude)
            .put("epicentral_intensity", q.intensity)
            .put("reviewed", q.reviewed)
            .put("domestic", q.domestic)
            .put("distance_km", q.distanceKm?.let(::round1) ?: JSONObject.NULL)
            .put("estimated_local_intensity", q.localIntensity?.let(::round1) ?: JSONObject.NULL)
        if (includeArrival && q.distanceKm != null) {
            val arrival = SeismicCalculator.calcWaveArrival(q.depthKm, q.distanceKm)
            obj.put("estimated_p_wave_seconds", round1(arrival.pWaveSeconds))
                .put("estimated_s_wave_seconds", round1(arrival.sWaveSeconds))
        }
        return obj
    }

    private fun coarseLocationJson(point: UserPoint): JSONObject = JSONObject()
        .put("source", point.source.name.lowercase())
        .put("name", coarseName(point.name))
        .put("coarse_coordinates", "${String.format(Locale.US, "%.1f", point.latitude)}, ${String.format(Locale.US, "%.1f", point.longitude)}")
        .put("precision", "约 10 km（城市级，坐标与地名已降精度）")

    private fun coarseName(raw: String): String {
        val name = raw.trim()
        if (name.isEmpty()) return "未知（城市级）"
        val cityEnd = name.indexOf('市')
        if (cityEnd in 0..6) return name.substring(0, cityEnd + 1)
        val comma = name.indexOf(',')
        if (comma in 1..20) return name.substring(0, comma)
        return name.take(8)
    }

    private fun userPoint(): UserPoint? {
        quakesState().user?.let { return it }
        val cached = app.locationProvider.cached() ?: return null
        if (cached.latitude == 0.0 && cached.longitude == 0.0) return null
        val source = when (cached.source) {
            "gps" -> UserPoint.Source.GPS
            "network" -> UserPoint.Source.NETWORK
            "manual" -> UserPoint.Source.MANUAL
            else -> UserPoint.Source.IP
        }
        return UserPoint(cached.latitude, cached.longitude, source, cached.name)
    }

    private fun round1(value: Double): Double = (value * 10.0).roundToInt() / 10.0

    private fun epochIso(epochMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(epochMillis))

    // ---------------------------------------------------------------- definitions

    private fun buildDefinitions(): List<HarnessToolDefinition> {
        val empty = schema(JSONObject())
        val settingKeyList = specs.joinToString(", ") { it.key }
        return listOf(
            HarnessToolDefinition(
                name = "app.get_context",
                description = "读取当前界面、应用版本、监测阶段、启用数据源和当前阈值等应用上下文。回答需要本机现状时先调用。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "app.open_page",
                description = "打开应用内页面（overview / quakes / settings / diagnostics）。打开 settings 时可用 page 指定 monitor、boot、sources、thresholds、sound、mapset、layout、location、update、about。",
                parameters = schema(
                    JSONObject()
                        .put("route", property("string", "目标页面", enumValues = listOf("overview", "quakes", "settings", "diagnostics")))
                        .put("page", property("string", "settings 子页 key，可选")),
                    required = listOf("route"),
                ),
            ),
            HarnessToolDefinition(
                name = "monitor.get_status",
                description = "读取后台监测状态：phase、连接数与每个数据源的链路、时延、重连、失败次数、最近报告、缺失投递条件。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "diagnostics.get_metrics",
                description = "读取诊断汇总指标：24 小时可用性、重连次数、最长中断、心跳年龄、时延 P50/P95、时钟偏差、系统限制等。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "diagnostics.run_checks",
                description = "运行 8 步端到端本机自检（网络、源、时钟、定位、权限、系统限制、管线、呈现）。静默运行，可能需要几十秒到几分钟；结果也会出现在诊断页。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "diagnostics.query_events",
                description = "按级别、tag 或关键词筛选诊断事件日志（最多 100 条，最新在前）。读取崩溃日志或完整应用日志请用 diagnostics.read_app_log。",
                parameters = schema(
                    JSONObject()
                        .put("level", property("string", "日志级别", enumValues = listOf("INFO", "OK", "WARN", "ERROR")))
                        .put("tag", property("string", "tag 子串，例如 SOURCE、BOOT"))
                        .put("query", property("string", "消息关键词")),
                ),
            ),
            HarnessToolDefinition(
                name = "diagnostics.read_app_log",
                description = "读取应用日志：应用内诊断事件日志（Diagnostics，最近 500 条并持久化）以及可选的本机崩溃日志（crash_logs），可按级别、tag、关键词筛选。完全基于应用自身存储，不需要额外权限；排查闪退、服务状态变化和预警链路时优先使用。",
                parameters = schema(
                    JSONObject()
                        .put("level", property("string", "事件级别", enumValues = listOf("INFO", "OK", "WARN", "ERROR")))
                        .put("tag", property("string", "tag 子串，例如 START、ALERT、ERROR"))
                        .put("query", property("string", "消息或 tag 关键词"))
                        .put("limit", property("integer", "最多返回事件条数 1-200，默认 50"))
                        .put("include_crashes", property("boolean", "是否读取最新崩溃日志，默认 false"))
                        .put("crash_limit", property("integer", "读取崩溃日志份数 1-3，默认 1")),
                ),
            ),
            HarnessToolDefinition(
                name = "settings.query",
                description = "读取可被 myHarness 查看/修改的设置及其当前值和 revision。可用键：$settingKeyList。位置来源与手动经纬度不在此列表中，请用 location.get_config / location.set_manual / location.set_auto。",
                parameters = schema(
                    JSONObject().put("keys", arrayProperty("要读取的设置键；省略则返回全部", property("string", "设置键"))),
                ),
            ),
            HarnessToolDefinition(
                name = "settings.apply_patch",
                description = "修改白名单设置（$settingKeyList）。位置来源与手动经纬度不在此白名单，请改用 location.set_manual 或 location.set_auto。此工具会先向用户展示差异并等待确认；请先调用 settings.query 核对 revision。patch 的 value 可用布尔、数字或字符串；枚举使用 enum_values 中的值。",
                parameters = schema(
                    JSONObject()
                        .put("patch", arrayProperty("要修改的键值列表", schema(
                            JSONObject()
                                .put("key", property("string", "设置键"))
                                .put("value", property("string", "新值（布尔 true/false、数字或枚举名，也接受原生类型）")),
                            required = listOf("key", "value"),
                        )))
                        .put("reason", property("string", "向用户解释为什么修改"))
                        .put("expected_revision", property("string", "settings.query 返回的 revision，可选但推荐")),
                    required = listOf("patch"),
                ),
            ),
            HarnessToolDefinition(
                name = "monitor.set_enabled",
                description = "开启或关闭后台监测服务。需要用户确认；开启后若缺少权限可能进入受限状态，关闭后停止实时预警。",
                parameters = schema(
                    JSONObject()
                        .put("enabled", property("boolean", "true 开启，false 关闭"))
                        .put("reason", property("string", "向用户解释原因")),
                    required = listOf("enabled"),
                ),
            ),
            HarnessToolDefinition(
                name = "quake_history.query",
                description = "查询本机近 7 天预警记录（最多 200 条），可按天数、最低本地烈度、最低震级、层级和地区过滤。",
                parameters = schema(
                    JSONObject()
                        .put("days", property("integer", "回看天数 1-7，默认 7"))
                        .put("min_local_csis", property("number", "最低估算本地烈度"))
                        .put("min_magnitude", property("number", "最低震级"))
                        .put("tier", property("string", "预警层级", enumValues = listOf("RECORD", "REMIND", "STRONG")))
                        .put("region", property("string", "震中/地区关键词"))
                        .put("limit", property("integer", "最多返回条数 1-50，默认 20")),
                ),
            ),
            HarnessToolDefinition(
                name = "quakes.search",
                description = "查询中国地震台网目录，可按地区、最低震级和最近天数过滤，返回含距离与本地烈度估算的列表。",
                parameters = schema(
                    JSONObject()
                        .put("query", property("string", "地区或时间关键词"))
                        .put("min_magnitude", property("number", "最低震级"))
                        .put("days", property("integer", "最近天数，默认 10"))
                        .put("limit", property("integer", "最多返回条数 1-20，默认 8")),
                ),
            ),
            HarnessToolDefinition(
                name = "quakes.get",
                description = "按 key 或地区/时间关键词获取单条地震详情，包含距离、本地烈度估算与波达时间估算。",
                parameters = schema(
                    JSONObject()
                        .put("key", property("string", "地震的稳定 key"))
                        .put("query", property("string", "地区或时间关键词")),
                ),
            ),
            HarnessToolDefinition(
                name = "location.resolve",
                description = "读取当前用户位置的城市级摘要（来源、名称、降精度坐标）及位置来源模式（自动/手动）。仅用于计算距离和本地烈度；不返回精确坐标，配置或修改手动位置请用 location.get_config / location.set_manual。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "location.get_config",
                description = "读取位置配置：当前来源模式（AUTO/MANUAL）、手动位置是否已设置、地点名称与降精度坐标、内置预设数量。应用不支持按城市名搜索或地理编码；设置里的地点名称字段只是显示标签。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "location.find_preset",
                description = "在应用内置城市预设列表中按城市或省份名称查询固定坐标（仅内置列表，不是任意城市搜索或地理编码）。找到后可将返回的经纬度传给 location.set_manual；未找到时必须让用户提供经纬度，禁止猜测坐标。",
                parameters = schema(
                    JSONObject()
                        .put("query", property("string", "城市或省份名称关键词，例如 成都、四川、Chengdu"))
                        .put("limit", property("integer", "最多返回条数 1-20，默认 8")),
                    required = listOf("query"),
                ),
            ),
            HarnessToolDefinition(
                name = "location.set_manual",
                description = "将位置来源设为手动指定并保存用户给出的 WGS-84 经纬度（纬度 -90~90，经度 -180~180）。仅使用用户明确提供的坐标或 location.find_preset 返回的坐标，禁止凭记忆猜测坐标；name 只是显示名称，不会搜索或解析地址。会先向用户展示位置差异并等待确认，可撤销。",
                parameters = schema(
                    JSONObject()
                        .put("latitude", property("number", "纬度（WGS-84），-90 到 90"))
                        .put("longitude", property("number", "经度（WGS-84），-180 到 180"))
                        .put("name", property("string", "可选显示名称，最多 40 字符；仅作为标签，不做城市搜索或地理编码"))
                        .put("reason", property("string", "向用户解释为什么修改")),
                    required = listOf("latitude", "longitude"),
                ),
            ),
            HarnessToolDefinition(
                name = "location.set_auto",
                description = "将位置来源从手动指定切换回自动定位（设备 GPS/网络，失败时可能回退 IP）。需要用户确认，可撤销；已保存的手动经纬度会保留以便重新切回。",
                parameters = schema(
                    JSONObject().put("reason", property("string", "向用户解释为什么修改")),
                ),
            ),
            HarnessToolDefinition(
                name = "updates.check",
                description = "按当前更新渠道检查是否有新版本；只检查，不下载安装。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "impact.explain",
                description = "根据震级、深度、震中距（或地震与用户位置）估算本地烈度、P/S 波到达时间，并解释方法口径与不确定性。",
                parameters = schema(
                    JSONObject()
                        .put("quake_key", property("string", "地震 key，可替代其他输入"))
                        .put("query", property("string", "用于查找地震的地区/时间关键词"))
                        .put("magnitude", property("number", "震级"))
                        .put("depth_km", property("number", "震源深度 km，默认 10"))
                        .put("distance_km", property("number", "震中距 km"))
                        .put("latitude", property("number", "震中纬度"))
                        .put("longitude", property("number", "震中经度")),
                ),
            ),
            HarnessToolDefinition(
                name = "alert_policy.simulate",
                description = "用本机近 7 天预警记录模拟候选阈值（min_intensity、min_magnitude、intense_threshold）相对当前策略的层级变化；只模拟，不写入。",
                parameters = schema(
                    JSONObject()
                        .put("min_intensity", property("integer", "候选 actionMinIntensity，0-12"))
                        .put("min_magnitude", property("number", "候选 actionMinMagnitude，0-10"))
                        .put("intense_threshold", property("integer", "候选 intenseThreshold，0-12"))
                        .put("days", property("integer", "回看天数 1-7，默认 7")),
                ),
            ),
            HarnessToolDefinition(
                name = "sources.compare",
                description = "对比已配置数据源的当前链路健康度与近 24 小时诊断指标。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "offline_map.get_status",
                description = "读取当前底图样式、是否支持离线预缓存、缓存区域/瓦片/占用空间与最近失败时间。",
                parameters = empty,
            ),
            HarnessToolDefinition(
                name = "agent.ask",
                description = "邀请一个专家 Agent 协作处理子问题。专家拥有自己的系统提示、工具和方法；最多协作一层，不能递归调用。",
                parameters = schema(
                    JSONObject()
                        .put("agent", property("string", "专家 Agent", enumValues = listOf("alert_reliability", "seismic_analyst", "place_context", "alert_policy")))
                        .put("question", property("string", "需要专家回答或处理的问题，写清楚已知上下文与希望返回的结果"))
                        .put("context", property("string", "可选：相关工具结果摘要")),
                    required = listOf("agent", "question"),
                ),
            ),
            HarnessToolDefinition(
                name = "skill.load",
                description = "按需加载领域方法说明（这些是知识口径，不是固定流程）。",
                parameters = schema(
                    JSONObject().put("id", property("string", "方法 id", enumValues = HarnessAgents.skills.map { it.id })),
                    required = listOf("id"),
                ),
            ),
        )
    }

    private fun schema(properties: JSONObject, required: List<String> = emptyList()): JSONObject {
        val obj = JSONObject().put("type", "object").put("properties", properties)
        if (required.isNotEmpty()) obj.put("required", JSONArray().apply { required.forEach { put(it) } })
        return obj
    }

    private fun property(type: String, description: String, enumValues: List<String>? = null): JSONObject {
        val obj = JSONObject().put("type", type).put("description", description)
        if (enumValues != null) obj.put("enum", JSONArray().apply { enumValues.forEach { put(it) } })
        return obj
    }

    private fun arrayProperty(description: String, items: JSONObject): JSONObject =
        JSONObject().put("type", "array").put("description", description).put("items", items)
}

private const val CRASH_MAX_CHARS = 4000
private val LOCATION_PATCH_KEYS = setOf("locationMode", "manualLatitude", "manualLongitude", "manualLocationName", "manualLocation")

private fun JSONObject.optTrim(name: String): String =
    if (!has(name) || isNull(name)) "" else optString(name, "").trim()
