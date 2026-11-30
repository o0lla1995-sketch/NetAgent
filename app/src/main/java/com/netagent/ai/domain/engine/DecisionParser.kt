package com.netagent.ai.domain.engine

import com.netagent.ai.domain.model.AgentAdvice
import com.netagent.ai.domain.model.JsonCodecs
import com.netagent.ai.domain.model.RequestMods
import org.json.JSONObject

/**
 * Defensive parser for the agent's strict-JSON decision: strips code fences,
 * extracts the outermost JSON object, and tolerates missing fields.
 */
object DecisionParser {

    fun parse(text: String): AgentAdvice? {
        val cleaned = stripFences(text)
        val jsonText = findJsonObject(cleaned) ?: return null
        return try {
            val o = JSONObject(jsonText)
            val decision = o.optString("decision", "RETRY")
            val reason = o.optString("reason", o.optString("explanation", ""))
            val delay = if (o.has("next_delay_ms") && !o.isNull("next_delay_ms")) {
                o.optLong("next_delay_ms", -1L).takeIf { it > 0 }
            } else null
            val mods = JsonCodecs.modsFromJson(o.optJSONObject("modifications"))
            AgentAdvice(
                decision = decision,
                reason = reason,
                nextDelayMs = delay,
                modifications = mods ?: RequestMods()
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun stripFences(text: String): String =
        text.trim()
            .removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            .removeSuffix("```")
            .trim()

    private fun findJsonObject(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (escaped) { escaped = false; continue }
            when {
                inString && c == '\\' -> escaped = true
                c == '"' -> inString = !inString
                !inString && c == '{' -> depth++
                !inString && c == '}' -> {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
        }
        // Unbalanced (truncated output) — try the best effort.
        return if (start < text.length) text.substring(start) + "}" else null
    }
}
