package com.netagent.ai.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager

/** "Stop" action on the run notification -> cancels the agent loop. */
class StopRunReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_STOP_RUN) return
        val missionId = intent.getLongExtra(EXTRA_MISSION_ID, -1L)
        if (missionId > 0) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName(missionId))
        }
    }

    companion object {
        const val ACTION_STOP_RUN = "com.netagent.ai.action.STOP_RUN"
        const val EXTRA_MISSION_ID = "missionId"

        fun uniqueName(missionId: Long) = "netagent_mission_$missionId"
    }
}
