package com.netagent.ai.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "missions")
data class MissionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val curlCommand: String = "",
    val requestJson: String,
    val targets: String = "",
    val criteriaJson: String,
    val retryJson: String,
    val agentJson: String,
    val createdAt: Long = System.currentTimeMillis(),
    val lastRunAt: Long = 0L,
    val lastStatus: String = ""
)

@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val missionId: Long,
    val missionName: String,
    val startedAt: Long = System.currentTimeMillis(),
    val finishedAt: Long = 0L,
    val status: String = "RUNNING",
    val totalTargets: Int = 0,
    val succeeded: Int = 0,
    val failed: Int = 0,
    val totalAttempts: Int = 0,
    val stopReason: String = ""
)

@Entity(
    tableName = "attempt_logs",
    indices = [Index("runId"), Index("missionId"), Index("timestamp")]
)
data class AttemptLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runId: Long,
    val missionId: Long,
    val target: String,
    val attemptNo: Int,
    val timestamp: Long = System.currentTimeMillis(),

    // Effective request actually sent (after substitution + agent modifications)
    val method: String,
    val url: String,
    val requestHeaders: String,
    val requestBody: String,

    // Response
    val statusCode: Int,
    val responseHeaders: String,
    val responseBody: String,
    val networkError: String,
    val latencyMs: Long,

    // Local success verification
    val criteriaPassed: Boolean,
    val criteriaSummary: String,

    // Agent decision loop
    val agentConsulted: Boolean,
    val agentDecision: String,   // SUCCESS | RETRY | FAIL | LOCAL_FALLBACK | —
    val agentReason: String,
    val agentModJson: String,
    val nextDelayMs: Long
) {
    companion object {
        const val MAX_BODY_STORED = 16 * 1024
        fun truncateBody(body: String): String = if (body.length > MAX_BODY_STORED) {
            body.take(MAX_BODY_STORED) + "\n…[truncated]"
        } else body
    }
}
