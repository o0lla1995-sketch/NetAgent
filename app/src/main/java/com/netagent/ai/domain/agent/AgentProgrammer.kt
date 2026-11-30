package com.netagent.ai.domain.agent

import com.netagent.ai.data.prefs.AppSettings
import com.netagent.ai.data.remote.GeminiClient
import com.netagent.ai.domain.model.JsonCodecs
import com.netagent.ai.domain.model.RetryPolicy
import com.netagent.ai.domain.model.SuccessCriteria
import com.netagent.ai.domain.script.ScriptOutcome
import com.netagent.ai.domain.script.ScriptRuntime
import com.netagent.ai.domain.script.ScriptValidationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * THE AGENT-PROGRAMMER.
 *
 * Given nothing but a cURL command, the target list and an optional success
 * hint, the LLM here acts as the engineer: it analyses where the numbers go,
 * writes executable JavaScript, validates it, live-tests it against the first
 * target, and iterates (diagnose -> rewrite -> retest) until the code passes
 * or the iteration budget ends. It also produces mid-run patches.
 */
class AgentProgrammer(private val gemini: GeminiClient) {

    data class DevStep(
        val phase: String,     // analyze | code | validate | test | fix | done | error
        val title: String,
        val detail: String,
        val ok: Boolean,
        val ts: Long = System.currentTimeMillis()
    )

    data class Program(
        val understanding: String,
        val script: String,
        val criteria: SuccessCriteria,
        val retry: RetryPolicy,
        val notes: String
    )

    data class DevResult(
        val ok: Boolean,               // live test returned SUCCESS
        val scriptValid: Boolean,
        val program: Program?,
        val finalTest: ScriptOutcome?,
        val steps: List<DevStep>,
        val iterations: Int,
        val transportError: String?
    )

    data class PatchAdvice(val action: String, val reason: String, val script: String?)

    /**
     * The development loop. Must be called from a coroutine; heavy steps run
     * on Dispatchers.IO. [onStep] streams progress to the Lab UI live.
     */
    suspend fun develop(
        curl: String,
        targets: List<String>,
        successHint: String,
        settings: AppSettings,
        runtime: ScriptRuntime,
        onStep: suspend (DevStep) -> Unit
    ): DevResult {
        val steps = mutableListOf<DevStep>()
        var program: Program? = null
        var lastTest: ScriptOutcome? = null
        var valid = false
        var transportError: String? = null
        val maxIter = settings.devMaxIterations.coerceIn(2, 8)

        for (iteration in 1..maxIter) {
            // ---- 1) consult the model (analyze first, then fix) ----
            if (iteration == 1) {
                onStep(DevStep("analyze", "تحليل الطلب", "قراءة أمر cURL وتحديد مواضع استبدال الأرقام…", true))
            } else {
                val diag = lastTest?.let { describeTest(it) } ?: "فحص الكود فشل"
                onStep(DevStep("fix", "إصلاح وتحسين (محاولة $iteration)", diag, false))
            }

            val prompt = if (iteration == 1) {
                analyzePrompt(curl, targets, successHint, settings)
            } else {
                fixPrompt(program, lastTest)
            }

            val outcome = withContext(Dispatchers.IO) {
                gemini.consult(settings.defaultModel, settings.geminiApiKey, prompt)
            }
            if (outcome.advice != null || outcome.raw.isNotBlank()) {
                val parsed = parseProgram(outcome.raw)
                if (parsed == null) {
                    steps.add(DevStep("error", "تعذر قراءة مخرجات النموذج", outcome.raw.take(300), false))
                    transportError = "bad json from model"
                    break
                }
                program = parsed
                steps.add(
                    DevStep(
                        "code", "كتابة الكود (الإصدار $iteration)",
                        "فهم الوكيل: ${parsed.understanding.take(160)}", true
                    )
                )
            } else {
                transportError = outcome.error ?: "لا رد من النموذج"
                steps.add(DevStep("error", "تعذر الوصول للنموذج", transportError ?: "", false))
                break
            }

            // ---- 2) static validation BEFORE any execution ----
            val script = program!!.script
            try {
                runtime.validate(script)
                valid = true
                steps.add(DevStep("validate", "فحص الكود قبل التنفيذ", "تركيب سليم + EXECUTE(target, ctx) معرّفة", true))
            } catch (e: ScriptValidationException) {
                valid = false
                lastTest = null
                steps.add(DevStep("validate", "فحص الكود قبل التنفيذ", e.message ?: "خطأ غير معروف", false))
                continue // -> fix iteration
            }

            // ---- 3) live test on the first target (bounded) ----
            val testTarget = targets.firstOrNull() ?: ""
            onStep(DevStep("test", "اختبار مباشر", "تنفيذ المحاولة على «$testTarget» بحد طلبين كحد أقصى", true))
            lastTest = withContext(Dispatchers.IO) {
                runtime.executeAttempt(script, testTarget, 1, 1, "اختبار-التطوير", httpBudget = 2)
            }

            if (lastTest.normalizedAction == "SUCCESS" && !lastTest.hasScriptError) {
                steps.add(
                    DevStep(
                        "done", "نجح الاختبار ✔",
                        "القرار: ${lastTest.reason.ifBlank { "معايير محققة" }} · HTTP ${lastTest.statusCode}", true
                    )
                )
                return DevResult(true, true, program, lastTest, steps, iteration, null)
            }
            steps.add(
                DevStep(
                    "test", "نتيجة الاختبار: يحتاج تحسيناً",
                    describeTest(lastTest), false
                )
            )
        }

        return DevResult(false, valid, program, lastTest, steps, maxIter, transportError)
    }

