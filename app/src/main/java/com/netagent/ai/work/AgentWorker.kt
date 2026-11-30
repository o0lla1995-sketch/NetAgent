package com.netagent.ai.work

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.netagent.ai.NetAgentApp
import com.netagent.ai.R
import com.netagent.ai.data.db.RunEntity
import com.netagent.ai.domain.engine.AgentEngine
import com.netagent.ai.domain.model.RunProgress

/**
 * Background continuity: the whole agent decision loop runs inside this
 * CoroutineWorker as a dataSync foreground service, so a mission keeps
 * running after the UI is closed.
 */
class AgentWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    private val missionId: Long get() = inputData.getLong(KEY_MISSION_ID, -1L)

    override suspend fun doWork(): Result {
        if (missionId <= 0) return Result.failure()

        val app = applicationContext as NetAgentApp
        val mission = app.db.missionDao().byId(missionId) ?: return Result.failure()

        val runId = app.db.runDao().insert(
            RunEntity(
                missionId = mission.id,
                missionName = mission.name,
                totalTargets = 0
            )
        )
        app.db.missionDao().updateRunState(mission.id, System.currentTimeMillis(), "RUNNING")

        return try {
            app.agentEngine.runMission(missionId, runId) { p ->
                setForeground(foregroundInfo(p))
            }
            Result.success(
                androidx.work.Data.Builder()
                    .putLong(KEY_RUN_ID, runId)
                    .putLong(KEY_MISSION_ID, missionId)
                    .build()
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Run is already marked CANCELLED by the engine.
            Result.success()
        } catch (e: Exception) {
            app.db.runDao().finish(
                runId, "FAILED", System.currentTimeMillis(), 0, 0, 0,
                "خطأ غير متوقع: ${e.message ?: e.javaClass.simpleName}"
            )
            Result.failure()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val name = inputData.getString(KEY_MISSION_NAME) ?: ""
        return buildForeground(
            applicationContext,
            missionId,
            applicationContext.getString(R.string.app_name),
            if (name.isBlank())
                applicationContext.getString(R.string.notif_phase_send)
            else name
        )
    }

    private fun foregroundInfo(p: RunProgress): ForegroundInfo = buildForeground(
        applicationContext,
        p.missionId,
        phaseLabel(p),
        "${p.missionName} · ${p.target} · ${attemptLabel(p)}"
    )

    private fun phaseLabel(p: RunProgress): String {
        val ctx = applicationContext
        val phase = when (p.phase) {
            AgentEngine.PHASE_SEND -> ctx.getString(R.string.notif_phase_send)
            AgentEngine.PHASE_ANALYZE -> ctx.getString(R.string.notif_phase_analyze)
            AgentEngine.PHASE_AGENT -> ctx.getString(R.string.notif_phase_agent)
            AgentEngine.PHASE_WAIT -> ctx.getString(R.string.notif_phase_wait)
            else -> ctx.getString(R.string.app_tagline)
        }
        return "[$phase] ${p.missionName}"
    }

    private fun attemptLabel(p: RunProgress): String =
        "${p.targetIndex}/${p.targetCount} · ${p.succeeded}✔ ${p.failed}✘"

    private fun buildForeground(
        context: Context,
        missionId: Long,
        title: String,
        text: String
    ): ForegroundInfo {
        val stopIntent = PendingIntent.getBroadcast(
            context,
            missionId.toInt(),
            Intent(context, StopRunReceiver::class.java)
                .setAction(StopRunReceiver.ACTION_STOP_RUN)
                .putExtra(StopRunReceiver.EXTRA_MISSION_ID, missionId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, NetAgentApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_agent)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .addAction(0, context.getString(R.string.notif_action_stop), stopIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(
                NOTIFICATION_ID + (missionId % 1000).toInt(),
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID + (missionId % 1000).toInt(), notification)
        }
    }

    companion object {
        const val KEY_MISSION_ID = "missionId"
        const val KEY_MISSION_NAME = "missionName"
        const val KEY_RUN_ID = "runId"
        const val NOTIFICATION_ID = 4201
    }
}
