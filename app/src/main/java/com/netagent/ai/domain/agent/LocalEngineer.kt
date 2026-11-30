package com.netagent.ai.domain.agent

import com.netagent.ai.domain.engine.CurlParser
import com.netagent.ai.domain.model.JsonRule
import com.netagent.ai.domain.model.KeyValuePair
import com.netagent.ai.domain.model.RequestSpec
import com.netagent.ai.domain.model.RetryPolicy
import com.netagent.ai.domain.model.SuccessCriteria
import com.netagent.ai.domain.script.ScriptOutcome
import org.json.JSONObject

/**
 * THE LOCAL ENGINEER — the deterministic brain of the agent-programmer.
 *
 * Given only a cURL command and the target numbers, it:
 *  1. analyses the request (method, URL, headers, body, cookies),
 *  2. locates where the number belongs (URL path / query / JSON body /
 *     form body / headers) and injects the {{target}} placeholder,
 *  3. writes the full mission JavaScript (EXECUTE) reproducing the request
 *     verbatim — long Cookie headers included — for every target,
 *  4. derives success criteria from the user hint AND from the REAL live
 *     response (status class + JSON shape analysis),
 *  5. proposes professional improvement variations (content-type fixes,
 *     JSON<->form conversion, browser headers, delay bumps) when the live
 *     test fails.
 *
 * This class makes the agent fully autonomous WITHOUT any external API key;
 * the Gemini layer only enriches it when a valid key exists.
 */
class LocalEngineer {

    data class Plan(
        val understanding: String,
        val script: String,
        val criteria: SuccessCriteria,
        val retry: RetryPolicy,
        val notes: String,
        val placement: String,          // Arabic: where the number goes
        val variationTitle: String = "الطلب الأصلي كما ورد"
    )

    data class Field(
        val method: String,
        val url: String,
        val headers: List<KeyValuePair>,
        val body: String?,
        val timeoutMs: Long,
        val followRedirects: Boolean,
        val insecureTls: Boolean,
        val needsPlus: Boolean          // original number had a leading '+'
    )

    // ------------------------------------------------------------ 1) analyse

    /** Extracts the request skeleton from the cURL command. */
    fun analyse(curl: String): Field {
        val parsed = CurlParser.parse(curl)
        val spec = parsed.spec
            ?: throw IllegalArgumentException("تعذر قراءة أمر cURL — تأكد من وجود الرابط (URL)")
        return Field(
            method = spec.method,
            url = spec.url,
            headers = spec.headers,
            body = spec.body,
            timeoutMs = spec.timeoutMs,
            followRedirects = spec.followRedirects,
            insecureTls = spec.insecureTls,
            needsPlus = false
        )
    }

    // --------------------------------------------- 2) locate the target slot

    private val phoneLike = Regex("""\+?[0-9][0-9][0-9\s\-]{5,16}[0-9]""")
    private val jsonKeys = listOf(
        "phone", "mobile", "msisdn", "phone_number", "phonenumber", "number",
        "tel", "telephone", "recipient", "contact", "to", "destination", "id", "user", "account"
    )

