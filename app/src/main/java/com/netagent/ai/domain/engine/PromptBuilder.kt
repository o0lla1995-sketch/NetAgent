package com.netagent.ai.domain.engine

import com.netagent.ai.data.db.AttemptLogEntity
import com.netagent.ai.domain.model.AgentConfig
import com.netagent.ai.domain.model.CriteriaResult
import com.netagent.ai.domain.model.HttpResult
import com.netagent.ai.domain.model.RequestSpec
import com.netagent.ai.domain.model.RetryPolicy
import com.netagent.ai.domain.model.SuccessCriteria
import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds the decision-loop prompt sent to Gemini: full execution context,
 * previous attempts, and the exact JSON contract the agent must return.
 */
object PromptBuilder {

    fun buildConsultPrompt(
        missionName: String,
        target: String,
        attemptNo: Int,
        maxAttempts: Int,
        remainingGlobal: Int,
        criteria: SuccessCriteria,
        criteriaResult: CriteriaResult,
        effectiveSpec: RequestSpec,
        result: HttpResult,
        history: List<AttemptLogEntity>,
        policy: RetryPolicy,
        agent: AgentConfig
    ): String {
        val sb = StringBuilder()
        sb.append(
            """You are NetAgent, an autonomous network-operations manager running on Android.
Your job: diagnose why the HTTP request below FAILED its success criteria and decide the next action.
You are in a retry loop. The local criteria matcher is the FINAL authority on success; never claim SUCCESS unless the criteria details already show a pass.

## Mission
Name: ${sanitize(missionName)}
Target: ${sanitize(target)}
Attempt: $attemptNo / $maxAttempts (remaining global budget: $remainingGlobal)

## Success criteria (authoritative)
${criteriaJson(criteria)}

## Local verdict for the last attempt: FAILED
${criteriaResult.checks.joinToString("\n") { "- ${if (it.passed) "PASS" else "FAIL"}: ${sanitize(it.label)}" }}

## Last request actually sent
${specJson(effectiveSpec)}

## Last response
${responseJson(result)}

## Previous attempts on this target
${historyJson(history, agent.historyWindow)}

## Retry policy
- backoff: start ${policy.initialDelayMs}ms, x${policy.backoffMultiplier}, max ${policy.maxDelayMs}ms
${if (policy.respectAgentDelay) "- your next_delay_ms will be honoured" else "- fixed local backoff (your delay ignored)"}

## Decision rules
- RETRY: a concrete modification could plausibly satisfy the criteria. Always provide it.
  Typical fixes: change method, fix JSON body shape/format, add/replace headers, change Content-Type,
  set a browser User-Agent, adjust URL/path, add auth header, change status expectations only is NOT allowed (criteria are fixed).
- FAIL: this target can never succeed (invalid target, permanent auth, hard block). Stop early to save budget.
- SUCCESS: only if the local checks above already passed (rare).

Use the placeholder {{target}} wherever the target value belongs, so the same modification works for other targets.
Keep the rest of the request structure unchanged unless a change is required.

## Output — STRICT JSON ONLY, no markdown, no extra text:
{"decision":"RETRY|FAIL|SUCCESS","reason":"<=240 chars, concrete diagnosis","next_delay_ms":<int ms>,
 "modifications":{"method":"...","url":"...","body":"...","user_agent":"...",
  "headers":{"Name":"value"},"remove_headers":["Name"],"timeout_ms":<int seconds>}}
Include ONLY the modification fields you actually change. Omit "modifications" for FAIL/SUCCESS.
""".trimIndent()
        )
        return sb.toString()
    }

    private fun sanitize(s: String): String =
        s.replace("\r", " ").replace('\n', ' ').take(300)

    private fun criteriaJson(c: SuccessCriteria): String {
        val o = JSONObject()
        o.put("status_codes_in", c.statusCodes)
        if (c.anyTexts.isNotBlank()) o.put("body_contains_any", c.anyTexts)
        if (c.allTexts.isNotBlank()) o.put("body_contains_all", c.allTexts)
        if (c.regex.isNotBlank()) o.put("body_regex", c.regex)
        if (c.jsonRules.isNotEmpty()) {
            val r = JSONArray()
            c.jsonRules.forEach {
                r.put(JSONObject().put("path", it.path).put("op", it.op).put("value", it.value))
            }
            o.put("json_rules", r)
        }
        o.put("text_groups_combination", if (c.isAnyAll) "ANY" else "ALL")
        return o.toString()
    }

    private fun specJson(s: RequestSpec): String {
        val o = JSONObject()
        o.put("method", s.method)
        o.put("url", s.url.take(800))
        val h = JSONObject()
        s.headerMap().forEach { (k, v) -> h.put(k, v.take(300)) }
        o.put("headers", h)
        s.body?.let { o.put("body", it.take(1500)) }
        o.put("timeout_ms", s.timeoutMs)
        o.put("follow_redirects", s.followRedirects)
        return o.toString()
    }

    private fun responseJson(r: HttpResult): String {
        val o = JSONObject()
        if (r.networkError != null) o.put("transport_error", sanitize(r.networkError))
        o.put("status_code", r.statusCode)
        val h = JSONObject()
        r.headers.entries.take(20).forEach { (k, v) -> h.put(k, v.take(200)) }
        o.put("headers", h)
        o.put("body_first_3kb", r.body.take(3072))
        o.put("latency_ms", r.latencyMs)
        return o.toString()
    }

    private fun historyJson(history: List<AttemptLogEntity>, window: Int): String {
        if (history.isEmpty()) return "(none)"
        val arr = JSONArray()
        history.takeLast(window).forEach { log ->
            arr.put(
                JSONObject()
                    .put("attempt", log.attemptNo)
                    .put("status_code", log.statusCode)
                    .put("criteria_passed", log.criteriaPassed)
                    .put("agent_decision", log.agentDecision)
                    .put("agent_reason", sanitize(log.agentReason))
                    .put("mods", log.agentModJson.take(600))
                    .put("transport_error", sanitize(log.networkError))
            )
        }
        return arr.toString()
    }
}
