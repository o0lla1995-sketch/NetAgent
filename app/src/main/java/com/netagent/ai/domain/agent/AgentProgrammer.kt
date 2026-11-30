package com.netagent.ai.domain.agent

import com.netagent.ai.data.prefs.AppSettings
import com.netagent.ai.data.remote.GeminiClient
import com.netagent.ai.domain.model.RetryPolicy
import com.netagent.ai.domain.model.SuccessCriteria
import com.netagent.ai.domain.script.ScriptOutcome
import com.netagent.ai.domain.script.ScriptRuntime
import com.netagent.ai.domain.script.ScriptValidationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * THE AGENT-PROGRAMMER (v3 — hybrid brain).
 *
 * The LOCAL ENGINEER is the primary brain: it analyses the cURL, locates the
 * numbers, writes the mission code, and live-tests it — ALWAYS, with zero
 * external dependencies. The Gemini layer is a consult brain on top: when a
 * valid API key exists it is asked to fix what the local engineer could not,
 * and to hot-patch missions mid-run. A Gemini failure can NEVER abort the
 * development loop again — it simply falls back to the local plan.
 */
class AgentProgrammer(private val gemini: GeminiClient) {

    private val local = LocalEngineer()

    data class DevStep(
        val phase: String,     // analyze | code | validate | test | infer | fix | ai | done | error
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
        val notes: String,
        val variationTitle: String = "الطلب الأصلي كما ورد"
    )

    data class DevResult(
        val ok: Boolean,               // live test returned SUCCESS
        val scriptValid: Boolean,
        val program: Program?,
        val finalTest: ScriptOutcome?,
        val steps: List<DevStep>,
        val iterations: Int,
        val transportError: String?,
        val aiConsulted: Boolean = false,
        val aiError: String? = null
    )

    data class PatchAdvice(val action: String, val reason: String, val script: String?)