    /**
     * Injects {{target}} where the number belongs. Never touches the Cookie
     * header (session cookies must survive verbatim) and never guesses inside
     * opaque tokens.
     */
    fun placeTarget(field: Field, targets: List<String>): Pair<Field, String> {
        var url = field.url
        var body = field.body
        val headers = field.headers.map { it.copy() }

        // --- strategy A: exact user targets, then phone-like tokens ---
        val candidates = linkedSetOf<String>()
        targets.forEach { t -> if (t.length >= 5) candidates.add(t.trim()) }
        (listOf(url) + listOf(body ?: "") + headers.filter {
            !it.key.equals("Cookie", true)
        }.map { it.value }).forEach { hay ->
            phoneLike.findAll(hay).forEach { m -> candidates.add(m.value.trim()) }
        }
        var needsPlus = false
        var urlHit = false; var bodyHit = false; var headerHit = false
        var headerList = headers
        candidates.sortedByDescending { it.length }.forEach { t ->
            if (t.length < 5 || !t.any { it.isDigit() }) return@forEach
            if (t.startsWith("+")) needsPlus = true
            if (url.contains(t)) { url = url.replace(t, PH); urlHit = true }
            if (body != null && body!!.contains(t)) { body = body!!.replace(t, PH); bodyHit = true }
            headerList = headerList.map { h ->
                if (!h.key.equals("Cookie", true) && h.value.contains(t)) {
                    headerHit = true
                    h.copy(value = h.value.replace(t, PH))
                } else h
            }
        }

        var placement = buildString {
            if (urlHit) append("مسار/استعلام الرابط")
            if (bodyHit) { if (isNotEmpty()) append(" + "); append("متن الطلب") }
            if (headerHit) { if (isNotEmpty()) append(" + "); append("الترويسات") }
        }

        // --- strategy B: well-known JSON/form keys ---
        val bodyStr = body ?: ""
        if (placement.isBlank() && bodyStr.isNotBlank()) {
            for (key in jsonKeys) {
                val jsonRe = Regex("\"" + key + "\"(\\s*:\\s*\")[^\"]*(\")", RegexOption.IGNORE_CASE)
                if (jsonRe.containsMatchIn(bodyStr)) {
                    body = jsonRe.replace(bodyStr) { m -> "\"" + key + "\"" + m.groupValues[1] + PH + m.groupValues[2] }
                    placement = "حقل JSON «$key» في متن الطلب"
                    break
                }
                val formRe = Regex("""(^|&)($key)=[^&]*""", RegexOption.IGNORE_CASE)
                if (formRe.containsMatchIn(bodyStr)) {
                    body = formRe.replace(bodyStr) { m -> m.groupValues[1] + m.groupValues[2] + "=" + PH }
                    placement = "حقل «$key» في متن النموذج (form)"
                    break
                }
            }
        }

        // --- strategy C: query parameters with well-known names ---
        if (placement.isBlank()) {
            for (key in jsonKeys) {
                val qRe = Regex("""([?&])($key)=[^&]*""", RegexOption.IGNORE_CASE)
                if (qRe.containsMatchIn(url)) {
                    url = qRe.replace(url) { m -> m.groupValues[1] + m.groupValues[2] + "=" + PH }
                    placement = "باراميتر «$key» في الرابط"
                    break
                }
            }
        }

        if (placement.isBlank()) {
            placement = "لم يُعثر على موضع صريح للرقم — سيُرسل الطلب كما هو لكل هدف"
        }

        return field.copy(url = url, body = body, headers = headers, needsPlus = needsPlus) to placement
    }

    // -------------------------------------------------- 3) write the mission

