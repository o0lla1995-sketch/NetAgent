package com.netagent.ai.domain.engine

import com.netagent.ai.data.db.AppDatabase
import com.netagent.ai.data.db.AttemptLogEntity
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.data.db.RunEntity
import com.netagent.ai.data.prefs.SettingsRepository
import com.netagent.ai.data.remote.GeminiClient
import com.netagent.ai.data.remote.HttpExecutor
import com.netagent.ai.domain.agent.AgentProgrammer
import com.netagent.ai.domain.model.HttpResult
import com.netagent.ai.domain.model.JsonCodecs.agentConfigFromJson
import com.netagent.ai.domain.model.JsonCodecs.criteriaFromJson
import com.netagent.ai.domain.model.JsonCodecs.retryPolicyFromJson
import com.netagent.ai.domain.model.RunProgress
import com.netagent.ai.domain.model.RunSummary
import com.netagent.ai.domain.script.RuntimeFactory
import com.netagent.ai.domain.script.ScriptCheck
import com.netagent.ai.domain.script.ScriptOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.random.Random

/**
 * THE EXECUTION ENGINE (v2 — script-driven).
 *
 * The mission IS the agent-written JavaScript. This engine owns the operational
 * envelope: target loop, per-target + global budgets, backoff, stop conditions,
 * full logging and live progress — and consults the agent-programmer for a
 * hot patch when the code keeps failing mid-run.
 */
