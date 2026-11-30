package com.netagent.ai.domain.engine

import com.netagent.ai.domain.model.KeyValuePair
import com.netagent.ai.domain.model.RequestSpec

/**
 * Smart cURL command -> RequestSpec converter.
 * Tokenises the command line the way a shell would (respecting single and
 * double quotes) and maps the common cURL flags onto the request template.
 */
object CurlParser {

    data class ParseResult(
        val spec: RequestSpec?,
        val warnings: List<String>
    )

    fun parse(command: String): ParseResult {
        val warnings = mutableListOf<String>()
        val tokens = tokenize(command.trim())
        if (tokens.isEmpty()) return ParseResult(null, listOf("empty"))

        var method: String? = null
        var url: String = ""
        val headers = mutableListOf<KeyValuePair>()
        val dataParts = mutableListOf<String>()
        var userAgent: String? = null
        var cookie: String? = null
        var referer: String? = null
        var basicAuth: String? = null
        var followRedirects = false
        var insecure = false
        var timeoutSec: Long = -1
        var i = 0

        val urlRegex = Regex("^(https?://|www\\.)", RegexOption.IGNORE_CASE)

        while (i < tokens.size) {
            val t = tokens[i]
            when {
                t == "-X" || t == "--request" -> {
                    method = tokens.getOrNull(i + 1)?.uppercase(); i += 2
                }
                t.startsWith("-X") && t.length > 2 -> {
                    method = t.substring(2).uppercase(); i += 1
                }
                t == "-H" || t == "--header" -> {
                    tokens.getOrNull(i + 1)?.let { h -> headers.add(splitHeader(h)) }; i += 2
                }
                t.startsWith("--header=") -> {
                    headers.add(splitHeader(t.removePrefix("--header="))); i += 1
                }
                t == "-d" || t == "--data" || t == "--data-raw" || t == "--data-binary" ||
                    t == "--data-ascii" -> {
                    tokens.getOrNull(i + 1)?.let { dataParts.add(it) }; i += 2
                }
                t.startsWith("--data=") -> { dataParts.add(t.removePrefix("--data=")); i += 1 }
                t.startsWith("--data-raw=") -> { dataParts.add(t.removePrefix("--data-raw=")); i += 1 }
                t == "--data-urlencode" -> {
                    tokens.getOrNull(i + 1)?.let { dataParts.add(it) }; i += 2
                }
                t == "-A" || t == "--user-agent" -> {
                    userAgent = tokens.getOrNull(i + 1); i += 2
                }
                t.startsWith("--user-agent=") -> {
                    userAgent = t.removePrefix("--user-agent="); i += 1
                }
                t == "-b" || t == "--cookie" -> {
                    cookie = tokens.getOrNull(i + 1); i += 2
                }
                t == "-e" || t == "--referer" -> {
                    referer = tokens.getOrNull(i + 1); i += 2
                }
                t == "-u" || t == "--user" -> {
                    basicAuth = tokens.getOrNull(i + 1); i += 2
                }
                t == "-m" || t == "--max-time" -> {
                    timeoutSec = tokens.getOrNull(i + 1)?.toLongOrNull() ?: -1; i += 2
                }
                t == "-L" || t == "--location" -> { followRedirects = true; i += 1 }
                t == "-k" || t == "--insecure" -> { insecure = true; i += 1 }
                t == "--compressed" || t == "-s" || t == "--silent" || t == "-S" ||
                    t == "--show-error" || t == "-i" || t == "--include" || t == "-v" ||
                    t == "--verbose" || t == "-f" || t == "--fail" -> {
                    warnings += "ignored flag: $t"; i += 1
                }
                t.startsWith("-") && t != "-" -> {
                    warnings += "unknown flag: $t"; i += 1
                }
                else -> {
                    if (url.isBlank() && (urlRegex.containsMatchIn(t) || t.contains('.'))) {
                        url = t
                    } else {
                        warnings += "ignored argument: $t"
                    }
                    i += 1
                }
            }
        }

        if (url.isBlank()) return ParseResult(null, listOf("missing URL"))
        if (!urlRegex.containsMatchIn(url)) url = "https://$url"

        if (method == null) {
            method = if (dataParts.isEmpty()) "GET" else "POST"
        }
        if (dataParts.isNotEmpty() && method == "GET") {
            method = "POST"
            warnings += "data with GET, promoted to POST"
        }
        if (method == "GET" && headers.none { it.key.equals("Content-Type", true) } && dataParts.isNotEmpty()) {
            headers.add(KeyValuePair("Content-Type", "application/x-www-form-urlencoded"))
        }

        userAgent?.let { headers.add(KeyValuePair("User-Agent", it)) }
        cookie?.let { headers.add(KeyValuePair("Cookie", it)) }
        referer?.let { headers.add(KeyValuePair("Referer", it)) }
        basicAuth?.let {
            val token = android.util.Base64.encodeToString(
                it.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP
            )
            headers.add(KeyValuePair("Authorization", "Basic $token"))
        }

        val body = dataParts.joinToString("&").ifBlank { null }

        return ParseResult(
            RequestSpec(
                method = method,
                url = url,
                headers = headers,
                body = body,
                timeoutMs = if (timeoutSec > 0) timeoutSec * 1000 else 30_000L,
                followRedirects = followRedirects,
                insecureTls = insecure
            ),
            warnings
        )
    }

    private fun splitHeader(raw: String): KeyValuePair {
        val idx = raw.indexOf(':')
        return if (idx > 0) {
            KeyValuePair(raw.substring(0, idx).trim(), raw.substring(idx + 1).trim())
        } else {
            KeyValuePair(raw.trim(), "")
        }
    }

    /** Shell-like tokeniser: single/double quoted spans are preserved verbatim. */
    private fun tokenize(input: String): List<String> {
        val out = mutableListOf<String>()
        var current = StringBuilder()
        var quote: Char? = null
        var hasCurrent = false

        fun push() {
            if (hasCurrent) {
                out.add(current.toString())
                current = StringBuilder()
                hasCurrent = false
            }
        }

        for (c in input) {
            when {
                quote != null -> {
                    if (c == quote) quote = null else current.append(c)
                }
                c == '\'' || c == '"' -> { push(); quote = c; hasCurrent = true }
                c.isWhitespace() -> push()
                else -> { current.append(c); hasCurrent = true }
            }
        }
        push()
        return out
    }
}
