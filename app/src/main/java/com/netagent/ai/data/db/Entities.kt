package com.netagent.ai.data.db

import androidx.room.ColumnInfo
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
    val lastStatus: String = "",

    // v2: the agent-programmed mission code + its self-reported context
    @ColumnInfo(defaultValue = "") val script: String = "",
    @ColumnInfo(defaultValue = "") val understanding: String = "",
    @ColumnInfo(defaultValue = "") val devReport: String = ""
) {
    val isProgrammed: Boolean get() = script.isNotBlank()
}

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
    val stopReason: String = "",

    // v2: live code patches applied by the agent mid-run
    @ColumnInfo(defaultValue = "0") val patches: Int = 0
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

    // Effective request actually sent (script-reported snapshot)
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
    val agentDecision: String,   // SUCCESS | RETRY | FAIL | PATCH | —
    val agentReason: String,
    val agentModJson: String,
    val nextDelayMs: Long,

    // v2: script (agent code) error, empty when the code ran cleanly
    @ColumnInfo(defaultValue = "") val scriptError: String = ""
) {
    companion object {
        const val MAX_BODY_STORED = 16 * 1024
        fun truncateBody(body: String): String = if (body.length > MAX_BODY_STORED) {
            body.take(MAX_BODY_STORED) + "\n…[truncated]"
        } else body
    }
}
