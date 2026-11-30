package com.netagent.ai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.netagent.ai.data.db.AppDatabase
import com.netagent.ai.data.prefs.SettingsRepository
import com.netagent.ai.data.remote.GeminiClient
import com.netagent.ai.data.remote.HttpExecutor
import com.netagent.ai.domain.agent.AgentProgrammer
import com.netagent.ai.domain.engine.AgentEngine

class NetAgentApp : Application() {

    lateinit var db: AppDatabase
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var httpExecutor: HttpExecutor
        private set
    lateinit var geminiClient: GeminiClient
        private set
    lateinit var agentEngine: AgentEngine
        private set
    lateinit var agentProgrammer: AgentProgrammer
        private set

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.get(this)
        settings = SettingsRepository(this)
        httpExecutor = HttpExecutor()
        geminiClient = GeminiClient()
        agentEngine = AgentEngine(db, httpExecutor, geminiClient, settings)
        agentProgrammer = AgentProgrammer(geminiClient)
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "agent_runs"

        fun engine(context: Context): AgentEngine =
            (context.applicationContext as NetAgentApp).agentEngine
    }
}