    /** Mid-run adaptive consult: the agent may hot-patch its own code. */
    suspend fun consultPatch(
        settings: AppSettings,
        script: String,
        failureSummary: String,
        stats: String
    ): PatchAdvice? {
        val prompt = """
            You are NetAgent monitoring a RUNNING mission you programmed earlier.
            Your script is failing repeatedly. Decide: patch the code, continue as-is, or stop.

            ## Your current script
            ```javascript
            $script
            ```

            ## Recent failures
            $failureSummary

            ## Run stats
            $stats

            ## Rules
            - PATCH: a concrete code defect or a better strategy could fix it (provide the FULL corrected script).
            - CONTINUE: transient errors (rate-limit, timeouts) — retrying unchanged may work.
            - STOP: hopeless (permanent auth/invalid targets) — save the budget.

            Return STRICT JSON only:
            {"action":"PATCH|CONTINUE|STOP","reason":"<=200 chars","script":"full corrected script when PATCH else empty"}
        """.trimIndent()

        val outcome = withContext(Dispatchers.IO) {
            gemini.consult(settings.defaultModel, settings.geminiApiKey, prompt)
        }
        val obj = extractJson(outcome.raw) ?: return null
        val action = obj.optString("action", "CONTINUE").uppercase()
        val script = obj.optString("script", "").trim()
        return PatchAdvice(
            action = if (action in setOf("PATCH", "CONTINUE", "STOP")) action else "CONTINUE",
            reason = obj.optString("reason", ""),
            script = script.ifBlank { null }
        )
    }

    // ------------------------------------------------------------------ prompts

    private fun analyzePrompt(
        curl: String,
        targets: List<String>,
        successHint: String,
        settings: AppSettings
    ): String {
        val sample = targets.take(3).joinToString(", ")
        return """
You are NetAgent's ENGINEER-LLM. You write the mission code for an autonomous
Android network agent. The user gives you ONLY a cURL command, a list of
targets (numbers/IDs), and maybe a success hint. You must PROGRAM the mission.

## Input cURL (the raw request to generalize)
```
$curl
```

## Targets (${"${targets.size}"} total, sample: $sample)
Each target is passed to your code as the `target` parameter.
Replace the concrete number/ID in the cURL with the `target` parameter wherever it belongs
(URL path, query, JSON body, form fields, headers…). If the cURL has no target placeholder,
pick the most plausible place for it, or use it unchanged per target if none exists.

## Success hint from the user (may be empty)
${successHint.ifBlank { "(none — derive the success criteria from the API semantics and the actual test response)" }}

## Environment constants (engine-applied automatically unless overridden)
- User-Agent pool: ${if (settings.autoUserAgent) "auto-rotated when the request has none (force=${settings.forceUserAgent})" else "off"}
- Proxy pool: ${if (settings.proxiesEnabled) "enabled, auto-rotated per request" else "disabled"}
- Default timeout: ${settings.defaultTimeoutSec}s

$RUNTIME_API

## Your job
1. Understand what this request does and where the numbers go.
2. Write the JavaScript mission code (EXECUTE) implementing ONE attempt: build the request
   from `target`, send it, then verify success with explicit checks (status + body/JSON logic).
   Discover the real success shape: if the hint is unclear, code defensively (e.g. accept the
   documented/observed success indicators; treat 4xx/5xx as failures) and describe what you assume.
3. Define the structured criteria that mirror your in-code checks.
4. Propose a sane retry policy.

Return STRICT JSON only (no markdown fences, no commentary):
{
 "understanding": "Arabic (<=240 chars): what the request does and where targets are substituted",
 "script": "function EXECUTE(target, ctx) { ... }",
 "criteria": {"statusCodes":"200-299","anyTexts":"","allTexts":"","regex":"","jsonRules":[{"path":"","op":"equals","value":""}],"matchMode":"ANY"},
 "retry": {"maxAttemptsPerTarget":3,"initialDelayMs":2000,"backoffMultiplier":1.8,"stopOnFirstSuccess":true},
 "notes": "Arabic (<=200 chars): key assumptions"
}
Script rules: plain ES5+ JavaScript, no async/await, no imports, no Java access,
single function EXECUTE, synchronous HTTP.send only, always return the result object.
        """.trimIndent()
    }

