package com.netagent.ai.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netagent.ai.NetAgentApp
import com.netagent.ai.data.pools.ProxyParser
import com.netagent.ai.data.pools.RotationStrategy
import com.netagent.ai.data.pools.UserAgentPool
import com.netagent.ai.data.prefs.AppSettings
import com.netagent.ai.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val appCtx = app as NetAgentApp
    private val settings = appCtx.settings
    private val db = appCtx.db

    val settingsState: StateFlow<AppSettings?> =
        settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val testing = MutableStateFlow(false)
    val testResult = MutableStateFlow<String?>(null)
    val proxyTesting = MutableStateFlow(false)
    val proxyTestResult = MutableStateFlow<String?>(null)
    val purgedCount = MutableStateFlow<Int?>(null)

    fun setApiKey(value: String) = viewModelScope.launch { settings.setApiKey(value) }
    fun setModel(value: String) = viewModelScope.launch { settings.setModel(value) }
    fun setTimeoutSec(value: Int) = viewModelScope.launch { settings.setTimeoutSec(value) }
    fun setKeepLogsDays(value: Int) = viewModelScope.launch { settings.setKeepLogsDays(value) }
    fun resetApiKey() = viewModelScope.launch { settings.resetApiKey() }

    fun setThemeMode(value: String) = viewModelScope.launch { settings.setThemeMode(value) }

    fun setProxiesEnabled(value: Boolean) = viewModelScope.launch { settings.setProxiesEnabled(value) }
    fun setProxiesText(value: String) = viewModelScope.launch { settings.setProxiesText(value) }
    fun setProxyStrategy(value: RotationStrategy) = viewModelScope.launch { settings.setProxyStrategy(value) }
    fun setProxyQuarantine(value: Boolean) = viewModelScope.launch { settings.setProxyQuarantine(value) }

    fun setUaText(value: String) = viewModelScope.launch { settings.setUaText(value) }
    fun setAutoUserAgent(value: Boolean) = viewModelScope.launch { settings.setAutoUserAgent(value) }
    fun setForceUserAgent(value: Boolean) = viewModelScope.launch { settings.setForceUserAgent(value) }
    fun fillDefaultUa() = viewModelScope.launch { settings.setUaText(UserAgentPool.BROWSER_DEFAULTS.joinToString("\n")) }

    fun setDevMaxIterations(value: Int) = viewModelScope.launch { settings.setDevMaxIterations(value) }
    fun setAdaptivePatching(value: Boolean) = viewModelScope.launch { settings.setAdaptivePatching(value) }

    fun proxyPreview(text: String): String {
        val entries = ProxyParser.parseAll(text)
        val bad = text.lines().map { it.trim() }.count { it.isNotEmpty() } - entries.size
        val http = entries.count { it.type == java.net.Proxy.Type.HTTP }
        val socks = entries.count { it.type == java.net.Proxy.Type.SOCKS }
        val auth = entries.count { it.user != null }
        return buildString {
            append("صالحة: ${entries.size}")
            if (bad > 0) append(" · غير مفهومة: $bad")
            if (http > 0) append(" · HTTP: $http")
            if (socks > 0) append(" · SOCKS: $socks")
            if (auth > 0) append(" · بمصادقة: $auth")
        }.ifBlank { "لا بروكسيات" }
    }

    /** Tests connectivity through the FIRST parsed proxy (GET httpbin.org/get). */
    fun testProxy() {
        if (proxyTesting.value) return
        val current = settingsState.value ?: return
        val first = ProxyParser.parseAll(current.proxiesText).firstOrNull()
        if (first == null) {
            proxyTestResult.value = "لا يوجد بروكسي صالح للاختبار"
            return
        }
        proxyTesting.value = true
        proxyTestResult.value = null
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                appCtx.httpExecutor.execute(
                    com.netagent.ai.domain.model.RequestSpec(
                        method = "GET",
                        url = "https://httpbin.org/get",
                        timeoutMs = 12_000
                    ),
                    first
                )
            }
            proxyTesting.value = false
            proxyTestResult.value = when {
                res.networkError != null -> "فشل عبر ${first.host}:${first.port}: ${res.networkError}"
                res.statusCode in 200..299 -> "يعمل ✔ (${first.host}:${first.port}) — HTTP ${res.statusCode} · زمن ${res.latencyMs} م.ث"
                else -> "وصل لكن رد غير متوقع: HTTP ${res.statusCode}"
            }
        }
    }

    /** Lightweight Gemini connectivity probe. */
    fun testConnection() {
        if (testing.value) return
        testing.value = true
        testResult.value = null
        viewModelScope.launch {
            val s = settings.current()
            val outcome = withContext(Dispatchers.IO) {
                appCtx.geminiClient.ping(s.defaultModel, s.geminiApiKey)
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
