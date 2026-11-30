package com.netagent.ai.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MissionDao {
    @Query("SELECT * FROM missions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<MissionEntity>>

    @Query("SELECT * FROM missions WHERE id = :id")
    suspend fun byId(id: Long): MissionEntity?

    @Upsert
    suspend fun upsert(mission: MissionEntity): Long

    @Query("UPDATE missions SET lastRunAt = :ts, lastStatus = :status WHERE id = :id")
    suspend fun updateRunState(id: Long, ts: Long, status: String)

    @Query("DELETE FROM missions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM runs WHERE missionId = :id")
    suspend fun deleteRunsOf(id: Long)

    @Query("DELETE FROM attempt_logs WHERE missionId = :id")
    suspend fun deleteLogsOf(id: Long)

    @Query("SELECT COUNT(*) FROM missions")
    suspend fun count(): Int
}

@Dao
interface RunDao {
    @Insert
    suspend fun insert(run: RunEntity): Long

    @Update
    suspend fun update(run: RunEntity)

    @Query("SELECT * FROM runs WHERE id = :id")
    suspend fun byId(id: Long): RunEntity?

    @Query("SELECT * FROM runs ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 40): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs WHERE missionId = :missionId ORDER BY startedAt DESC LIMIT 1")
    fun observeLatestForMission(missionId: Long): Flow<RunEntity?>

    @Query("SELECT * FROM runs WHERE status = 'RUNNING' ORDER BY startedAt DESC")
    fun observeRunning(): Flow<List<RunEntity>>

    @Query("UPDATE runs SET status = :status, finishedAt = :ts, succeeded = :succeeded, failed = :failed, totalAttempts = :attempts, stopReason = :reason WHERE id = :id")
    suspend fun finish(id: Long, status: String, ts: Long, succeeded: Int, failed: Int, attempts: Int, reason: String)

    @Query("UPDATE runs SET totalTargets = :total, succeeded = :succeeded, failed = :failed, totalAttempts = :attempts WHERE id = :id")
    suspend fun updateProgress(id: Long, total: Int, succeeded: Int, failed: Int, attempts: Int)

    @Query("UPDATE runs SET patches = :patches WHERE id = :id")
    suspend fun updatePatches(id: Long, patches: Int)

    @Query("DELETE FROM runs WHERE startedAt < :cutoff")
    suspend fun purgeOlderThan(cutoff: Long)
}

@Dao
interface LogDao {
    @Insert
    suspend fun insert(log: AttemptLogEntity): Long

    @Query("UPDATE attempt_logs SET agentConsulted = :consulted, agentDecision = :decision, agentReason = :reason, agentModJson = :modJson, nextDelayMs = :delayMs WHERE id = :id")
    suspend fun updateDecision(id: Long, consulted: Boolean, decision: String, reason: String, modJson: String, delayMs: Long)

    @Query("SELECT * FROM attempt_logs WHERE runId = :runId ORDER BY id ASC")
    fun observeForRun(runId: Long): Flow<List<AttemptLogEntity>>

    @Query("SELECT * FROM attempt_logs WHERE runId = :runId ORDER BY id ASC")
    suspend fun forRun(runId: Long): List<AttemptLogEntity>

    @Query("SELECT * FROM attempt_logs WHERE missionId = :missionId AND runId != :currentRunId ORDER BY id DESC LIMIT :limit")
    suspend fun recentForMission(missionId: Long, currentRunId: Long, limit: Int): List<AttemptLogEntity>

    @Query("DELETE FROM attempt_logs WHERE timestamp < :cutoff")
    suspend fun purgeOlderThan(cutoff: Long): Int

    @Query("SELECT COUNT(*) FROM attempt_logs")
    suspend fun count(): Int
}