    private fun fixPrompt(previous: Program?, lastTest: ScriptOutcome?): String {
        val prev = previous ?: Program("?", "function EXECUTE(target, ctx){ return {action:'FAIL', reason:'stub'} }", SuccessCriteria(), RetryPolicy(), "")
        return """
You are NetAgent's ENGINEER-LLM. Your previous mission code FAILED its live test.
Diagnose, then write the corrected FULL script.

## Your understanding
${prev.understanding}

## Previous script
```javascript
${prev.script}
```

## Test result (what actually happened)
${describeTest(lastTest)}

$RUNTIME_API

Fix the defect (wrong JSON shape, wrong status expectation, wrong target placement,
missing headers, wrong content-type, parsing error, etc.), or if the response proves the
API semantics differ from your assumption, adjust the checks to the REAL success shape.
Return STRICT JSON only, same shape as before:
{"understanding":"...","script":"...","criteria":{...},"retry":{...},"notes":"..."}
        """.trimIndent()
    }

    private fun describeTest(outcome: ScriptOutcome?): String = when {
        outcome == null -> "لم يُنفّذ اختبار (فشل الفحص الساكن للكود)"
        outcome.hasScriptError -> "خطأ في الكود: ${outcome.scriptError.take(200)}"
        else -> "القرار: ${outcome.action} · سبب: ${outcome.reason.take(160)} · HTTP ${outcome.statusCode} · متن: ${outcome.responseBody.take(300)}"
    }

    // ------------------------------------------------------------------ parsing

    private fun parseProgram(raw: String): Program? {
        val obj = extractJson(raw) ?: return null
        val script = obj.optString("script", "").trim()
        if (!script.contains("EXECUTE")) return null
        val criteria = runCatching { JsonCodecs.criteriaFromJson(obj.optJSONObject("criteria")?.toString() ?: "{}") }
            .getOrDefault(SuccessCriteria())
        val retryObj = obj.optJSONObject("retry")
        val base = RetryPolicy()
        val retry = RetryPolicy(
            maxAttemptsPerTarget = retryObj?.optInt("maxAttemptsPerTarget", base.maxAttemptsPerTarget) ?: base.maxAttemptsPerTarget,
            maxAttemptsGlobal = base.maxAttemptsGlobal,
            stopOnFirstSuccess = retryObj?.optBoolean("stopOnFirstSuccess", base.stopOnFirstSuccess) ?: base.stopOnFirstSuccess,
            applyLearnedSpec = true,
            initialDelayMs = retryObj?.optLong("initialDelayMs", base.initialDelayMs) ?: base.initialDelayMs,
            maxDelayMs = base.maxDelayMs,
            backoffMultiplier = retryObj?.optDouble("backoffMultiplier", base.backoffMultiplier) ?: base.backoffMultiplier,
            respectAgentDelay = true
        )
        return Program(
            understanding = obj.optString("understanding", "").trim(),
            script = script,
            criteria = criteria,
            retry = retry,
            notes = obj.optString("notes", "").trim()
        )
    }

    private fun extractJson(text: String): JSONObject? {
        val cleaned = text.trim()
            .removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            .removeSuffix("```").trim()
        val start = cleaned.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        var end = -1
        for (i in start until cleaned.length) {
            val c = cleaned[i]
            if (escaped) { escaped = false; continue }
            when {
                inString && c == '\\' -> escaped = true
                c == '"' -> inString = !inString
                !inString && c == '{' -> depth++
                !inString && c == '}' -> {
                    depth--
                    if (depth == 0) { end = i; break }
                }
            }
        }
        if (end < 0) return null
        return try { JSONObject(cleaned.substring(start, end + 1)) } catch (e: Exception) { null }
    }

    companion object {
        /** The exact runtime contract the engineer-LLM codes against. */
        private val RUNTIME_API = """
## Runtime API your script runs on
- Engine calls EXECUTE(target, ctx) once per ATTEMPT. Engine owns the loop: targets, retries, budgets, delays.
- ctx = { attempt (1-based), maxAttempts, missionName, proxiesEnabled, proxyCount, uaCount }
- HTTP.send({ url, method, headers:{...}, body:"...", timeoutMs, followRedirects, insecureTls, userAgent, proxy })
    SYNCHRONOUS, returns { statusCode, body, headers, latencyMs, error (null|String), ok }.
- UA.next() / UA.random() / UA.size — user-configured user-agent pool (engine auto-applies UA.next() when the request has no User-Agent header).
- PROXY.next() / PROXY.size — user-configured proxy pool (engine auto-rotates when proxies enabled; PROXY.size is 0 when disabled).
- LOG(...) — appends lines to the attempt log.
- No async/await, no imports, no Java access, no fetch/XMLHttpRequest: HTTP.send only.
- EXECUTE MUST return: { "action": "SUCCESS"|"RETRY"|"FAIL", "reason": "<short>",
    "nextDelayMs": <optional number>,
    "criteria": { "checks": [ { "label": "<check name>", "passed": true|false } ] },
    "request":  { "method": "...", "url": "...", "headers": {...}, "body": "..." },
    "response": { "statusCode": <number>, "body": "...", "headers": {...} } }
  request/response are the LAST ones sent — they go into the run log.
        """.trimIndent()
    }
}
