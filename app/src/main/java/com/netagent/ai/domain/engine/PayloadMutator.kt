package com.netagent.ai.domain.engine

import com.netagent.ai.domain.model.KeyValuePair
import com.netagent.ai.domain.model.RequestMods
import com.netagent.ai.domain.model.RequestSpec
import kotlin.random.Random

/**
 * Applies the agent's concrete modifications to the working REQUEST TEMPLATE
 * (before target substitution). Modifications accumulate across retries.
 */
object PayloadMutator {

    private val USER_AGENT_POOL = listOf(
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36",
        "okhttp/4.12.0"
    )

    fun apply(template: RequestSpec, mods: RequestMods?): RequestSpec {
        if (mods == null) return template
        var spec = template

        mods.method?.let { m ->
            val upper = m.trim().uppercase()
            if (upper in setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")) {
                spec = spec.copy(method = upper)
            }
        }
        mods.url?.takeIf { it.isNotBlank() }?.let { spec = spec.copy(url = it.trim()) }
        mods.body?.let { spec = spec.copy(body = it) }
        mods.timeoutMs?.let { t ->
            spec = spec.copy(timeoutMs = t.coerceIn(5_000L, 180_000L))
        }

        // User-Agent: replace existing (case-insensitive) or add.
        mods.userAgent?.takeIf { it.isNotBlank() }?.let { ua ->
            spec = upsertHeader(spec, "User-Agent", ua)
        }

        // Generic headers: replace or add.
        mods.setHeaders.filter { it.key.isNotBlank() }.forEach { h ->
            spec = upsertHeader(spec, h.key.trim(), h.value)
        }

        // Removals.
        if (mods.removeHeaders.isNotEmpty()) {
            val lowered = mods.removeHeaders.map { it.trim().lowercase() }.toSet()
            spec = spec.copy(headers = spec.headers.filter { it.key.trim().lowercase() !in lowered })
        }
        return spec
    }

    /**
     * Local fallback strategy when the LLM is unreachable: rotate the
     * User-Agent so the next attempt looks different to the remote peer.
     */
    fun localFallbackMods(current: RequestSpec): RequestMods {
        val currentUa = current.headers.firstOrNull { it.key.equals("User-Agent", true) }?.value
        val candidates = USER_AGENT_POOL.filter { it != currentUa }
        val ua = candidates[Random.nextInt(candidates.size)]
        return RequestMods(userAgent = ua)
    }

    fun randomUserAgent(): String = USER_AGENT_POOL[Random.nextInt(USER_AGENT_POOL.size)]

    private fun upsertHeader(spec: RequestSpec, key: String, value: String): RequestSpec {
        val headers = spec.headers.toMutableList()
        val idx = headers.indexOfFirst { it.key.trim().equals(key, ignoreCase = true) }
        if (idx >= 0) headers[idx] = KeyValuePair(key, value) else headers.add(KeyValuePair(key, value))
        return spec.copy(headers = headers)
    }
}

/** Substitutes the current target into the template right before execution. */
object TargetSubstitution {
    private const val TOKEN_CANONICAL = "{{target}}"
    private const val TOKEN_ALT = "{target}"

    fun text(input: String, target: String): String =
        input.replace(TOKEN_CANONICAL, target, ignoreCase = true)
            .replace(TOKEN_ALT, target, ignoreCase = true)

    fun spec(template: RequestSpec, target: String): RequestSpec = template.copy(
        url = text(template.url, target),
        body = template.body?.let { text(it, target) },
        headers = template.headers.map { KeyValuePair(it.key, text(it.value, target)) }
    )
}
