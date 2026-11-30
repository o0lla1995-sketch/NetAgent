package com.netagent.ai.domain.engine

import com.netagent.ai.data.db.AppDatabase
import com.netagent.ai.data.db.AttemptLogEntity
import com.netagent.ai.data.db.MissionEntity
import com.netagent.ai.data.db.RunEntity
import com.netagent.ai.data.prefs.SettingsRepository
import com.netagent.ai.data.remote.GeminiClient
import com.netagent.ai.data.remote.HttpExecutor
import com.netagent.ai.domain.model.AgentAdvice
import com.netagent.ai.domain.model.JsonCodecs.agentConfigFromJson
import com.netagent.ai.domain.model.JsonCodecs.criteriaFromJson
import com.netagent.ai.domain.model.JsonCodecs.modsToSummaryJson
import com.netagent.ai.domain.model.JsonCodecs.requestSpecFromJson
import com.netagent.ai.domain.model.JsonCodecs.retryPolicyFromJson
import com.netagent.ai.domain.model.RequestMods
import com.netagent.ai.domain.model.RequestSpec
import com.netagent.ai.domain.model.RunProgress
import com.netagent.ai.domain.model.RunSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.min
import kotlin.random.Random

/**
 * THE DECISION LOOP.
 *
 * For every target:  build request -> send -> verify criteria LOCALLY ->
 * on failure consult Gemini (full context) -> apply concrete modifications ->
 * wait -> retry. Local criteria are the final authority on success; the agent
 * can only steer HOW the next attempt is shaped (and may declare an early FAIL).
 */
