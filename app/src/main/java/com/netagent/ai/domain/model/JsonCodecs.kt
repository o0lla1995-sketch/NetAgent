package com.netagent.ai.domain.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON codecs built on the platform org.json package — no reflection,
 * no extra dependencies, safe to keep inside Room columns.
 */
object JsonCodecs {

    // ---------- RequestSpec ----------

    fun RequestSpec.toJson(): String {
        val o = JSONObject()
        o.put("method", method)
        o.put("url", url)
        val h = JSONArray()
        headers.forEach { h.put(JSONObject().put("k", it.key).put("v", it.value)) }
        o.put("headers", h)
        o.put("body", body ?: JSONObject.NULL)
        o.put("timeoutMs", timeoutMs)
        o.put("followRedirects", followRedirects)
        o.put("insecureTls", insecureTls)
        return o.toString()
    }

    fun requestSpecFromJson(json: String): RequestSpec {
        val o = JSONObject(json)
        val headers = mutableListOf<KeyValuePair>()
        val h = o.optJSONArray("headers") ?: JSONArray()
        for (i in 0 until h.length()) {
            val e = h.getJSONObject(i)
            headers.add(KeyValuePair(e.optString("k"), e.optString("v")))
        }
        return RequestSpec(
            method = o.optString("method", "GET").ifBlank { "GET" },
            url = o.optString("url", ""),
            headers = headers,
            body = if (o.isNull("body")) null else o.optString("body"),
            timeoutMs = o.optLong("timeoutMs", 30_000L),
            followRedirects = o.optBoolean("followRedirects", true),
            insecureTls = o.optBoolean("insecureTls", false)
        )
    }

    // ---------- SuccessCriteria ----------

    fun SuccessCriteria.toJson(): String {
        val o = JSONObject()
        o.put("statusCodes", statusCodes)
        o.put("anyTexts", anyTexts)
        o.put("allTexts", allTexts)
        o.put("regex", regex)
        val r = JSONArray()
        jsonRules.forEach { rule ->
            r.put(JSONObject().put("path", rule.path).put("op", rule.op).put("value", rule.value))
        }
        o.put("jsonRules", r)
        o.put("matchMode", matchMode)
        return o.toString()
    }

    fun criteriaFromJson(json: String): SuccessCriteria {
        val o = JSONObject(json)
        val rules = mutableListOf<JsonRule>()
        val r = o.optJSONArray("jsonRules") ?: JSONArray()
        for (i in 0 until r.length()) {
            val e = r.getJSONObject(i)
            rules.add(JsonRule(e.optString("path"), e.optString("op", "exists"), e.optString("value")))
        }
        return SuccessCriteria(
            statusCodes = o.optString("statusCodes", "200-299"),
            anyTexts = o.optString("anyTexts", ""),
            allTexts = o.optString("allTexts", ""),
            regex = o.optString("regex", ""),
            jsonRules = rules,
            matchMode = o.optString("matchMode", "ANY")
        )
    }

    // ---------- RetryPolicy ----------

    fun RetryPolicy.toJson(): String {
        val o = JSONObject()
        o.put("maxAttemptsPerTarget", maxAttemptsPerTarget)
        o.put("maxAttemptsGlobal", maxAttemptsGlobal)
        o.put("stopOnFirstSuccess", stopOnFirstSuccess)
        o.put("applyLearnedSpec", applyLearnedSpec)
        o.put("initialDelayMs", initialDelayMs)
        o.put("maxDelayMs", maxDelayMs)
        o.put("backoffMultiplier", backoffMultiplier)
        o.put("respectAgentDelay", respectAgentDelay)
        return o.toString()
    }

    fun retryPolicyFromJson(json: String): RetryPolicy {
        val o = JSONObject(json)
        return RetryPolicy(
            maxAttemptsPerTarget = o.optInt("maxAttemptsPerTarget", 3),
            maxAttemptsGlobal = o.optInt("maxAttemptsGlobal", 50),
            stopOnFirstSuccess = o.optBoolean("stopOnFirstSuccess", true),
            applyLearnedSpec = o.optBoolean("applyLearnedSpec", true),
            initialDelayMs = o.optLong("initialDelayMs", 2_000L),
            maxDelayMs = o.optLong("maxDelayMs", 45_000L),
            backoffMultiplier = o.optDouble("backoffMultiplier", 1.8),
            respectAgentDelay = o.optBoolean("respectAgentDelay", true)
        )
    }

    // ---------- AgentConfig ----------

    fun AgentConfig.toJson(): String {
        val o = JSONObject()
        o.put("enabled", enabled)
        o.put("model", model)
        o.put("historyWindow", historyWindow)
        return o.toString()
    }

    fun agentConfigFromJson(json: String): AgentConfig {
        val o = JSONObject(json)
        return AgentConfig(
            enabled = o.optBoolean("enabled", true),
            model = o.optString("model", "gemini-flash-lite-latest"),
            historyWindow = o.optInt("historyWindow", 4)
        )
    }

    // ---------- RequestMods (agent output, defensively parsed) ----------

    fun modsFromJson(o: JSONObject?): RequestMods? {
        if (o == null) return null
        fun str(k: String): String? {
            val v = o.optString(k, "")
            return if (o.has(k) && !o.isNull(k) && v.isNotBlank()) v else null
        }
        val setHeaders = mutableListOf<KeyValuePair>()
        val sh = o.optJSONObject("headers")
        if (sh != null) {
            for (key in sh.keys()) setHeaders.add(KeyValuePair(key, sh.optString(key)))
        }
        val remove = mutableListOf<String>()
        val rh = o.optJSONArray("remove_headers")
        if (rh != null) for (i in 0 until rh.length()) {
            val v = rh.optString(i); if (v.isNotBlank()) remove.add(v)
        }
        val timeout = o.optLong("timeout_ms", -1L)
        return RequestMods(
            method = str("method"),
            url = str("url"),
            body = str("body"),
            userAgent = str("user_agent"),
            timeoutMs = if (timeout > 0) timeout else null,
            setHeaders = setHeaders,
            removeHeaders = remove
        )
    }

    fun modsToSummaryJson(mods: RequestMods?): String {
        if (mods == null) return ""
        val o = JSONObject()
        mods.method?.let { o.put("method", it) }
        mods.url?.let { o.put("url", it) }
        mods.body?.let { o.put("body", it) }
        mods.userAgent?.let { o.put("user_agent", it) }
        mods.timeoutMs?.let { o.put("timeout_ms", it) }
        if (mods.setHeaders.isNotEmpty()) {
            val h = JSONObject()
            mods.setHeaders.forEach { h.put(it.key, it.value) }
            o.put("headers", h)
        }
        if (mods.removeHeaders.isNotEmpty()) o.put("remove_headers", JSONArray(mods.removeHeaders))
        return o.toString()
    }
}
