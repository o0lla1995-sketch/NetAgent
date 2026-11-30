package com.netagent.ai.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netagent.ai.NetAgentApp
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.work.RunScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DashboardViewModel(app: Application) : AndroidViewModel(app) {

    private val db = (app as NetAgentApp).db
    private val settings = (app as NetAgentApp).settings

    val missions: StateFlow<List<MissionEntity>> =
        db.missionDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val runningMissions: StateFlow<Set<Long>> =
        db.runDao().observeRunning()
            .map { runs -> runs.map { it.missionId }.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    /** AI consult layer availability (a Gemini key is configured). */
    val aiReady: StateFlow<Boolean> =
        settings.settings.map { it.aiReady }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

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

    companion object {
        const val SAMPLE_CURL =
            "curl -X POST \"https://httpbin.org/post\" -H \"Content-Type: application/json\" -H \"User-Agent: NetAgent/3.0\" -d '{\"phone\":\"0500000000\"}'"
        const val SAMPLE_TARGETS = "0500000000\n0510000000\n0520000000"
    }
}
