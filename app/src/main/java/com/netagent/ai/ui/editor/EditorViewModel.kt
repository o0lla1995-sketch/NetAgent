package com.netagent.ai.ui.editor

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netagent.ai.NetAgentApp
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.data.prefs.SettingsRepository
import com.netagent.ai.domain.engine.CriteriaMatcher
import com.netagent.ai.domain.engine.CurlParser
import com.netagent.ai.domain.engine.TargetSubstitution
import com.netagent.ai.domain.model.AgentConfig
import com.netagent.ai.domain.model.CriteriaResult
import com.netagent.ai.domain.model.HttpResult
import com.netagent.ai.domain.model.JsonCodecs
import com.netagent.ai.domain.model.JsonRule
import com.netagent.ai.domain.model.KeyValuePair
import com.netagent.ai.domain.model.RequestSpec
import com.netagent.ai.domain.model.RetryPolicy
import com.netagent.ai.domain.model.SuccessCriteria
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Editable mirror of one mission, kept as plain strings for direct binding. */
data class EditorState(
    val name: String = "",
    val curlText: String = "",
    val method: String = "POST",
    val url: String = "",
    val headers: List<KeyValuePair> = listOf(KeyValuePair("Content-Type", "application/json")),
    val body: String = "",
    val targets: String = "",
    val statusCodes: String = "200-299",
    val anyTexts: String = "",
    val allTexts: String = "",
    val regex: String = "",
    val jsonRules: List<JsonRule> = emptyList(),
    val matchAll: Boolean = false,
    val perTarget: Int = 3,
    val globalAttempts: Int = 50,
    val stopFirst: Boolean = true,
    val learnSpec: Boolean = true,
    val initialDelayMs: Int = 2000,
    val maxDelayMs: Int = 45000,
    val backoff: Double = 1.8,
    val respectAgentDelay: Boolean = true,
    val agentEnabled: Boolean = true,
    val agentModel: String = "gemini-flash-lite-latest",
    val timeoutSec: Int = 30,
    val followRedirects: Boolean = true,
    val insecureTls: Boolean = false,
    val parseWarnings: List<String> = emptyList(),
    val converted: Boolean = false,
    val convertFailed: Boolean = false,
    val validationError: String? = null,
    val savedId: Long? = null,
    val testing: Boolean = false,
    val testResult: TestResult? = null
) {
    val targetList: List<String>
        get() = targets.lines().map { it.trim() }.filter { it.isNotEmpty() }
}

data class TestResult(
    val http: HttpResult,
    val criteria: CriteriaResult
)

class EditorViewModel(app: Application) : AndroidViewModel(app) {

    private val db = (app as NetAgentApp).db
    private val settings: SettingsRepository = (app as NetAgentApp).settings

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state

    fun load(missionId: Long) {
        if (missionId <= 0) {
            viewModelScope.launch {
                val s = settings.current()
                _state.update {
                    it.copy(agentModel = s.defaultModel, timeoutSec = s.defaultTimeoutSec)
                }
            }
            return
        }
        viewModelScope.launch {
            val m = db.missionDao().byId(missionId) ?: return@launch
            with(JsonCodecs) {
                val spec = requestSpecFromJson(m.requestJson)
                val criteria = criteriaFromJson(m.criteriaJson)
                val policy = retryPolicyFromJson(m.retryJson)
                val agent = agentConfigFromJson(m.agentJson)
                _state.update {
                    it.copy(
                        name = m.name,
                        curlText = m.curlCommand,
                        method = spec.method,
                        url = spec.url,
                        headers = spec.headers,
                        body = spec.body ?: "",
                        targets = m.targets,
                        statusCodes = criteria.statusCodes,
                        anyTexts = criteria.anyTexts,
                        allTexts = criteria.allTexts,
                        regex = criteria.regex,
                        jsonRules = criteria.jsonRules,
                        matchAll = !criteria.isAnyAll,
                        perTarget = policy.maxAttemptsPerTarget,
                        globalAttempts = policy.maxAttemptsGlobal,
                        stopFirst = policy.stopOnFirstSuccess,
                        learnSpec = policy.applyLearnedSpec,
                        initialDelayMs = policy.initialDelayMs.toInt(),
                        maxDelayMs = policy.maxDelayMs.toInt(),
                        backoff = policy.backoffMultiplier,
                        respectAgentDelay = policy.respectAgentDelay,
                        agentEnabled = agent.enabled,
                        agentModel = agent.model,
                        timeoutSec = (spec.timeoutMs / 1000).toInt(),
                        followRedirects = spec.followRedirects,
                        insecureTls = spec.insecureTls
                    )
                }
            }
        }
    }

    fun update(transform: (EditorState) -> EditorState) = _state.update(transform)

