package com.netagent.ai.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netagent.ai.NetAgentApp
import com.netagent.ai.data.prefs.AppSettings
import com.netagent.ai.data.prefs.SettingsRepository
import com.netagent.ai.data.remote.GeminiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = (app as NetAgentApp).settings
    private val db = (app as NetAgentApp).db
    private val gemini = (app as NetAgentApp).geminiClient

    val settingsState: StateFlow<AppSettings?> =
        settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val testing = MutableStateFlow(false)
    val testResult = MutableStateFlow<String?>(null)
    val purgedCount = MutableStateFlow<Int?>(null)

    fun setApiKey(value: String) = viewModelScope.launch { settings.setApiKey(value) }
    fun setModel(value: String) = viewModelScope.launch { settings.setModel(value) }
    fun setTimeoutSec(value: Int) = viewModelScope.launch { settings.setTimeoutSec(value) }
    fun setKeepLogsDays(value: Int) = viewModelScope.launch { settings.setKeepLogsDays(value) }
    fun resetApiKey() = viewModelScope.launch { settings.resetApiKey() }

    /** Runs a tiny Gemini call to validate key + model from the user's device. */
    fun testConnection() {
        if (testing.value) return
        testing.value = true
        testResult.value = null
        viewModelScope.launch {
            val s = settings.current()
            val outcome = withContext(Dispatchers.IO) {
                gemini.ping(s.defaultModel, s.geminiApiKey)
            }
            testing.value = false
            testResult.value = when {
                outcome.error != null -> "فشل الاتصال: ${outcome.error}"
                outcome.advice != null -> "الاتصال يعمل — رد النموذج: ${outcome.raw.take(80)}"
                else -> "وصل رد غير JSON: ${outcome.raw.take(120).ifBlank { "(فارغ)" }}"
            }
        }
    }

    fun purgeOldLogs() {
        viewModelScope.launch {
            val s = settings.current()
            val cutoff = System.currentTimeMillis() - s.keepLogsDays * 24L * 3600_000L
            purgedCount.value = db.logDao().purgeOlderThan(cutoff)
        }
    }

    fun dismissPurge() { purgedCount.value = null }

    companion object {
        val BUILT_IN_KEY = SettingsRepository.BUILT_IN_API_KEY
    }
}