class AgentEngine(
    private val db: AppDatabase,
    private val http: HttpExecutor,
    private val gemini: GeminiClient,
    private val settings: SettingsRepository
) {

    suspend fun runMission(
        missionId: Long,
        runId: Long,
        progress: suspend (RunProgress) -> Unit
    ): RunSummary {
        val mission = db.missionDao().byId(missionId)
            ?: return RunSummary(runId, 0, 0, 0, 0, "MISSION_MISSING", "FAILED")
        val template = requestSpecFromJson(mission.requestJson)
        val criteria = criteriaFromJson(mission.criteriaJson)
        val policy = retryPolicyFromJson(mission.retryJson)
        val agentConfig = agentConfigFromJson(mission.agentJson)
        val appSettings = settings.current()

        val targets = mission.targets.lines().map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf("") } // no targets: run the template once as-is
        db.runDao().updateProgress(runId, targets.size, 0, 0, 0)

        var globalAttempts = 0
        var succeeded = 0
        var failed = 0
        var stopReason = ""
        var learnedSpec: RequestSpec? = null   // spec of the first SUCCESS (pre-substitution)
        var lastDecision = ""

        suspend fun report(idx: Int, target: String, attempt: Int, phase: String) {
            progress(
                RunProgress(
                    missionId = missionId,
                    runId = runId,
                    missionName = mission.name,
                    targetIndex = idx + 1,
                    targetCount = targets.size,
                    target = target.ifBlank { "—" },
                    attempt = attempt,
                    maxAttempts = policy.maxAttemptsPerTarget,
                    succeeded = succeeded,
                    failed = failed,
                    phase = phase,
                    lastDecision = lastDecision
                )
            )
        }

        try {
            targetLoop@ for ((idx, target) in targets.withIndex()) {
                var working = (learnedSpec?.takeIf { policy.applyLearnedSpec } ?: template).deepCopy()

                attemptLoop@ for (attempt in 1..policy.maxAttemptsPerTarget) {
                    globalAttempts++
                    if (globalAttempts > policy.maxAttemptsGlobal) {
                        stopReason = "GLOBAL_BUDGET"
                        break@targetLoop
                    }

                    report(idx, target, attempt, PHASE_SEND)
                    val effective = TargetSubstitution.spec(working, target)
                    val result = withContext(Dispatchers.IO) { http.execute(effective) }
                    report(idx, target, attempt, PHASE_ANALYZE)
                    val criteriaResult = CriteriaMatcher.evaluate(result, criteria)

                    // Phase 1 of the log: the raw attempt, before the agent speaks.
                    val logId = db.logDao().insert(
                        AttemptLogEntity(
                            runId = runId,
                            missionId = missionId,
                            target = target,
                            attemptNo = attempt,
                            method = effective.method,
                            url = effective.url,
                            requestHeaders = headersJson(effective),
                            requestBody = effective.body ?: "",
                            statusCode = result.statusCode,
                            responseHeaders = headersJson(result),
                            responseBody = AttemptLogEntity.truncateBody(result.body),
                            networkError = result.networkError ?: "",
                            latencyMs = result.latencyMs,
                            criteriaPassed = criteriaResult.passed,
                            criteriaSummary = CriteriaMatcher.summaryOf(criteriaResult),
                            agentConsulted = false,
                            agentDecision = "",
                            agentReason = "",
                            agentModJson = "",
                            nextDelayMs = 0
                        )
                    )

                    if (criteriaResult.passed) {
                        // Local success verification PASSED -> target done, no agent needed.
                        lastDecision = "SUCCESS"
                        succeeded++
                        learnedSpec = working
                        db.runDao().updateProgress(runId, targets.size, succeeded, failed, globalAttempts)
                        db.logDao().updateDecision(
                            logId, false, "SUCCESS",
                            "تحقق النجاح محلياً عبر معايير المستخدم", "", 0
                        )
                        report(idx, target, attempt, PHASE_DONE)
                        if (policy.stopOnFirstSuccess) {
                            stopReason = "FIRST_SUCCESS"
                            break@targetLoop
                        }
                        break@attemptLoop
                    }

                    val willRetry = attempt < policy.maxAttemptsPerTarget
                    var decision = "FAIL"
                    var reason = "نفاد محاولات هذا الهدف"
                    var consulted = false
                    var appliedMods: RequestMods? = null
                    var nextDelayMs = 0L

                    if (willRetry && agentConfig.enabled) {
                        report(idx, target, attempt, PHASE_AGENT)
                        val history = db.logDao().forRun(runId).filter { it.target == target }
                        val prompt = PromptBuilder.buildConsultPrompt(
                            missionName = mission.name,
                            target = target,
                            attemptNo = attempt,
                            maxAttempts = policy.maxAttemptsPerTarget,
                            remainingGlobal = policy.maxAttemptsGlobal - globalAttempts,
                            criteria = criteria,
                            criteriaResult = criteriaResult,
                            effectiveSpec = effective,
                            result = result,
                            history = history,
                            policy = policy,
                            agent = agentConfig
                        )
                        val outcome = withContext(Dispatchers.IO) {
                            gemini.consult(agentConfig.model, appSettings.geminiApiKey, prompt)
                        }
                        consulted = true
                        val advice: AgentAdvice? = outcome.advice
                        if (advice == null) {
                            // LLM unreachable / unparseable -> local fallback plan.
                            decision = "LOCAL_FALLBACK"
                            reason = "تعذر الوصول للنموذج (${outcome.error ?: "خطأ تحليل"}) — تطبيق خطة محلية: تدوير User-Agent"
                            appliedMods = PayloadMutator.localFallbackMods(working)
                        } else {
                            decision = advice.normalizedDecision()
                            reason = advice.reason.ifBlank { "بدون سبب مذكور" }
                            if (advice.nextDelayMs != null && policy.respectAgentDelay) {
                                nextDelayMs = advice.nextDelayMs.coerceIn(0, policy.maxDelayMs)
                            }
                            if (decision == "SUCCESS") {
                                // The local matcher already rejected this response;
                                // the agent's SUCCESS claim cannot override it.
                                reason = "ادعى النموذج النجاح لكن المعايير المحلية رفضته — متابعة المحاولات"
                                decision = "RETRY"
                            }
                            appliedMods = if (decision == "RETRY") {
                                advice.modifications?.takeIf { !it.isEmpty }
                                    ?: PayloadMutator.localFallbackMods(working)
                            } else {
                                advice.modifications
                            }
                        }
                    }

                    if (decision == "RETRY" || decision == "LOCAL_FALLBACK") {
                        working = PayloadMutator.apply(working, appliedMods)
                        if (nextDelayMs <= 0) nextDelayMs = backoffMs(policy, attempt)
                    }

                    db.logDao().updateDecision(
                        logId,
                        consulted,
                        decision,
                        reason,
                        if (appliedMods != null) modsToSummaryJson(appliedMods) else "",
                        nextDelayMs
                    )
                    lastDecision = decision
                    report(idx, target, attempt, PHASE_WAIT)

                    if (decision == "FAIL") {
                        break@attemptLoop // agent declared this target hopeless
                    }
                    if (willRetry) {
                        delay(nextDelayMs.coerceIn(0, 120_000))
                    }
                } // attemptLoop

                if (lastDecision != "SUCCESS") {
                    failed++
                    db.runDao().updateProgress(runId, targets.size, succeeded, failed, globalAttempts)
                }
            } // targetLoop
        } catch (e: CancellationException) {
            finishRun(runId, mission, succeeded, failed, globalAttempts, "CANCELLED", "تم الإيقاف بواسطة المستخدم")
            throw e
        }

        val finalStatus = when {
            succeeded > 0 && stopReason == "FIRST_SUCCESS" -> "SUCCESS"
            succeeded == targets.size -> "SUCCESS"
            succeeded > 0 -> "PARTIAL"
            else -> "FAILED"
        }
        finishRun(runId, mission, succeeded, failed, globalAttempts, finalStatus, stopReason)
        return RunSummary(
            runId = runId,
            totalTargets = targets.size,
            succeeded = succeeded,
            failed = failed,
            totalAttempts = globalAttempts,
            stopReason = stopReason,
            finalStatus = finalStatus
        )
    }

    private fun backoffMs(policy: com.netagent.ai.domain.model.RetryPolicy, attempt: Int): Long {
        val base = policy.initialDelayMs * Math.pow(policy.backoffMultiplier, (attempt - 1).coerceAtLeast(0).toDouble())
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
        reason: String
    ) {
        db.runDao().finish(runId, status, System.currentTimeMillis(), succeeded, failed, attempts, reason)
        db.missionDao().updateRunState(mission.id, System.currentTimeMillis(), status)
    }

    private fun headersJson(spec: RequestSpec): String {
        val o = JSONObject()
        spec.headerMap().forEach { (k, v) -> o.put(k, v) }
        return o.toString()
    }

    private fun headersJson(result: com.netagent.ai.domain.model.HttpResult): String {
        val o = JSONObject()
        result.headers.entries.take(25).forEach { (k, v) -> o.put(k, v.take(500)) }
        return o.toString()
    }

    companion object {
        const val PHASE_SEND = "send"
        const val PHASE_ANALYZE = "analyze"
        const val PHASE_AGENT = "agent"
        const val PHASE_WAIT = "wait"
        const val PHASE_DONE = "done"
    }
}
