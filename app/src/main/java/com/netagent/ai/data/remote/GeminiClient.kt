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
 *
 * v3 fixes:
 *  - maxOutputTokens raised 700 -> 8192: real-world cURLs (long Cookie headers)
 *    produce mission scripts far beyond 700 tokens; the old cap truncated the
 *    JSON mid-way and the programmer loop misread that as "bad model output".
 *  - API error bodies are NO LONGER returned as `raw` (the old behaviour fed
 *    the error HTML/JSON into the script parser — the source of the confusing
 *    "خطأ في استجابة النموذج" the user saw).
 *  - finishReason=MAX_TOKENS is surfaced explicitly instead of a parse error.
 *  - Typed error kinds so the UI can tell the user exactly what to fix.
 */
class GeminiClient {

    enum class Kind { OK, KEY_INVALID, RATE_LIMIT, SERVER, NETWORK, TRUNCATED, BAD_OUTPUT, UNKNOWN }

    data class GeminiOutcome(
        val advice: AgentAdvice?,   // non-null only when strict JSON parsed
        val raw: String,            // model text (empty on transport/API error)
        val error: String?,         // non-null on any failure
        val kind: Kind,
        val finishReason: String? = null
    ) {
        val ok: Boolean get() = error == null
    }

    data class TextOutcome(
        val text: String,
        val error: String?,
        val kind: Kind
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun consult(
        model: String,
        apiKey: String,
        prompt: String,
        systemInstruction: String? = null,
        maxOutputTokens: Int = 8192
    ): GeminiOutcome {
        if (apiKey.isBlank()) {
            return GeminiOutcome(null, "", "لا يوجد مفتاح Gemini — الوضع المحلي فقط", Kind.KEY_INVALID)
        }
        val textOutcome = callModel(model, apiKey, prompt, systemInstruction, maxOutputTokens)
        if (textOutcome.error != null) {
            return GeminiOutcome(null, "", textOutcome.error, textOutcome.kind)
        }
        val advice = DecisionParser.parse(textOutcome.text)
        val kind = if (advice == null) Kind.BAD_OUTPUT else Kind.OK
        val error = if (advice == null) "تعذر تفسير مخرجات النموذج كقرار صالح" else null
        return GeminiOutcome(advice, textOutcome.text, error, kind)
    }

    /** Raw-text call — used by the agent-programmer (it parses richer JSON itself). */
    fun consultText(
        model: String,
        apiKey: String,
        prompt: String,
        systemInstruction: String? = null,
        maxOutputTokens: Int = 8192
    ): TextOutcome {
        if (apiKey.isBlank()) {
            return TextOutcome("", "لا يوجد مفتاح Gemini — الوضع المحلي فقط", Kind.KEY_INVALID)
        }
        return callModel(model, apiKey, prompt, systemInstruction, maxOutputTokens)
    }

    /** Lightweight connectivity probe used by the settings screen. */
    fun ping(model: String, apiKey: String): TextOutcome =
        callModel(
            model, apiKey,
            "Reply with the exact JSON {\"status\":\"ok\"} and nothing else.",
            systemInstruction = null,
            maxOutputTokens = 64
        )

    // ------------------------------------------------------------------ core

    private fun callModel(
        model: String,
        apiKey: String,
        prompt: String,
        systemInstruction: String?,
        maxOutputTokens: Int
    ): TextOutcome {
        if (apiKey.isBlank()) return TextOutcome("", "لا يوجد مفتاح Gemini", Kind.KEY_INVALID)

        val payload = JSONObject().apply {
            if (!systemInstruction.isNullOrBlank()) {
                put(
                    "systemInstruction", JSONObject().put(
                        "parts", JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
            }
            put(
                "contents", JSONArray().put(
                    JSONObject().put("role", "user").put(
                        "parts", JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.15)
                put("maxOutputTokens", maxOutputTokens)
                put("responseMimeType", "application/json")
            })
        }

        var lastError: String? = null
        var lastKind = Kind.UNKNOWN
        // One retry on transport/5xx/429 — the agent loop must stay resilient.
        repeat(2) { attempt ->
            if (attempt == 1) {
                try { Thread.sleep(3_000) } catch (_: InterruptedException) { }
            }
            try {
                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                    .header("x-goog-api-key", apiKey)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                http.newCall(request).execute().use { response ->
                    val text = response.body?.string() ?: ""
                    if (response.isSuccessful) {
                        val body = parseBody(text)
                        val finish = body.second
                        val modelText = body.first
                        if (finish == "MAX_TOKENS") {
                            return TextOutcome(
                                modelText,
                                "النموذج قطع إخراجه قبل اكتمال JSON (MAX_TOKENS) — جرّب تبسيط الطلب",
                                Kind.TRUNCATED
                            )
                        }
                        if (modelText.isBlank()) {
                            return TextOutcome(
                                "", "رد النموذج فارغ (قد يكون حجب المحتوى: finishReason=$finish)",
                                Kind.BAD_OUTPUT
                            )
                        }
                        return TextOutcome(modelText, null, Kind.OK)
                    }
                    val kind = classify(response.code, text)
                    lastKind = kind
                    lastError = "HTTP ${response.code}: ${messageOf(kind, text)}"
                    if (response.code in 500..599 || response.code == 429) {
                        return@repeat  // retry
                    }
                    return TextOutcome("", lastError, kind) // 4xx: do not retry
                }
            } catch (e: Exception) {
                lastKind = Kind.NETWORK
                lastError = "تعذر الوصول للنموذج: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return TextOutcome("", lastError ?: "فشل غير معروف", lastKind)
    }

    private fun parseBody(responseBody: String): Pair<String, String?> {
        return try {
            val o = JSONObject(responseBody)
            val candidate = o.getJSONArray("candidates").getJSONObject(0)
            val finish = candidate.optString("finishReason")
            val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
            }
            sb.toString() to finish
        } catch (e: Exception) {
            "" to "PARSE_ERROR"
        }
    }

    private fun classify(code: Int, body: String): Kind = when {
        code == 429 -> Kind.RATE_LIMIT
        code in 500..599 -> Kind.SERVER
        code == 400 && body.contains("API key", ignoreCase = true) -> Kind.KEY_INVALID
        code == 400 && body.contains("API_KEY_INVALID", ignoreCase = true) -> Kind.KEY_INVALID
        code == 401 || code == 403 -> Kind.KEY_INVALID
        else -> Kind.UNKNOWN
    }

    private fun messageOf(kind: Kind, body: String): String = when (kind) {
        Kind.KEY_INVALID -> "المفتاح غير صالح أو منتهي — أضف مفتاح Gemini صالحاً من الإعدادات"
        Kind.RATE_LIMIT -> "تم تجاوز حصة النموذج مؤقتاً (429) — سيعاد تلقائياً"
        Kind.SERVER -> "خطأ في خوادم Gemini مؤقتاً"
        else -> try {
            JSONObject(body).getJSONObject("error").optString("message", body.take(200))
        } catch (e: Exception) {
            body.take(200)
        }
    }
}
