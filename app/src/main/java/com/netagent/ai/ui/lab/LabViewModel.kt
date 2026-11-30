package com.netagent.ai.ui.lab

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netagent.ai.NetAgentApp
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.domain.agent.AgentProgrammer
import com.netagent.ai.domain.engine.CurlParser
import com.netagent.ai.domain.model.AgentConfig
import com.netagent.ai.domain.model.JsonCodecs
import com.netagent.ai.domain.model.RequestSpec
import com.netagent.ai.domain.model.RetryPolicy
import com.netagent.ai.domain.script.RuntimeFactory
import com.netagent.ai.work.RunScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LabState(
    val missionId: Long = 0,
    val name: String = "",
    val curl: String = "",
    val targets: String = "",
    val successHint: String = "",
    val running: Boolean = false,
    val steps: List<AgentProgrammer.DevStep> = emptyList(),
    val result: AgentProgrammer.DevResult? = null,
    val scriptDraft: String = "",
    val savedMissionId: Long? = null,
    val autoRun: Boolean = false,
    val error: String? = null
)

/**
 * The Lab hosts the AGENT-PROGRAMMER loop: the user supplies cURL + numbers
 * (+ optional success hint), the LLM writes/validates/live-tests/fixes the
 * mission code in front of the user, then the mission is saved (and can run).
 */
class LabViewModel(app: Application) : AndroidViewModel(app) {

    private val appCtx = app as NetAgentApp
    private val db = appCtx.db
    private val settings = appCtx.settings
    private val programmer = appCtx.agentProgrammer
    private val http = appCtx.httpExecutor

    private val _state = MutableStateFlow(LabState())
    val state: StateFlow<LabState> = _state

    /** AI consult layer availability (a Gemini key is configured). */
    val aiReady: StateFlow<Boolean> =
        settings.settings.map { it.aiReady }
            .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000), false)

    fun update(transform: (LabState) -> LabState) = _state.update(transform)

    /** Prefill when re-programming an existing mission (or the sample). */
    fun load(missionId: Long, curl: String = "", targets: String = "") {
        if (missionId <= 0) {
            if (curl.isNotBlank() || targets.isNotBlank()) {
                _state.update { it.copy(curl = curl, targets = targets) }
            }
            return
        }
        viewModelScope.launch {
            val m = db.missionDao().byId(missionId) ?: return@launch
            _state.update {
                it.copy(
                    missionId = m.id,
                    name = m.name,
                    curl = m.curlCommand,
                    targets = m.targets
                )
            }
        }
    }

    fun start() {
        val s = _state.value
        if (s.running) return
        if (s.curl.isBlank()) {
            _state.update { it.copy(error = "الصق أمر cURL أولاً") }
            return
        }
        val targetList = s.targets.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (targetList.isEmpty()) {
            _state.update { it.copy(error = "أدخل الأرقام/الأهداف — سطر لكل هدف") }
            return
        }
        _state.update { it.copy(running = true, steps = emptyList(), result = null, scriptDraft = "", error = null) }

        viewModelScope.launch {
            val current = settings.current()
            val runtime = RuntimeFactory.build(http, current)
            val result = programmer.develop(
                curl = s.curl.trim(),
                targets = targetList,
                successHint = s.successHint.trim(),
                settings = current,
                runtime = runtime
            ) { step ->
                _state.update { st -> st.copy(steps = st.steps + step) }
            }
            _state.update {
                it.copy(
                    running = false,
                    result = result,
                    scriptDraft = result.program?.script ?: ""
                )
            }
        }
    }

    fun editScript(text: String) = _state.update { it.copy(scriptDraft = text) }

    /** Persists the mission with the (possibly hand-edited) agent code. */
    fun save() {
        val s = _state.value
        val result = s.result
        val script = s.scriptDraft.ifBlank { result?.program?.script ?: "" }
        if (script.isBlank()) {
            _state.update { it.copy(error = "لا كود لحفظه — شغّل البرمجة أولاً") }
            return
        }
        viewModelScope.launch {
            val current = settings.current()
            val program = result?.program
            val name = s.name.ifBlank {
                program?.understanding?.take(40)?.ifBlank { "مهمة " + java.text.SimpleDateFormat("MM/dd HH:mm").format(java.util.Date()) }
                    ?: "مهمة بلا اسم"
            }
            val spec: RequestSpec = CurlParser.parse(s.curl.trim()).spec
                ?: RequestSpec(url = "", method = "GET")
            val existing = if (s.missionId > 0) db.missionDao().byId(s.missionId) else null
            with(JsonCodecs) {
                val id = db.missionDao().upsert(
                    MissionEntity(
                        id = if (s.missionId > 0) s.missionId else 0,
                        name = name.trim(),
                        curlCommand = s.curl.trim(),
                        requestJson = spec.toJson(),
                        targets = s.targets,
                        criteriaJson = (program?.criteria ?: com.netagent.ai.domain.model.SuccessCriteria()).toJson(),
                        retryJson = (program?.retry ?: RetryPolicy()).toJson(),
                        agentJson = AgentConfig(
                            enabled = true,
                            model = current.defaultModel
                        ).toJson(),
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        lastRunAt = existing?.lastRunAt ?: 0L,
                        lastStatus = existing?.lastStatus ?: "",
                        script = script,
                        understanding = program?.understanding ?: "",
                        devReport = buildDevReport(result)
                    )
                )
                val saved = db.missionDao().byId(id)
                if (saved != null && s.autoRun) {
                    RunScheduler.start(getApplication(), saved)
                }
                _state.update { it.copy(savedMissionId = id) }
            }
        }
    }

    fun dismissSaved() = _state.update { it.copy(savedMissionId = null) }
    fun dismissError() = _state.update { it.copy(error = null) }

    private fun buildDevReport(result: AgentProgrammer.DevResult?): String {
        if (result == null) return ""
        return buildString {
            appendLine("النتيجة: ${if (result.ok) "نجح الاختبار الحي" else "لم ينجح الاختبار الحي"}")
            appendLine("التكرارات: ${result.iterations}")
            appendLine("صلاحية الكود: ${if (result.scriptValid) "سليم" else "غير سليم"}")
            if (result.aiConsulted) appendLine("استُشار النموذج الذكي: نعم")
            result.aiError?.let { appendLine("ملاحظة النموذج: $it") }
            result.transportError?.let { appendLine("خطأ الاتصال: $it") }
        }
    }
}
