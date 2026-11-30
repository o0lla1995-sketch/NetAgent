package com.netagent.ai.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.netagent.ai.data.pools.RotationStrategy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "netagent_settings")

data class AppSettings(
    val geminiApiKey: String,
    val defaultModel: String,
    val defaultTimeoutSec: Int,
    val keepLogsDays: Int,

    // v2 — proxy pool (user constant)
    val proxiesEnabled: Boolean,
    val proxiesText: String,
    val proxyStrategy: RotationStrategy,
    val proxyQuarantine: Boolean,

    // v2 — user-agent pool (user constant)
    val uaText: String,
    val autoUserAgent: Boolean,
    val forceUserAgent: Boolean,

    // v2 — agent programmer
    val devMaxIterations: Int,
    val adaptivePatching: Boolean,

    // v2 — appearance: "system" | "dark" | "light"
    val themeMode: String
) {
    /** True when a Gemini key is configured (enables the AI consult layer). */
    val aiReady: Boolean get() = geminiApiKey.isNotBlank()
}

/**
 * App settings persisted with DataStore. The agent is fully autonomous
 * WITHOUT any key (Local Engineer); a user-provided Gemini key only enables
 * the AI consult layer. Proxy and User-Agent lists are USER CONSTANTS
 * consumed automatically by the agent runtime.
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val apiKey = stringPreferencesKey("gemini_api_key")
        val model = stringPreferencesKey("default_model")
        val timeout = intPreferencesKey("default_timeout_sec")
        val keepLogs = intPreferencesKey("keep_logs_days")

        val proxiesEnabled = booleanPreferencesKey("proxies_enabled")
        val proxiesText = stringPreferencesKey("proxies_text")
        val proxyStrategy = stringPreferencesKey("proxy_strategy")
        val proxyQuarantine = booleanPreferencesKey("proxy_quarantine")

        val uaText = stringPreferencesKey("ua_text")
        val autoUserAgent = booleanPreferencesKey("auto_user_agent")
        val forceUserAgent = booleanPreferencesKey("force_user_agent")

        val devMaxIterations = intPreferencesKey("dev_max_iterations")
        val adaptivePatching = booleanPreferencesKey("adaptive_patching")

        val themeMode = stringPreferencesKey("theme_mode")
    }

    companion object {
        // NOTE v3: the previously bundled key was revoked by Google (keys exposed
        // in public repositories are auto-disabled). The agent is now fully
        // autonomous WITHOUT any key — the Local Engineer does the programming.
        // A user-provided key only enables the AI consult layer.
        const val BUILT_IN_MODEL = "gemini-flash-lite-latest"
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            geminiApiKey = p[Keys.apiKey] ?: "",
            defaultModel = p[Keys.model] ?: BUILT_IN_MODEL,
            defaultTimeoutSec = p[Keys.timeout] ?: 30,
            keepLogsDays = p[Keys.keepLogs] ?: 14,

            proxiesEnabled = p[Keys.proxiesEnabled] ?: false,
            proxiesText = p[Keys.proxiesText] ?: "",
            proxyStrategy = strategyOf(p[Keys.proxyStrategy]),
            proxyQuarantine = p[Keys.proxyQuarantine] ?: true,

            uaText = p[Keys.uaText] ?: "",
            autoUserAgent = p[Keys.autoUserAgent] ?: true,
            forceUserAgent = p[Keys.forceUserAgent] ?: false,

            devMaxIterations = p[Keys.devMaxIterations] ?: 5,
            adaptivePatching = p[Keys.adaptivePatching] ?: true,

            themeMode = p[Keys.themeMode] ?: "dark"
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setApiKey(value: String) = context.dataStore.edit { it[Keys.apiKey] = value.trim() }
    suspend fun setModel(value: String) = context.dataStore.edit { it[Keys.model] = value.trim() }
    suspend fun setTimeoutSec(value: Int) = context.dataStore.edit { it[Keys.timeout] = value.coerceIn(5, 180) }
    suspend fun setKeepLogsDays(value: Int) = context.dataStore.edit { it[Keys.keepLogs] = value.coerceIn(1, 365) }
    suspend fun resetApiKey() = context.dataStore.edit { it.remove(Keys.apiKey) }

    suspend fun setProxiesEnabled(value: Boolean) = context.dataStore.edit { it[Keys.proxiesEnabled] = value }
    suspend fun setProxiesText(value: String) = context.dataStore.edit { it[Keys.proxiesText] = value }
    suspend fun setProxyStrategy(value: RotationStrategy) =
        context.dataStore.edit { it[Keys.proxyStrategy] = value.name }
    suspend fun setProxyQuarantine(value: Boolean) = context.dataStore.edit { it[Keys.proxyQuarantine] = value }

    suspend fun setUaText(value: String) = context.dataStore.edit { it[Keys.uaText] = value }
    suspend fun setAutoUserAgent(value: Boolean) = context.dataStore.edit { it[Keys.autoUserAgent] = value }
    suspend fun setForceUserAgent(value: Boolean) = context.dataStore.edit { it[Keys.forceUserAgent] = value }

    suspend fun setDevMaxIterations(value: Int) =
        context.dataStore.edit { it[Keys.devMaxIterations] = value.coerceIn(2, 8) }
    suspend fun setAdaptivePatching(value: Boolean) = context.dataStore.edit { it[Keys.adaptivePatching] = value }

    suspend fun setThemeMode(value: String) = context.dataStore.edit {
        it[Keys.themeMode] = if (value in setOf("system", "dark", "light")) value else "dark"
    }

    private fun strategyOf(name: String?): RotationStrategy = when (name) {
        "RANDOM" -> RotationStrategy.RANDOM
        "STICKY" -> RotationStrategy.STICKY
        else -> RotationStrategy.ROUND_ROBIN
    }
}