class AgentEngine(
    private val db: AppDatabase,
    private val http: HttpExecutor,
    private val gemini: GeminiClient,
    private val settings: SettingsRepository
) {

    private val programmer = AgentProgrammer(gemini)

    suspend fun runMission(
        missionId: Long,
        runId: Long,
        progress: suspend (RunProgress) -> Unit
    ): RunSummary {
        val mission = db.missionDao().byId(missionId)
            ?: return RunSummary(runId, 0, 0, 0, 0, "MISSION_MISSING", "FAILED")

        if (mission.script.isBlank()) {
            db.logDao().insert(
                AttemptLogEntity(
                    runId = runId, missionId = missionId, target = "—", attemptNo = 1,
                    method = "—", url = "", requestHeaders = "", requestBody = "",
                    statusCode = -1, responseHeaders = "", responseBody = "",
                    networkError = "المهمة غير مبرمجة — افتح المختبر لدع الوكيل يكتب الكود",
                    latencyMs = 0, criteriaPassed = false, criteriaSummary = "لا كود",
                    agentConsulted = false, agentDecision = "FAIL", agentReason = "missing script",
                    agentModJson = "", nextDelayMs = 0
                )
            )
            db.runDao().finish(runId, "FAILED", System.currentTimeMillis(), 0, 0, 0, "UNPROGRAMMED")
            db.missionDao().updateRunState(missionId, System.currentTimeMillis(), "FAILED")
            return RunSummary(runId, 0, 0, 0, 0, "UNPROGRAMMED", "FAILED")
        }

        val appSettings = settings.current()
        val runtime = RuntimeFactory.build(http, appSettings)
        val criteria = criteriaFromJson(mission.criteriaJson)
        val policy = retryPolicyFromJson(mission.retryJson)
        val agentConfig = agentConfigFromJson(mission.agentJson)

        val targets = mission.targets.lines().map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf("") }
        db.runDao().updateProgress(runId, targets.size, 0, 0, 0)

        var script = mission.script
        var globalAttempts = 0
        var succeeded = 0
        var failed = 0
        var stopReason = ""
        var failureStreak = 0
        var patches = 0
        var lastDecision = ""

        suspend fun report(idx: Int, target: String, attempt: Int, phase: String) {
            progress(
                RunProgress(
                    missionId = missionId, runId = runId, missionName = mission.name,
                    targetIndex = idx + 1, targetCount = targets.size,
                    target = target.ifBlank { "—" }, attempt = attempt,
                    maxAttempts = policy.maxAttemptsPerTarget,
                    succeeded = succeeded, failed = failed,
                    phase = phase, lastDecision = lastDecision
                )
            )
        }

        try {
            targetLoop@ for ((idx, target) in targets.withIndex()) {
                var targetSuccess = false

                attemptLoop@ for (attempt in 1..policy.maxAttemptsPerTarget) {
                    globalAttempts++
                    if (globalAttempts > policy.maxAttemptsGlobal) {
                        stopReason = "GLOBAL_BUDGET"
                        break@targetLoop
                    }

                    report(idx, target, attempt, PHASE_SEND)
                    val outcome = withContext(Dispatchers.IO) {
                        runtime.executeAttempt(
                            script, target, attempt, policy.maxAttemptsPerTarget, mission.name
                        )
                    }
                    report(idx, target, attempt, PHASE_ANALYZE)

                    // Engine cross-check with the agent-defined structured criteria.
                    val cross = CriteriaMatcher.evaluate(outcome.toHttpResult(), criteria)
                    val decision = outcome.normalizedAction
                    val conflict = decision == "SUCCESS" && !cross.passed && criteriaHasContent(criteria)

                    val checks = (outcome.checks.ifEmpty {
                        cross.checks.map { ScriptCheck(it.label, it.passed) }
                    })
                    val summary = (if (checks.isNotEmpty()) checks.joinToString(" | ") {
                        (if (it.passed) "✔" else "✘") + " " + it.label
                    } else CriteriaMatcher.summaryOf(cross))

                    // Phase 1 of the log: raw attempt before any decision annotation.
                    val reasonBase = buildString {
                        append(outcome.reason)
                        if (outcome.hasScriptError) append(" · خطأ كود: ").append(outcome.scriptError.take(200))
                        if (outcome.logLines.isNotEmpty()) append(" · LOG: ").append(outcome.logLines.take(5).joinToString(" ⟂ "))
                        if (conflict) append(" · ⚠ تعارض: الكود قال نجاحاً والمعايير المعرّفة رفضت")
                    }
                    val logId = db.logDao().insert(
                        AttemptLogEntity(
                            runId = runId, missionId = missionId,
                            target = target, attemptNo = attempt,
                            method = outcome.request?.method ?: "—",
                            url = outcome.request?.url ?: "",
                            requestHeaders = outcome.request?.headersJson ?: "",
                            requestBody = outcome.request?.body ?: "",
                            statusCode = outcome.statusCode,
                            responseHeaders = outcome.responseHeadersJson,
                            responseBody = AttemptLogEntity.truncateBody(outcome.responseBody),
                            networkError = if (outcome.statusCode <= 0) "خطأ نقل/تنفيذ" else "",
                            latencyMs = 0,
                            criteriaPassed = decision == "SUCCESS" && !conflict,
                            criteriaSummary = summary,
                            agentConsulted = false, agentDecision = "", agentReason = reasonBase,
                            agentModJson = "", nextDelayMs = 0,
                            scriptError = outcome.scriptError.take(800)
                        )
                    )

                    when (decision) {
                        "SUCCESS" -> {
                            lastDecision = "SUCCESS"
                            succeeded++
                            targetSuccess = true
                            failureStreak = 0
                            db.logDao().updateDecision(logId, false, "SUCCESS", reasonBase, "", 0)
                            db.runDao().updateProgress(runId, targets.size, succeeded, failed, globalAttempts)
                            report(idx, target, attempt, PHASE_DONE)
                            if (policy.stopOnFirstSuccess) {
                                stopReason = "FIRST_SUCCESS"
                                break@targetLoop
                            }
                            break@attemptLoop
                        }
                        "FAIL" -> {
                            lastDecision = "FAIL"
                            failureStreak++
                            db.logDao().updateDecision(logId, false, "FAIL", reasonBase, "", 0)
                            break@attemptLoop
                        }
                        else -> { // RETRY
                            lastDecision = "RETRY"
                            failureStreak++
                            var nextDelayMs = 0L
                            var patched = false

                            // ---- adaptive hot-patch by the agent-programmer ----
                            if (appSettings.adaptivePatching && agentConfig.enabled &&
                                failureStreak >= PATCH_STREAK && patches < MAX_PATCHES
                            ) {
                                report(idx, target, attempt, PHASE_AGENT)
                                val recent = db.logDao().forRun(runId)
                                    .filter { it.target == target }
                                    .takeLast(3)
                                    .joinToString("\n") { l ->
                                        "attempt ${l.attemptNo}: HTTP ${l.statusCode} — ${l.agentReason.take(140)}"
                                    }
                                val advice = programmer.consultPatch(
                                    appSettings.copy(defaultModel = agentConfig.model),
                                    script,
                                    recent.ifBlank { "no details" },
                                    "succeeded=$succeeded failed=$failed attempts=$globalAttempts streak=$failureStreak"
                                )
                                if (advice?.action == "STOP") {
                                    db.logDao().updateDecision(
                                        logId, true, "FAIL",
                                        "الوكيل أمر بالتوقف: ${advice.reason}", "", 0
                                    )
                                    stopReason = "AGENT_STOP"
                                    break@targetLoop
                                }
                                if (advice?.action == "PATCH" && advice.script != null) {
                                    try {
                                        runtime.validate(advice.script)
                                        script = advice.script
                                        patches++
                                        db.runDao().updatePatches(runId, patches)
                                        patched = true
                                        db.logDao().insert(
                                            AttemptLogEntity(
                                                runId = runId, missionId = missionId,
                                                target = target, attemptNo = attempt,
                                                method = "CODE-PATCH", url = "live-patch #$patches",
                                                requestHeaders = "", requestBody = advice.script.take(4000),
                                                statusCode = -1, responseHeaders = "", responseBody = "",
                                                networkError = "", latencyMs = 0,
                                                criteriaPassed = false,
                                                criteriaSummary = "الوكيل طوّر الكود أثناء التشغيل",
                                                agentConsulted = true, agentDecision = "PATCH",
                                                agentReason = advice.reason, agentModJson = "", nextDelayMs = 0
                                            )
                                        )
                                    } catch (e: Exception) {
                                        db.logDao().updateDecision(
                                            logId, true, "RETRY",
                                            "فشل ترقيع حي (كود غير سليم) — الاستمرار بالكود الحالي", "", 0
                                        )
                                    }
                                }
                            }

                            nextDelayMs = if (outcome.nextDelayMs != null && policy.respectAgentDelay) {
                                outcome.nextDelayMs!!.coerceIn(0, policy.maxDelayMs)
                            } else backoffMs(policy, attempt)
                            db.logDao().updateDecision(
                                logId, !patched, if (patched) "PATCH" else "RETRY", reasonBase, "", nextDelayMs
                            )
                            report(idx, target, attempt, PHASE_WAIT)
                            if (attempt < policy.maxAttemptsPerTarget) {
                                delay(nextDelayMs.coerceIn(0, 120_000))
                            }
                        }
                    }
                } // attemptLoop

                if (!targetSuccess) {
                    failed++
                    db.runDao().updateProgress(runId, targets.size, succeeded, failed, globalAttempts)
                }
            } // targetLoop
        } catch (e: CancellationException) {
            finishRun(runId, mission, succeeded, failed, globalAttempts, "CANCELLED", "تم الإيقاف بواسطة المستخدم", patches)
            throw e
        }

        val finalStatus = when {
            succeeded > 0 && stopReason == "FIRST_SUCCESS" -> "SUCCESS"
            succeeded == targets.size -> "SUCCESS"
            succeeded > 0 -> "PARTIAL"
            else -> "FAILED"
        }
        finishRun(runId, mission, succeeded, failed, globalAttempts, finalStatus, stopReason, patches)
        return RunSummary(
            runId = runId, totalTargets = targets.size, succeeded = succeeded, failed = failed,
            totalAttempts = globalAttempts, stopReason = stopReason, finalStatus = finalStatus
        )
    }

    private fun ScriptOutcome.toHttpResult(): HttpResult = HttpResult(
        statusCode = statusCode,
        headers = emptyMap(),
        body = responseBody,
        networkError = if (statusCode <= 0) "transport/execution error" else null,
        latencyMs = 0
    )

    private fun criteriaHasContent(c: com.netagent.ai.domain.model.SuccessCriteria): Boolean =
        c.anyTexts.isNotBlank() || c.allTexts.isNotBlank() || c.regex.isNotBlank() || c.jsonRules.isNotEmpty()

    private fun backoffMs(policy: com.netagent.ai.domain.model.RetryPolicy, attempt: Int): Long {
        val base = policy.initialDelayMs *
            Math.pow(policy.backoffMultiplier, (attempt - 1).coerceAtLeast(0).toDouble())
        val jitter = 1.0 + Random.nextDouble(-0.1, 0.1)
        return (base * jitter).toLong().coerceIn(policy.initialDelayMs, policy.maxDelayMs)
    }

    private suspend fun finishRun(
        runId: Long,
        mission: MissionEntity,
        succeeded: Int,
        failed: Int,
        attempts: Int,
        status: String,
        reason: String,
        patches: Int
    ) {
        db.runDao().finish(runId, status, System.currentTimeMillis(), succeeded, failed, attempts, reason)
        db.runDao().updatePatches(runId, patches)
        db.missionDao().updateRunState(mission.id, System.currentTimeMillis(), status)
    }

    companion object {
        const val PHASE_SEND = "send"
        const val PHASE_ANALYZE = "analyze"
        const val PHASE_AGENT = "agent"
        const val PHASE_WAIT = "wait"
        const val PHASE_DONE = "done"
        private const val PATCH_STREAK = 3
        private const val MAX_PATCHES = 2
    }
}
