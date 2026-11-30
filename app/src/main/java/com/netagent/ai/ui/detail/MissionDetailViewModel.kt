package com.netagent.ai.ui.detail

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netagent.ai.NetAgentApp
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.domain.model.AgentConfig
import com.netagent.ai.domain.model.JsonCodecs
import com.netagent.ai.domain.model.JsonRule
import com.netagent.ai.domain.model.RetryPolicy
import com.netagent.ai.domain.model.SuccessCriteria
import com.netagent.ai.domain.script.RuntimeFactory
import com.netagent.ai.domain.script.ScriptOutcome
import com.netagent.ai.work.RunScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DetailState(
    val missionId: Long = 0,
    val name: String = "",
    val targets: String = "",
    val script: String = "",
    val understanding: String = "",
    val statusCodes: String = "200-299",
    val anyTexts: String = "",
    val allTexts: String = "",
    val regex: String = "",
    val jsonRules: List<JsonRule> = emptyList(),
    val matchAll: Boolean = false,
    val perTarget: Int = 3,
    val globalAttempts: Int = 50,
    val stopFirst: Boolean = true,
    val initialDelayMs: Int = 2000,
    val maxDelayMs: Int = 45000,
    val backoff: Double = 1.8,
    val respectAgentDelay: Boolean = true,
    val agentEnabled: Boolean = true,
    val agentModel: String = "gemini-flash-lite-latest",
    val loaded: Boolean = false,
    val testing: Boolean = false,
    val testOutcome: ScriptOutcome? = null,
    val savedTick: Int = 0
)

/** View/edit one programmed mission: code, targets, criteria, budgets. */
class MissionDetailViewModel(app: Application) : AndroidViewModel(app) {

    private val appCtx = app as NetAgentApp
    private val db = appCtx.db
    private val http = appCtx.httpExecutor

    private val _state = MutableStateFlow(DetailState())
    val state: StateFlow<DetailState> = _state

    fun update(transform: (DetailState) -> DetailState) = _state.update(transform)

    fun load(missionId: Long) {
        if (missionId <= 0) return
        viewModelScope.launch {
            val m = db.missionDao().byId(missionId) ?: return@launch
            with(JsonCodecs) {
                val criteria = criteriaFromJson(m.criteriaJson)
                val policy = retryPolicyFromJson(m.retryJson)
                val agent = agentConfigFromJson(m.agentJson)
                _state.update {
                    it.copy(
                        missionId = m.id,
                        name = m.name,
                        targets = m.targets,
                        script = m.script,
                        understanding = m.understanding,
                        statusCodes = criteria.statusCodes,
                        anyTexts = criteria.anyTexts,
                        allTexts = criteria.allTexts,
                        regex = criteria.regex,
                        jsonRules = criteria.jsonRules,
                        matchAll = !criteria.isAnyAll,
                        perTarget = policy.maxAttemptsPerTarget,
                        globalAttempts = policy.maxAttemptsGlobal,
                        stopFirst = policy.stopOnFirstSuccess,
                        initialDelayMs = policy.initialDelayMs.toInt(),
                        maxDelayMs = policy.maxDelayMs.toInt(),
                        backoff = policy.backoffMultiplier,
                        respectAgentDelay = policy.respectAgentDelay,
                        agentEnabled = agent.enabled,
                        agentModel = agent.model,
                        loaded = true
                    )
                }
            }
        }
    }

    fun save() {
        val s = _state.value
        if (s.missionId <= 0) return
        viewModelScope.launch {
            val existing = db.missionDao().byId(s.missionId) ?: return@launch
            with(JsonCodecs) {
                db.missionDao().upsert(
                    existing.copy(
                        name = s.name.ifBlank { existing.name },
                        targets = s.targets,
                        script = s.script,
                        criteriaJson = buildCriteria().toJson(),
                        retryJson = buildPolicy().toJson(),
                        agentJson = AgentConfig(enabled = s.agentEnabled, model = s.agentModel).toJson()
                    )
                )
            }
            _state.update { it.copy(savedTick = it.savedTick + 1) }
        }
    }

    fun runMission() {
        val s = _state.value
        if (s.missionId <= 0) return
        viewModelScope.launch {
            save()
            val m = db.missionDao().byId(s.missionId) ?: return@launch
            RunScheduler.start(getApplication(), m)
        }
    }

    fun stopMission() = RunScheduler.stop(getApplication(), _state.value.missionId)

    fun quickTest() {
        val s = _state.value
        if (s.testing || s.script.isBlank()) return
        _state.update { it.copy(testing = true, testOutcome = null) }
        viewModelScope.launch {
            val settings = appCtx.settings.current()
            val runtime = RuntimeFactory.build(http, settings)
            val target = s.targets.lines().map { it.trim() }.filter { it.isNotEmpty() }.firstOrNull() ?: ""
            val outcome = withContext(Dispatchers.IO) {
                runtime.executeAttempt(s.script, target, 1, 1, "اختبار-سريع", httpBudget = 2)
            }
            _state.update { it.copy(testing = false, testOutcome = outcome) }
        }
    }

    fun dismissTest() = _state.update { it.copy(testOutcome = null, testing = false) }

    private fun buildCriteria(): SuccessCriteria = _state.value.let { s ->
        SuccessCriteria(
            statusCodes = s.statusCodes,
            anyTexts = s.anyTexts,
            allTexts = s.allTexts,
            regex = s.regex,
            jsonRules = s.jsonRules.filter { it.path.isNotBlank() },
            matchMode = if (s.matchAll) "ALL" else "ANY"
        )
    }

    private fun buildPolicy(): RetryPolicy = _state.value.let { s ->
        RetryPolicy(
            maxAttemptsPerTarget = s.perTarget.coerceAtLeast(1),
            maxAttemptsGlobal = s.globalAttempts.coerceAtLeast(1),
            stopOnFirstSuccess = s.stopFirst,
            applyLearnedSpec = true,
            initialDelayMs = s.initialDelayMs.toLong().coerceAtLeast(0),
            maxDelayMs = s.maxDelayMs.toLong().coerceAtLeast(1000),
            backoffMultiplier = s.backoff.coerceIn(1.0, 5.0),
            respectAgentDelay = s.respectAgentDelay
        )
    }
}