    /**
     * The development loop: analyse → code → validate → LIVE TEST →
     * infer criteria from the real response → improve (variations, then AI)
     * → repeat until pass or budget ends.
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
        val maxIter = settings.devMaxIterations.coerceIn(2, 8)
        val aiReady = settings.geminiApiKey.isNotBlank()
        var aiConsulted = false
        var aiError: String? = null

        // ---- 1) LOCAL ANALYSIS: cURL → request structure + target slot ----
        onStep(DevStep("analyze", "تحليل الطلب", "قراءة أمر cURL: الطريقة، الرابط، الترويسات، الكوكيز، والمتن…", true))
        var plan: Program
        val analysed: LocalEngineer.Field
        try {
            val (p, field) = local.plan(curl, targets, successHint)
            analysed = field
            plan = Program(
                understanding = p.understanding,
                script = p.script,
                criteria = p.criteria,
                retry = p.retry,
                notes = p.notes,
                variationTitle = p.variationTitle
            )
        } catch (e: Exception) {
            val msg = e.message ?: "تعذر تحليل الأمر"
            steps.add(DevStep("error", "فشل التحليل", msg, false))
            return DevResult(false, false, null, null, steps, 0, msg)
        }
        steps.add(
            DevStep(
                "analyze", "فهم الطلب ✔",
                "${plan.understanding} · ${plan.notes}",
                true
            )
        )
        // ---- 2) LOCAL CODE GENERATION ----
        steps.add(
            DevStep(
                "code", "كتابة كود المهمة",
                "كود JavaScript كامل يعيد إنتاج الطلب حرفياً (بكل الترويسات والكوكيز) لكل رقم — موضع الرقم يُستبدل تلقائياً من مواضعه المرصودة",
                true
            )
        )

        var lastTest: ScriptOutcome? = null
        var valid = false
        var variationsTried = 0
        var aiFixes = 0

        for (iteration in 1..maxIter) {
            // ---- 3) static validation BEFORE any execution ----
            try {
                runtime.validate(plan.script)
                valid = true
                steps.add(DevStep("validate", "فحص الكود قبل التنفيذ", "تركيب سليم + EXECUTE(target, ctx) معرّفة — الإصدار ${if (variationsTried == 0) "الأصلي" else "المحسّن #$variationsTried"}", true))
            } catch (e: ScriptValidationException) {
                steps.add(DevStep("validate", "فحص الكود قبل التنفيذ", e.message ?: "خطأ غير معروف", false))
                // Our own generator produced an invalid script — regenerate the plain plan.
                runCatching {
                    val (p, _) = local.plan(curl, targets, successHint)
                    plan = plan.copy(script = p.script, understanding = p.understanding, notes = p.notes)
                }
                continue
            }

            // ---- 4) LIVE TEST on the first target ----
            val testTarget = targets.firstOrNull() ?: ""
            onStep(DevStep("test", "اختبار حي", "تنفيذ الكود فعلياً على «$testTarget» ومشاهدة الاستجابة الحقيقية…", true))
            lastTest = withContext(Dispatchers.IO) {
                runtime.executeAttempt(plan.script, testTarget, 1, 1, "اختبار-التطوير", httpBudget = 2)
            }

            if (lastTest.hasScriptError) {
                steps.add(DevStep("test", "خطأ في الكود أثناء التنفيذ", lastTest.scriptError.take(300), false))
            } else if (lastTest.normalizedAction == "SUCCESS") {
                // ---- 5) INFER criteria from the REAL response ----
                val inferred = local.inferCriteriaFromResponse(lastTest, plan.criteria)
                val criteriaDesc = buildString {
                    append("HTTP ${lastTest.statusCode}")
                    if (inferred.jsonRules.isNotEmpty()) append(" · JSON: " + inferred.jsonRules.joinToString(" و ") { "${it.path}=${it.value.ifBlank { "موجود" }}" })
                    if (inferred.anyTexts.isNotBlank()) append(" · نصوص: ${inferred.anyTexts.replace('\n', ',')}")
                }
                plan = plan.copy(criteria = inferred)
                steps.add(DevStep("infer", "استنتاج معايير النجاح من الاستجابة الحقيقية", criteriaDesc, true))
                steps.add(
                    DevStep(
                        "done", "نجح الاختبار الحي ✔",
                        "القرار: ${lastTest.reason.ifBlank { "المعايير متحققة" }} · HTTP ${lastTest.statusCode}",
                        true
                    )
                )
                return DevResult(true, true, plan, lastTest, steps, iteration, null, aiConsulted, aiError)
            } else {
                steps.add(
                    DevStep(
                        "test", "الاختبار الحي لم ينجح بعد",
                        describeTest(lastTest),
                        false
                    )
                )
            }

            // ---- 6a) LOCAL improvement variation ----
            val pick = local.nextVariationFrom(analysed, lastTest, variationsTried)
            val variation = pick.variation
            if (variation != null) {
                variationsTried = pick.nextIndex
                plan = plan.copy(
                    script = local.rebuildScript(variation.field, plan.criteria),
                    variationTitle = variation.title
                )
                steps.add(DevStep("fix", "تحسين الكود (محاولة ${iteration + 1})", variation.title, true))
                continue
            }

            // ---- 6b) AI consult fix (only when a key exists; NEVER fatal) ----
            if (aiReady && aiFixes < 2) {
                aiConsulted = true
                onStep(DevStep("ai", "استشارة النموذج الذكي", "المهندس المحلي استنفد تحسيناته المضمونة — طلب تشخيص وإصلاح من Gemini…", true))
                val prompt = fixPrompt(plan, lastTest, curl, targets, successHint)
                val outcome = withContext(Dispatchers.IO) {
                    gemini.consultText(settings.defaultModel, settings.geminiApiKey, prompt, systemInstruction = SYSTEM_ROLE)
                }
                if (outcome.error != null) {
                    aiError = outcome.error
                    steps.add(DevStep("ai", "تعذر الاستفادة من النموذج", "${outcome.error} — الاستمرار بالمحرك المحلي", false))
                } else {
                    val parsed = parseAiProgram(outcome.text, plan)
                    if (parsed != null) {
                        try {
                            runtime.validate(parsed.script)
                            plan = parsed
                            aiFixes++
                            steps.add(DevStep("ai", "النموذج قدّم إصلاحاً ✔", parsed.understanding.take(200), true))
                            continue
                        } catch (e: ScriptValidationException) {
                            steps.add(DevStep("ai", "كود النموذج غير سليم", (e.message ?: "").take(200), false))
                        }
                    } else {
                        aiError = "تعذر تفسير مخرجات النموذج"
                        steps.add(DevStep("ai", "مخرجات النموذج غير مفهومة", "الاستمرار بالمحرك المحلي", false))
                    }
                }
            }

            // ---- 7) no more improvements possible ----
            steps.add(
                DevStep(
                    "fix", "لا مزيد من التحسينات المضمونة",
                    recommendationFor(lastTest),
                    false
                )
            )
            break
        }

        return DevResult(false, valid, plan, lastTest, steps, maxIter, null, aiConsulted, aiError)
    }

    /** Mid-run adaptive consult: the AI may hot-patch its own code. Local-safe. */
    suspend fun consultPatch(
        settings: AppSettings,
        script: String,
        failureSummary: String,
        stats: String
    ): PatchAdvice? {
        if (settings.geminiApiKey.isBlank()) return null // local mode: no patch consult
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
            gemini.consultText(settings.defaultModel, settings.geminiApiKey, prompt, systemInstruction = SYSTEM_ROLE)
        }
        if (outcome.error != null) return null
        val obj = extractJson(outcome.text) ?: return null
        val action = obj.optString("action", "CONTINUE").uppercase()
        val script = obj.optString("script", "").trim()
        return PatchAdvice(
            action = if (action in setOf("PATCH", "CONTINUE", "STOP")) action else "CONTINUE",
            reason = obj.optString("reason", ""),
            script = script.ifBlank { null }
        )
    }

    // ------------------------------------------------------------------ prompts

    private fun fixPrompt(
        previous: Program,
        lastTest: ScriptOutcome?,
        curl: String,
        targets: List<String>,
        successHint: String
    ): String {
        return """
You are NetAgent's senior engineer. The LOCAL engineer already produced a mission
script but its live test FAILED. Diagnose from the REAL response below, then
write the corrected FULL script.

## Original cURL
```
$curl
```

## Targets (sample: ${targets.take(2).joinToString(", ")})
The number goes wherever {{target}} appears.

## User success hint
${successHint.ifBlank { "(none — infer from the real response)" }}

## Current script
```javascript
${previous.script}
```

## Live test result (what ACTUALLY happened)
${describeTest(lastTest)}

$RUNTIME_API

Fix the defect (wrong JSON shape, wrong content-type, missing headers, wrong
target placement, parsing error…). Preserve the request headers verbatim —
especially the Cookie header. If the response proves the API semantics differ,
adjust the checks to the REAL success shape.
Return STRICT JSON only:
{"understanding":"Arabic <=200 chars","script":"function EXECUTE(target, ctx){...}","criteria":{"statusCodes":"200-299","anyTexts":"","allTexts":"","regex":"","jsonRules":[],"matchMode":"ANY"},"notes":"Arabic <=160 chars"}
        """.trimIndent()
    }

    private fun describeTest(outcome: ScriptOutcome?): String = when {
        outcome == null -> "لم يُنفّذ اختبار"
        outcome.hasScriptError -> "خطأ في الكود: ${outcome.scriptError.take(200)}"
        else -> "القرار: ${outcome.action} · سبب: ${outcome.reason.take(160)} · HTTP ${outcome.statusCode} · متن: ${outcome.responseBody.take(400)}"
    }

    private fun recommendationFor(test: ScriptOutcome?): String {
        val code = test?.statusCode ?: -1
        return when {
            code == 401 || code == 403 -> "الجلسة/الكوكيز مرفوضة (HTTP $code) — يُنصح بتفعيل البروكسيات من الإعدادات واستخدام كوكيز جلسة صالحة"
            code == 429 -> "حجب مؤقت (429) — يُنصح بزيادة التأخير بين المحاولات وتفعيل تدوير البروكسي/User-Agent"
            code == 419 -> "رمز CSRF/الجلسة منتهٍ (419) — حدّث الكوكيز في أمر cURL"
            code in 400..499 -> "HTTP $code — تحقق من صحة الطلب وكوكيز الجلسة"
            code in 500..599 -> "HTTP $code — خطأ من الخادم؛ أعد المحاولة لاحقاً"
            code <= 0 -> "تعذر الاتصال بالخادم — تحقق من الشبكة أو فعّل البروكسيات"
            else -> "راجع سجل الاستجابة وعدّل وصف النجاح أو الكوكيز"
        }
    }

    // ------------------------------------------------------------------ parsing

    private fun parseAiProgram(raw: String, fallback: Program): Program? {
        val obj = extractJson(raw) ?: return null
        val script = obj.optString("script", "").trim()
        if (!script.contains("EXECUTE")) return null
        val criteria = runCatching {
            com.netagent.ai.domain.model.JsonCodecs.criteriaFromJson(
                obj.optJSONObject("criteria")?.toString() ?: "{}"
            )
        }.getOrDefault(fallback.criteria)
        return Program(
            understanding = obj.optString("understanding", "").ifBlank { fallback.understanding },
            script = script,
            criteria = criteria,
            retry = fallback.retry,
            notes = obj.optString("notes", ""),
            variationTitle = "إصلاح النموذج الذكي"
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
        private const val SYSTEM_ROLE =
            "You are NetAgent's senior engineer: a precise, no-nonsense network-operations programmer. " +
                "You always return STRICT JSON with no markdown fences and no commentary."

        /** The exact runtime contract the engineer codes against. */
        private val RUNTIME_API = """
## Runtime API the script runs on
- Engine calls EXECUTE(target, ctx) once per ATTEMPT. Engine owns the loop: targets, retries, budgets, delays.
- ctx = { attempt (1-based), maxAttempts, missionName, proxiesEnabled, proxyCount, uaCount }
- HTTP.send({ url, method, headers:{...}, body:"...", timeoutMs, followRedirects, insecureTls, userAgent, proxy })
    SYNCHRONOUS, returns { statusCode, body, headers, latencyMs, error (null|String), ok }.
- UA.next() / UA.random() / UA.size — user-configured user-agent pool (engine auto-applies UA.next() when the request has no User-Agent header).
- PROXY.next() / PROXY.size — user-configured proxy pool (engine auto-rotates when proxies enabled).
- LOG(...) — appends lines to the attempt log.
- No async/await, no imports, no Java access, no fetch/XMLHttpRequest: HTTP.send only.
- EXECUTE MUST return: { "action": "SUCCESS"|"RETRY"|"FAIL", "reason": "<short>",
    "nextDelayMs": <optional number>,
    "criteria": { "checks": [ { "label": "<check name>", "passed": true|false } ] },
    "request":  { "method": "...", "url": "...", "headers": {...}, "body": "..." },
    "response": { "statusCode": <number>, "body": "...", "headers": {...} } }
        """.trimIndent()
    }
}