    fun generateScript(f: Field, hintCriteria: SuccessCriteria): String {
        val host = try {
            Regex("https?://([^/]+)").find(f.url)?.groupValues?.get(1) ?: ""
        } catch (e: Exception) { "" }

        val sb = StringBuilder()
        sb.appendLine("// NetAgent mission — authored by the Local Engineer v3")
        sb.appendLine("// Target: $host · ${f.method} · placeholder: {{target}}")
        sb.appendLine("function EXECUTE(target, ctx) {")
        sb.appendLine("  var t = String(target);")
        if (f.needsPlus) {
            sb.appendLine("  if (t.charAt(0) !== '+') { t = '+' + t; }")
        }
        sb.appendLine("  var url = ${js(f.url)}.split(\"$PH\").join(t);")
        sb.appendLine("  var headers = {")
        f.headers.forEachIndexed { i, h ->
            val comma = if (i < f.headers.size - 1) "," else ""
            sb.appendLine("    ${js(h.key)}: ${js(h.value)}$comma")
        }
        sb.appendLine("  };")
        if (f.body != null) {
            sb.appendLine("  var body = ${js(f.body)}.split(\"$PH\").join(t);")
        } else {
            sb.appendLine("  var body = null;")
        }
        sb.appendLine("  var req = {")
        sb.appendLine("    url: url, method: ${js(f.method)}, headers: headers,")
        sb.appendLine("    body: body, timeoutMs: ${f.timeoutMs}, followRedirects: ${if (f.followRedirects) "true" else "false"}, insecureTls: ${if (f.insecureTls) "true" else "false"}")
        sb.appendLine("  };")
        sb.appendLine("  LOG(\"${f.method} $host attempt \" + ctx.attempt + \"/\" + ctx.maxAttempts);")
        sb.appendLine("  var res = HTTP.send(req);")
        sb.appendLine("  var checks = [];")
        sb.appendLine("  var codeOk = res.statusCode >= 200 && res.statusCode < 300;")
        sb.appendLine("  checks.push({ label: \"HTTP \" + res.statusCode + \" in 2xx\", passed: codeOk });")

        // hint-driven body checks (texts + JSON rules)
        val anyWords = hintCriteria.anyTexts.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        anyWords.forEach { w ->
            sb.appendLine("  checks.push({ label: ${js("body has \"$w\"")}, passed: res.body.indexOf(${js(w)}) >= 0 });")
        }
        hintCriteria.jsonRules.forEach { rule ->
            when (rule.op.lowercase()) {
                "exists" -> sb.appendLine("  checks.push({ label: ${js("json ${rule.path} exists")}, passed: jsonPath(res.body, ${js(rule.path)}) !== undefined });")
                else -> sb.appendLine("  checks.push({ label: ${js("json ${rule.path} ${rule.op} ${rule.value}")}, passed: String(jsonPath(res.body, ${js(rule.path)})) === ${js(rule.value)} });")
            }
        }
        sb.appendLine(
            """
  var allPassed = checks.every(function (c) { return c.passed; });
  var action = "RETRY";
  var reason = "status " + res.statusCode;
  if (res.error) {
    reason = "transport: " + res.error;
  } else if (allPassed) {
    action = "SUCCESS";
    reason = "all checks passed (HTTP " + res.statusCode + ")";
  } else if (!codeOk) {
    reason = "HTTP " + res.statusCode + " outside 2xx";
  } else {
    reason = "2xx but body checks failed";
  }
  return {
    action: action,
    reason: reason,
    criteria: { checks: checks },
    request: { method: ${js(f.method)}, url: url, headers: headers, body: body === null ? "" : body },
    response: { statusCode: res.statusCode, body: res.body, headers: {} }
  };
}"""
        )
        sb.appendLine()
        sb.appendLine("function jsonPath(text, path) {")
        sb.appendLine("  try { var parts = path.split('.'); var cur = JSON.parse(text);")
        sb.appendLine("    for (var i = 0; i < parts.length; i++) { cur = cur[parts[i]]; }")
        sb.appendLine("    return cur; } catch (e) { return undefined; }")
        sb.appendLine("}")
        return sb.toString()
    }

    // ------------------------------------------- 4) criteria from hint/response

    /** Best-effort parse of the user success hint into structured criteria. */
    fun criteriaFromHint(hint: String): SuccessCriteria {
        if (hint.isBlank()) return SuccessCriteria()
        val anyTexts = mutableListOf<String>()
        val rules = mutableListOf<JsonRule>()
        var statusCodes = ""
        var regex = ""
        hint.split(',', '\n', '،').map { it.trim() }.filter { it.isNotEmpty() }.forEach { tok ->
            when {
                tok.startsWith("regex:", true) -> regex = tok.substring(6).trim()
                Regex("^\\d{3}$").matches(tok) -> statusCodes = tok
                Regex("^(code|status|كود|رمز)\\s*:?\\s*(\\d{3})$", RegexOption.IGNORE_CASE).matches(tok) ->
                    statusCodes = Regex("\\d{3}").find(tok)?.value ?: ""
                Regex("^[\\w.]+=[^=]+$").matches(tok) -> {
                    val idx = tok.indexOf('=')
                    rules.add(JsonRule(path = tok.substring(0, idx), op = "equals", value = tok.substring(idx + 1)))
                }
                else -> anyTexts.add(tok)
            }
        }
        return SuccessCriteria(
            statusCodes = statusCodes.ifBlank { "200-299" },
            anyTexts = anyTexts.joinToString("\n"),
            allTexts = "",
            regex = regex,
            jsonRules = rules,
            matchMode = if (anyTexts.isEmpty() && rules.isEmpty()) "ALL" else "ANY"
        )
    }

    /**
     * Infers the authoritative success criteria from the REAL live response.
     * Called right after a successful live test: what the API actually returns
     * defines what "correct response" means from now on.
     */
    fun inferCriteriaFromResponse(test: ScriptOutcome?, hintCriteria: SuccessCriteria): SuccessCriteria {
        val statusCodes = if (test != null && test.statusCode in 200..299) "200-299"
        else hintCriteria.statusCodes.ifBlank { "200-299" }

        val body = test?.responseBody ?: ""
        val rules = mutableListOf<JsonRule>()
        val parsed = try {
            if (body.isNotBlank()) JSONObject(body) else null
        } catch (e: Exception) { null }

        if (parsed != null) {
            // positive indicators observed in the real response
            sequenceOf("status", "state").forEach { k ->
                val v = parsed.opt(k)
                if (v is String && v.lowercase() in setOf("ok", "success", "success", "sent", "true", "approved")) {
                    rules.add(JsonRule(k, "equals", v))
                }
            }
            if (parsed.opt("success") == true) rules.add(JsonRule("success", "equals", "true"))
            if (parsed.opt("ok") == true) rules.add(JsonRule("ok", "equals", "true"))
            val err = parsed.opt("error")
            if (err == null || err == false) {
                // absence of error + 2xx is itself the success shape; keep as note
            }
        }
        // keep the user's own rules too — they are authoritative as well
        hintCriteria.jsonRules.forEach { r -> if (rules.none { it.path == r.path }) rules.add(r) }

        return SuccessCriteria(
            statusCodes = statusCodes,
            anyTexts = hintCriteria.anyTexts,
            allTexts = hintCriteria.allTexts,
            regex = hintCriteria.regex,
            jsonRules = rules,
            matchMode = "ALL"
        )
    }

    // ------------------------------------------------- 5) improvement variations

    private val variationKeys = listOf(
        "V1_JSON_CONTENT_TYPE",
        "V2_JSON_TO_FORM",
        "V3_FORM_TO_JSON",
        "V4_BROWSER_HEADERS",
        "V5_SLOWER_RETRY"
    )

    /** A concrete improvement applied to the request field. */
    data class Variation(val field: Field, val title: String)

    /** The chosen variation plus the index to resume from next time. */
    data class VariationPick(val variation: Variation?, val nextIndex: Int)

    /**
     * Next professional variation to try when the live test failed.
     * Scans the ordered variation list from [fromIndex], skipping the
     * inapplicable ones, and returns the first applicable variation plus
     * the index to resume from (so the same variation is never returned
     * twice). Returns variation=null when every reasonable fix was tried.
     */
    fun nextVariationFrom(
        original: Field,
        lastTest: ScriptOutcome?,
        fromIndex: Int
    ): VariationPick {
        val code = lastTest?.statusCode ?: -1
        val bodyIsJson = original.body?.trim()?.startsWith("{") == true && original.body?.trim()?.endsWith("}") == true
        val bodyIsForm = original.body?.contains('=') == true && !bodyIsJson
        val hasJsonCt = original.headers.any { it.key.equals("Content-Type", true) && it.value.contains("json", true) }

        var i = fromIndex
        while (i < variationKeys.size) {
            val pick: Variation? = when (variationKeys[i]) {
                "V1_JSON_CONTENT_TYPE" ->
                    if (bodyIsJson && !hasJsonCt) Variation(
                        original.copy(
                            headers = upsert(original.headers, "Content-Type", "application/json")
                        ),
                        "إضافة ترويسة Content-Type: application/json (متن JSON بلا تصريح نوع)"
                    ) else null

                "V2_JSON_TO_FORM" ->
                    if (bodyIsJson && (code == 400 || code == 415 || code == 422)) Variation(
                        original.copy(
                            headers = upsert(original.headers, "Content-Type", "application/x-www-form-urlencoded"),
                            body = jsonToForm(original.body ?: "")
                        ),
                        "تحويل المتن من JSON إلى form-urlencoded (الخدمة رفضت صيغة JSON)"
                    ) else null

                "V3_FORM_TO_JSON" ->
                    if (bodyIsForm && (code == 400 || code == 415 || code == 422)) Variation(
                        original.copy(
                            headers = upsert(original.headers, "Content-Type", "application/json"),
                            body = formToJson(original.body ?: "")
                        ),
                        "تحويل المتن من form إلى JSON (الخدمة رفضت صيغة form)"
                    ) else null

                "V4_BROWSER_HEADERS" -> {
                    val host = try {
                        Regex("https?://([^/]+)").find(original.url)?.groupValues?.get(1) ?: ""
                    } catch (e: Exception) { "" }
                    var h = original.headers
                    var changed = false
                    if (h.none { it.key.equals("Accept", true) }) { h = upsert(h, "Accept", "application/json, text/plain, */*"); changed = true }
                    if (h.none { it.key.equals("Accept-Language", true) }) { h = upsert(h, "Accept-Language", "ar-PS,ar;q=0.9,en;q=0.8"); changed = true }
                    if (host.isNotBlank() && h.none { it.key.equals("Origin", true) }) {
                        h = upsert(h, "Origin", "https://$host"); changed = true
                    }
                    if (host.isNotBlank() && h.none { it.key.equals("Referer", true) }) {
                        h = upsert(h, "Referer", "https://$host/"); changed = true
                    }
                    if (changed) Variation(
                        original.copy(headers = h),
                        "إضافة ترويسات المتصفح الناقصة (Accept/Origin/Referer) لمحاكاة طلب حقيقي"
                    ) else null
                }

                else -> null // V5: no safe variation left
            }
            if (pick != null) return VariationPick(pick, i + 1)
            i++
        }
        return VariationPick(null, i)
    }

    /** Builds the full plan: analyse → place target → write code → criteria. */
    fun plan(curl: String, targets: List<String>, successHint: String): Pair<Plan, Field> {
        val original = analyse(curl)
        val (placed, placement) = placeTarget(original, targets)
        val hintCriteria = criteriaFromHint(successHint)
        val script = generateScript(placed, hintCriteria)
        val host = try {
            Regex("https?://([^/]+)").find(original.url)?.groupValues?.get(1) ?: original.url.take(40)
        } catch (e: Exception) { "" }
        val understanding = "طلب ${placed.method} إلى $host — يُستبدل الرقم في: $placement."
        val notes = buildString {
            append("معايير مبدئية: HTTP 2xx")
            if (hintCriteria.anyTexts.isNotBlank()) append(" + نصوص: ${hintCriteria.anyTexts.replace('\n', ',')}")
            if (hintCriteria.jsonRules.isNotEmpty()) append(" + قواعد JSON (${hintCriteria.jsonRules.size})")
            append(". ستُستنتج المعايير النهائية من الاستجابة الحقيقية للاختبار الحي.")
        }
        val retry = RetryPolicy(
            maxAttemptsPerTarget = 3,
            maxAttemptsGlobal = 60,
            stopOnFirstSuccess = true,
            applyLearnedSpec = true,
            initialDelayMs = 2000,
            maxDelayMs = 45_000,
            backoffMultiplier = 1.8,
            respectAgentDelay = true
        )
        return Plan(
            understanding = understanding,
            script = script,
            criteria = hintCriteria,
            retry = retry,
            notes = notes,
            placement = placement
        ) to original
    }

    fun rebuildScript(field: Field, hintCriteria: SuccessCriteria): String =
        generateScript(field, hintCriteria)

    // ---------------------------------------------------------------- helpers

    private fun upsert(headers: List<KeyValuePair>, key: String, value: String): List<KeyValuePair> =
        headers.filter { !it.key.equals(key, true) } + KeyValuePair(key, value)

    private fun jsonToForm(json: String): String = try {
        val o = JSONObject(json)
        o.keys().asSequence().joinToString("&") { k ->
            urlEnc(k) + "=" + urlEnc(o.opt(k)?.toString() ?: "")
        }
    } catch (e: Exception) { json }

    private fun formToJson(form: String): String = try {
        val o = JSONObject()
        form.split('&').forEach { pair ->
            val i = pair.indexOf('=')
            if (i > 0) o.put(urlDec(pair.substring(0, i)), urlDec(pair.substring(i + 1)))
        }
        o.toString()
    } catch (e: Exception) { form }

    private fun urlEnc(s: String): String =
        java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun urlDec(s: String): String =
        java.net.URLDecoder.decode(s, "UTF-8")

    private fun js(s: String): String = buildString {
        append('"')
        s.forEach { c ->
            when {
                c == '\\' -> append("\\\\")
                c == '"' -> append("\\\"")
                c == '\n' -> append("\\n")
                c == '\r' -> {}
                c == '\t' -> append("\\t")
                c < ' ' -> {}
                else -> append(c)
            }
        }
        append('"')
    }

    companion object {
        const val PH = "{{target}}"
    }
}
