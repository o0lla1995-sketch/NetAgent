package com.netagent.ai.domain.model

/**
 * A single HTTP request template. Placeholders "{{target}}" (and "{target}")
 * are substituted with the current target value right before execution,
 * so the template itself stays target-independent and the agent can keep
 * patching it across targets.
 */
data class RequestSpec(
    val method: String = "GET",
    val url: String = "",
    val headers: List<KeyValuePair> = emptyList(),
    val body: String? = null,
    val timeoutMs: Long = 30_000L,
    val followRedirects: Boolean = true,
    val insecureTls: Boolean = false
) {
    fun deepCopy(): RequestSpec = copy(headers = headers.map { it.copy() })

    fun headerMap(): Map<String, String> =
        headers.filter { it.key.isNotBlank() }.associate { it.key.trim() to it.value }
}

data class KeyValuePair(val key: String, val value: String)

/** One JSON-path assertion used by the success criteria. */
data class JsonRule(
    val path: String = "",
    val op: String = "exists",
    val value: String = ""
)

/**
 * User-defined success criteria — the LOCAL, authoritative verdict.
 * Text fields are newline-separated lists to keep editing simple.
 */
data class SuccessCriteria(
    val statusCodes: String = "200-299",
    val anyTexts: String = "",
    val allTexts: String = "",
    val regex: String = "",
    val jsonRules: List<JsonRule> = emptyList(),
    val matchMode: String = "ANY"
) {
    val isAnyAll: Boolean get() = matchMode.equals("ANY", ignoreCase = true)
}

data class RetryPolicy(
    val maxAttemptsPerTarget: Int = 3,
    val maxAttemptsGlobal: Int = 50,
    val stopOnFirstSuccess: Boolean = true,
    val applyLearnedSpec: Boolean = true,
    val initialDelayMs: Long = 2_000L,
    val maxDelayMs: Long = 45_000L,
    val backoffMultiplier: Double = 1.8,
    val respectAgentDelay: Boolean = true
)

data class AgentConfig(
    val enabled: Boolean = true,
    val model: String = "gemini-flash-lite-latest",
    val historyWindow: Int = 4
)

/** Concrete modifications the agent may apply to the request template. */
data class RequestMods(
    val method: String? = null,
    val url: String? = null,
    val body: String? = null,
    val userAgent: String? = null,
    val timeoutMs: Long? = null,
    val setHeaders: List<KeyValuePair> = emptyList(),
    val removeHeaders: List<String> = emptyList()
) {
    val isEmpty: Boolean
        get() = method == null && url == null && body == null && userAgent == null &&
            timeoutMs == null && setHeaders.isEmpty() && removeHeaders.isEmpty()
}

/** Parsed agent decision (strict-JSON contract). */
data class AgentAdvice(
    val decision: String,        // SUCCESS | RETRY | FAIL
    val reason: String,
    val nextDelayMs: Long? = null,
    val modifications: RequestMods? = null
) {
    fun normalizedDecision(): String = when (decision.uppercase().trim()) {
        "SUCCESS" -> "SUCCESS"
        "FAIL", "FAILED", "ABORT" -> "FAIL"
        else -> "RETRY"
    }
}

/** Result of one HTTP execution. */
data class HttpResult(
    val statusCode: Int = -1,
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    val networkError: String? = null,
    val latencyMs: Long = 0L
) {
    val ok: Boolean get() = networkError == null && statusCode > 0
}

/** Result of evaluating criteria against a response. */
data class CheckResult(val label: String, val passed: Boolean)

data class CriteriaResult(
    val passed: Boolean,
    val checks: List<CheckResult> = emptyList()
)

enum class TargetOutcome { PENDING, SUCCESS, FAILED, SKIPPED }

data class TargetReport(
    val target: String,
    val attempts: Int,
    val outcome: TargetOutcome,
    val lastStatusCode: Int,
    val lastDecision: String
)

data class RunSummary(
    val runId: Long,
    val totalTargets: Int,
    val succeeded: Int,
    val failed: Int,
    val totalAttempts: Int,
    val stopReason: String,
    val finalStatus: String
)

/** Live progress emitted to the UI / notification / WorkManager. */
data class RunProgress(
    val missionId: Long,
    val runId: Long,
    val missionName: String,
    val targetIndex: Int,
    val targetCount: Int,
    val target: String,
    val attempt: Int,
    val maxAttempts: Int,
    val succeeded: Int,
    val failed: Int,
    val phase: String,        // send | analyze | agent | wait
    val lastDecision: String
)
