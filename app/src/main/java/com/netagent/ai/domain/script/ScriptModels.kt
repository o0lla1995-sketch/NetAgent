package com.netagent.ai.domain.script

/**
 * Contract between the engine and the AGENT-PROGRAMMED script.
 * The agent writes JavaScript; the engine calls EXECUTE(target, ctx) once
 * per attempt and maps the returned object into this typed outcome.
 */
data class ScriptCheck(val label: String, val passed: Boolean)

data class ScriptSnapshot(
    val method: String = "",
    val url: String = "",
    val headersJson: String = "",
    val body: String = ""
)

data class ScriptOutcome(
    val action: String = "RETRY",          // SUCCESS | RETRY | FAIL
    val reason: String = "",
    val checks: List<ScriptCheck> = emptyList(),
    val request: ScriptSnapshot? = null,
    val statusCode: Int = -1,
    val responseBody: String = "",
    val responseHeadersJson: String = "",
    val scriptError: String = "",
    val nextDelayMs: Long? = null,
    val logLines: List<String> = emptyList()
) {
    val normalizedAction: String
        get() = when (action.uppercase().trim()) {
            "SUCCESS" -> "SUCCESS"
            "FAIL", "FAILED", "ABORT" -> "FAIL"
            else -> "RETRY"
        }
    val hasScriptError: Boolean get() = scriptError.isNotBlank()
}

class ScriptValidationException(message: String) : Exception(message)

/** Engine-level defaults injected into HTTP.send when the script omits them. */
data class RuntimeDefaults(
    val timeoutMs: Long = 30_000L,
    val autoUserAgent: Boolean = true,
    val forceUserAgent: Boolean = false,
    val proxiesEnabled: Boolean = false
)
