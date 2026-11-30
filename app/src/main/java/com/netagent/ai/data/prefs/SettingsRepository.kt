package com.netagent.ai.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "netagent_settings")

data class AppSettings(
    val geminiApiKey: String,
    val defaultModel: String,
    val defaultTimeoutSec: Int,
    val keepLogsDays: Int
)

/**
 * App settings persisted with DataStore. The Gemini key ships built-in
 * (per request) and stays fully editable at runtime.
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val apiKey = stringPreferencesKey("gemini_api_key")
        val model = stringPreferencesKey("default_model")
        val timeout = intPreferencesKey("default_timeout_sec")
        val keepLogs = intPreferencesKey("keep_logs_days")
    }

    companion object {
        const val BUILT_IN_API_KEY = "AIzaSyCqIAzSt8cl6vBdThOsIa_y0xQ29uVnO78"
        const val BUILT_IN_MODEL = "gemini-flash-lite-latest"
        val DEFAULTS = AppSettings(
            geminiApiKey = BUILT_IN_API_KEY,
            defaultModel = BUILT_IN_MODEL,
            defaultTimeoutSec = 30,
            keepLogsDays = 14
        )
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            geminiApiKey = p[Keys.apiKey] ?: BUILT_IN_API_KEY,
            defaultModel = p[Keys.model] ?: BUILT_IN_MODEL,
            defaultTimeoutSec = p[Keys.timeout] ?: 30,
            keepLogsDays = p[Keys.keepLogs] ?: 14
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setApiKey(value: String) = context.dataStore.edit { it[Keys.apiKey] = value.trim() }
    suspend fun setModel(value: String) = context.dataStore.edit { it[Keys.model] = value.trim() }
    suspend fun setTimeoutSec(value: Int) = context.dataStore.edit { it[Keys.timeout] = value.coerceIn(5, 180) }
    suspend fun setKeepLogsDays(value: Int) = context.dataStore.edit { it[Keys.keepLogs] = value.coerceIn(1, 365) }
    suspend fun resetApiKey() = context.dataStore.edit { it.remove(Keys.apiKey) }
}
