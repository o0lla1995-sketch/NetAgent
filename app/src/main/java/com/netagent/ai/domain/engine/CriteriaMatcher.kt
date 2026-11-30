package com.netagent.ai.domain.engine

import com.netagent.ai.domain.model.CriteriaResult
import com.netagent.ai.domain.model.HttpResult
import com.netagent.ai.domain.model.JsonRule
import com.netagent.ai.domain.model.SuccessCriteria
import org.json.JSONArray
import org.json.JSONObject
import java.util.regex.Pattern

/**
 * Local, autonomous success verification: matches the real response against
 * the user-defined criteria. This verdict is FINAL — the LLM agent can advise,
 * but it can never override the local criteria.
 */
object CriteriaMatcher {

    /** "200-299,418" -> [200..299, 418..418]; empty input -> 2xx only. */
    fun parseStatusRanges(spec: String): List<IntRange> {
        val ranges = spec.split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { part ->
                val m = Regex("^(\\d{3})\\s*[-–]\\s*(\\d{3})$").find(part)
                if (m != null) {
                    val a = m.groupValues[1].toInt(); val b = m.groupValues[2].toInt()
                    if (a <= b) a..b else null
                } else {
                    val code = part.toIntOrNull()
                    if (code != null) code..code else null
                }
            }
        return ranges.ifEmpty { listOf(200..299) }
    }

    fun evaluate(result: HttpResult, criteria: SuccessCriteria): CriteriaResult {
        val checks = mutableListOf<Check>()

        // 1) Status code check (always enforced when criteria define ranges).
        val ranges = parseStatusRanges(criteria.statusCodes)
        val statusPassed = result.networkError == null && result.statusCode > 0 &&
            ranges.any { result.statusCode in it }
        checks.add(
            Check(
                "HTTP ${if (result.networkError != null) "خطأ شبكة" else result.statusCode} ∈ ${criteria.statusCodes}",
                statusPassed
            )
        )

        // 2) Text/JSON groups — combined with ANY or ALL semantics.
        val groups = mutableListOf<Pair<String, Boolean>>()
        val body = result.body

        val anyLines = lines(criteria.anyTexts)
        if (anyLines.isNotEmpty()) {
            groups.add("أي من النصوص" to anyLines.any { body.contains(it, ignoreCase = true) })
        }
        val allLines = lines(criteria.allTexts)
        if (allLines.isNotEmpty()) {
            groups.add("كل النصوص" to allLines.all { body.contains(it, ignoreCase = true) })
        }
        if (criteria.regex.isNotBlank()) {
            val regexOk = try {
                Pattern.compile(criteria.regex).matcher(body).find()
            } catch (e: Exception) {
                false
            }
            groups.add("Regex" to regexOk)
        }
        if (criteria.jsonRules.isNotEmpty()) {
            groups.add("قواعد JSON" to criteria.jsonRules.all { evalJsonRule(body, it) })
        }

        groups.forEach { checks.add(Check(it.first, it.second)) }

        val textPassed = when {
            groups.isEmpty() -> true
            criteria.isAnyAll -> groups.any { it.second }
            else -> groups.all { it.second }
        }

        val passed = statusPassed && textPassed
        return CriteriaResult(passed = passed, checks = checks.map { com.netagent.ai.domain.model.CheckResult(it.label, it.passed) })
    }

    fun summaryOf(result: CriteriaResult): String =
        result.checks.joinToString(" | ") { (if (it.passed) "✔" else "✘") + " " + it.label }

    private fun lines(text: String): List<String> =
        text.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }

    private data class Check(val label: String, val passed: Boolean)

    /** Dotted JSON path with numeric segments addressing arrays: a.items.0.id */
    private fun evalJsonRule(body: String, rule: JsonRule): Boolean {
        if (body.isBlank()) return false
        val root = try {
            if (body.trimStart().startsWith("[")) JSONArray(body) else JSONObject(body)
        } catch (e: Exception) {
            return false
        }
        val node = resolvePath(root, rule.path) ?: return false
        val actual = when (node) {
            is String -> node
            else -> node.toString()
        }
        return when (rule.op.lowercase()) {
            "exists" -> true
            "equals", "=" , "==" -> actual.trim() == rule.value.trim()
            "contains" -> actual.contains(rule.value, ignoreCase = true)
            "not_equals", "!=" -> actual.trim() != rule.value.trim()
            else -> false
        }
    }

    private fun resolvePath(root: Any, path: String): Any? {
        var node: Any? = root
        val segments = path.split('.').map { it.trim() }.filter { it.isNotEmpty() }
        for (seg in segments) {
            node = when (node) {
                is JSONObject -> node.opt(seg)
                is JSONArray -> seg.toIntOrNull()?.let { idx ->
                    if (idx in 0 until node.length()) node.get(idx) else null
                }
                else -> null
            } ?: return null
        }
        return node
    }
}
