package com.netagent.ai.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netagent.ai.NetAgentApp
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.domain.engine.CurlParser
import com.netagent.ai.domain.model.AgentConfig
import com.netagent.ai.domain.model.JsonCodecs
import com.netagent.ai.domain.model.KeyValuePair
import com.netagent.ai.domain.model.RequestSpec
import com.netagent.ai.domain.model.RetryPolicy
import com.netagent.ai.domain.model.SuccessCriteria
import com.netagent.ai.work.RunScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DashboardViewModel(app: Application) : AndroidViewModel(app) {

    private val db = (app as NetAgentApp).db

    val missions: StateFlow<List<MissionEntity>> =
        db.missionDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val runningMissions: StateFlow<Set<Long>> =
        db.runDao().observeRunning()
            .map { runs -> runs.map { it.missionId }.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun latestRuns(missionId: Long) = db.runDao().observeLatestForMission(missionId)

    fun runMission(mission: MissionEntity) = RunScheduler.start(getApplication(), mission)

    fun stopMission(missionId: Long) = RunScheduler.stop(getApplication(), missionId)

    fun deleteMission(mission: MissionEntity) {
        viewModelScope.launch {
            RunScheduler.stop(getApplication(), mission.id)
            db.missionDao().deleteLogsOf(mission.id)
            db.missionDao().deleteRunsOf(mission.id)
            db.missionDao().deleteById(mission.id)
        }
    }

    /** One-tap sample so a new user can see the agent loop immediately. */
    fun createSampleMission() {
        viewModelScope.launch {
            if (db.missionDao().count() > 0) return@launch
            val curl = SAMPLE_CURL
            val spec = CurlParser.parse(curl).spec ?: sampleSpec()
            with(JsonCodecs) {
                db.missionDao().upsert(
                    MissionEntity(
                        name = "مهمة نموذجية — httpbin",
                        curlCommand = curl,
                        requestJson = spec.toJson(),
                        targets = "0500000000\n0510000000\n0520000000",
                        criteriaJson = SuccessCriteria(
                            statusCodes = "200-299",
                            anyTexts = "\"phone\"\norigin"
                        ).toJson(),
                        retryJson = RetryPolicy().toJson(),
                        agentJson = AgentConfig().toJson()
                    )
                )
            }
        }
    }

    private fun sampleSpec(): RequestSpec = RequestSpec(
        method = "POST",
        url = "https://httpbin.org/post",
        headers = listOf(
            KeyValuePair("Content-Type", "application/json"),
            KeyValuePair("User-Agent", "NetAgent/1.0")
        ),
        body = """{"phone":"{{target}}"}"""
    )

    companion object {
        private const val SAMPLE_CURL =
            "curl -X POST \"https://httpbin.org/post\" -H \"Content-Type: application/json\" -H \"User-Agent: NetAgent/1.0\" -d '{\"phone\":\"{{target}}\"}'"
    }
}
