package com.netagent.ai.work

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.netagent.ai.data.db.MissionEntity

/** Enqueues / cancels agent runs as unique per-mission work. */
object RunScheduler {

    fun start(context: Context, mission: MissionEntity) {
        val request = OneTimeWorkRequestBuilder<AgentWorker>()
            .setInputData(
                Data.Builder()
                    .putLong(AgentWorker.KEY_MISSION_ID, mission.id)
                    .putString(AgentWorker.KEY_MISSION_NAME, mission.name)
                    .build()
            )
            .addTag("netagent_run")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(StopRunReceiver.uniqueName(mission.id), ExistingWorkPolicy.KEEP, request)
    }

    fun stop(context: Context, missionId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(StopRunReceiver.uniqueName(missionId))
    }
}