    /** Smart cURL conversion -> request fields, then the agent/user can tweak. */
    fun importCurl() {
        val parsed = CurlParser.parse(_state.value.curlText)
        if (parsed.spec == null) {
            _state.update { it.copy(convertFailed = true, converted = false, parseWarnings = parsed.warnings) }
            return
        }
        val spec = parsed.spec
        _state.update {
            it.copy(
                convertFailed = false,
                converted = true,
                parseWarnings = parsed.warnings,
                method = spec.method,
                url = spec.url,
                headers = spec.headers,
                body = spec.body ?: "",
                timeoutSec = (spec.timeoutMs / 1000).toInt(),
                followRedirects = spec.followRedirects,
                insecureTls = spec.insecureTls
            )
        }
    }

    fun buildSpec(): RequestSpec = _state.value.let { s ->
        RequestSpec(
            method = s.method,
            url = s.url.trim(),
            headers = s.headers.filter { it.key.isNotBlank() },
            body = s.body.ifBlank { null },
            timeoutMs = s.timeoutSec.coerceAtLeast(5) * 1000L,
            followRedirects = s.followRedirects,
            insecureTls = s.insecureTls
        )
    }

    fun buildCriteria(): SuccessCriteria = _state.value.let { s ->
        SuccessCriteria(
            statusCodes = s.statusCodes,
            anyTexts = s.anyTexts,
            allTexts = s.allTexts,
            regex = s.regex,
            jsonRules = s.jsonRules.filter { it.path.isNotBlank() },
            matchMode = if (s.matchAll) "ALL" else "ANY"
        )
    }

    fun buildPolicy(): RetryPolicy = _state.value.let { s ->
        RetryPolicy(
            maxAttemptsPerTarget = s.perTarget.coerceAtLeast(1),
            maxAttemptsGlobal = s.globalAttempts.coerceAtLeast(1),
            stopOnFirstSuccess = s.stopFirst,
            applyLearnedSpec = s.learnSpec,
            initialDelayMs = s.initialDelayMs.toLong().coerceAtLeast(0),
            maxDelayMs = s.maxDelayMs.toLong().coerceAtLeast(1000),
            backoffMultiplier = s.backoff.coerceIn(1.0, 5.0),
            respectAgentDelay = s.respectAgentDelay
        )
    }

    fun buildAgentConfig(): AgentConfig = _state.value.let { s ->
        AgentConfig(enabled = s.agentEnabled, model = s.agentModel.ifBlank { SettingsRepository.BUILT_IN_MODEL })
    }

    /** Persists the mission; returns the row id through state.savedId. */
    fun save(missionId: Long) {
        val s = _state.value
        val error = when {
            s.name.isBlank() -> "أدخل اسم المهمة"
            !s.url.trim().startsWith("http") -> "أدخل رابطاً صحيحاً (http/https)"
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(validationError = error) }
            return
        }
        viewModelScope.launch {
            val existing = if (missionId > 0) db.missionDao().byId(missionId) else null
            with(JsonCodecs) {
                val id = db.missionDao().upsert(
                    MissionEntity(
                        id = if (missionId > 0) missionId else 0,
                        name = s.name.trim(),
                        curlCommand = s.curlText.trim(),
                        requestJson = buildSpec().toJson(),
                        targets = s.targets,
                        criteriaJson = buildCriteria().toJson(),
                        retryJson = buildPolicy().toJson(),
                        agentJson = buildAgentConfig().toJson(),
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        lastRunAt = existing?.lastRunAt ?: 0L,
                        lastStatus = existing?.lastStatus ?: ""
                    )
                )
                _state.update { it.copy(validationError = null, savedId = id) }
            }
        }
    }

    /**
     * Quick local test: ONE attempt against the first target, no agent —
     * shows exactly what the criteria matcher will decide.
     */
    fun quickTest() {
        if (_state.value.testing) return
        _state.update { it.copy(testing = true, testResult = null) }
        viewModelScope.launch {
            val spec = buildSpec()
            val criteria = buildCriteria()
            val target = _state.value.targetList.firstOrNull() ?: ""
            val effective = TargetSubstitution.spec(spec, target)
            val result = withContext(Dispatchers.IO) {
                (getApplication<Application>() as NetAgentApp).httpExecutor.execute(effective)
            }
            val verdict = CriteriaMatcher.evaluate(result, criteria)
            _state.update { it.copy(testing = false, testResult = TestResult(result, verdict)) }
        }
    }

    fun dismissTest() = _state.update { it.copy(testResult = null, testing = false) }
    fun dismissSaved() = _state.update { it.copy(savedId = null) }
    fun dismissError() = _state.update { it.copy(validationError = null) }
}
