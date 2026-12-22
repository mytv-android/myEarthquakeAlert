package com.github.mytv.myearthquakealert.harness

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Non-secret myHarness configuration in credential-protected SharedPreferences. */
class HarnessStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): HarnessConfig {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return HarnessConfig()
        return try {
            val root = JSONObject(raw)
            val profiles = root.optJSONArray("profiles")?.let { array ->
                (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::parseProfile) }
            }.orEmpty()
            val agentProfiles = mutableMapOf<String, String>()
            root.optJSONObject("agentProfiles")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val agentId = keys.next()
                    val profileId = obj.optString(agentId).trim()
                    if (agentId.isNotBlank() && profileId.isNotBlank() && profiles.any { it.id == profileId }) {
                        agentProfiles[agentId] = profileId
                    }
                }
            }
            HarnessConfig(
                profiles = profiles,
                activeProfileId = root.optString("activeProfileId").takeIf { it.isNotBlank() && it != "null" },
                selectedAgentId = root.optString("selectedAgentId").takeIf { it.isNotBlank() && it != "null" },
                agentProfileIds = agentProfiles,
            ).let { config ->
                if (config.activeProfileId == null && profiles.isNotEmpty()) {
                    config.copy(activeProfileId = profiles.first().id)
                } else {
                    config
                }
            }
        } catch (e: Exception) {
            HarnessConfig()
        }
    }

    fun save(config: HarnessConfig) {
        val root = JSONObject()
        val array = JSONArray()
        config.profiles.forEach { array.put(profileJson(it)) }
        root.put("profiles", array)
        root.put("activeProfileId", config.activeProfileId ?: JSONObject.NULL)
        root.put("selectedAgentId", config.selectedAgentId ?: JSONObject.NULL)
        val overrides = JSONObject()
        config.agentProfileIds.forEach { (agentId, profileId) -> overrides.put(agentId, profileId) }
        root.put("agentProfiles", overrides)
        prefs.edit().putString(KEY_CONFIG, root.toString()).apply()
    }

    private fun parseProfile(o: JSONObject): HarnessProfile {
        val provider = HarnessProvider.fromId(o.optString("provider"))
        val baseUrl = o.optString("baseUrl").ifBlank { provider.defaultBaseUrl }
        val model = o.optString("model").ifBlank { provider.defaultModel }
        return HarnessProfile(
            id = o.optString("id").ifBlank { "profile_${System.nanoTime()}" },
            name = o.optString("name").ifBlank { provider.label },
            provider = provider,
            baseUrl = baseUrl,
            model = model,
            apiVersion = o.optString("apiVersion").ifBlank { "2024-10-21" },
            reasoning = ReasoningEffort.fromId(o.optString("reasoning")),
            maxSteps = o.optInt("maxSteps", 8).coerceIn(2, 16),
        )
    }

    private fun profileJson(p: HarnessProfile): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("provider", p.provider.id)
        put("baseUrl", p.baseUrl)
        put("model", p.model)
        put("apiVersion", p.apiVersion)
        put("reasoning", p.reasoning.id)
        put("maxSteps", p.maxSteps)
    }

    private companion object {
        const val PREFS = "harness_config"
        const val KEY_CONFIG = "config_v1"
    }
}
