package com.netagent.ai.data.remote

import com.netagent.ai.domain.engine.DecisionParser
import com.netagent.ai.domain.model.AgentAdvice
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Thin client for the Gemini generateContent API with strict-JSON output.
 * Runs synchronously; the engine calls it from an IO coroutine.
 */
class GeminiClient {

    data class GeminiOutcome(
        val advice: AgentAdvice?,   // null when parsing failed
        val raw: String,
        val error: String?          // non-null on transport/API error
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun consult(model: String, apiKey: String, prompt: String): GeminiOutcome {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("role", "user").put(
                    "parts", JSONArray().put(JSONObject().put("text", prompt))
                )
            ))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.15)
                put("maxOutputTokens", 700)
                put("responseMimeType", "application/json")
            })
        }

        var lastError: String? = null
        var lastRaw = ""
        // One retry on transport/5xx/429 — the agent loop must stay resilient.
        repeat(2) { attempt ->
            if (attempt == 1) Thread.sleep(3_000)
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("x-goog-api-key", apiKey)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                http.newCall(request).execute().use { response ->
                    val text = response.body?.string() ?: ""
                    if (response.isSuccessful) {
                        lastRaw = extractModelText(text)
                        return GeminiOutcome(DecisionParser.parse(lastRaw), lastRaw, null)
                    }
                    lastError = "HTTP ${response.code}: ${errorFrom(text)}"
                    if (response.code in 500..599 || response.code == 429) {
                        return@repeat  // retry
                    }
                    return GeminiOutcome(null, text, lastError) // 4xx: do not retry
                }
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
            }
        }
        return GeminiOutcome(null, lastRaw, lastError)
    }

    /** Lightweight connectivity probe used by the settings screen. */
    fun ping(model: String, apiKey: String): GeminiOutcome =
        consult(model, apiKey, "Reply with the exact JSON {\"status\":\"ok\"} and nothing else.")

    private fun extractModelText(responseBody: String): String {
        return try {
            val o = JSONObject(responseBody)
            val parts = o.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
            sb.toString()
        } catch (e: Exception) {
            ""
        }
    }

    private fun errorFrom(body: String): String = try {
        JSONObject(body).getJSONObject("error").optString("message", body.take(200))
    } catch (e: Exception) {
        body.take(200)
    }
}
