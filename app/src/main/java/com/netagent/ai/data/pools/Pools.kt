package com.netagent.ai.data.pools

import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/**
 * One proxy in any of the supported text formats. Rotation + quarantine
 * are handled by [ProxyPool] per run.
 */
data class ProxyEntry(
    val raw: String,
    val type: Proxy.Type,
    val host: String,
    val port: Int,
    val user: String? = null,
    val pass: String? = null
) {
    fun sockAddress(): InetSocketAddress = InetSocketAddress.createUnresolved(host, port)

    /** HTTP proxies support Basic auth; SOCKS auth is not supported by OkHttp. */
    val supportsAuth: Boolean get() = type == Proxy.Type.HTTP
}

/** Parses the multiple proxy line formats the user may paste. */
object ProxyParser {

    fun parseAll(text: String): List<ProxyEntry> =
        text.lines().mapNotNull { parse(it.trim()) }.filter { it.port in 1..65535 }

    fun parse(line: String): ProxyEntry? {
        if (line.isBlank()) return null
        var rest = line.trim()
        var type = Proxy.Type.HTTP
        val schemeMatch = Regex("^(https?|socks4|socks5)://(.*)$", RegexOption.IGNORE_CASE).find(rest)
        if (schemeMatch != null) {
            rest = schemeMatch.groupValues[2]
            type = when (schemeMatch.groupValues[1].lowercase()) {
                "socks4", "socks5" -> Proxy.Type.SOCKS
                else -> Proxy.Type.HTTP
            }
        }

        var user: String? = null
        var pass: String? = null

        // user:pass@host:port
        val at = rest.lastIndexOf('@')
        if (at > 0) {
            val credentials = rest.substring(0, at)
            rest = rest.substring(at + 1)
            val colon = credentials.indexOf(':')
            if (colon >= 0) {
                user = credentials.substring(0, colon).ifBlank { null }
                pass = credentials.substring(colon + 1).ifBlank { null }
            } else {
                user = credentials
            }
        }

        var host: String
        var port: Int
        val parts = rest.split(':')
        when {
            parts.size == 2 -> {                       // host:port
                host = parts[0]; port = parts[1].toIntOrNull() ?: return null
            }
            parts.size == 4 && user == null -> {        // host:port:user:pass
                host = parts[0]; port = parts[1].toIntOrNull() ?: return null
                user = parts[2].ifBlank { null }; pass = parts[3].ifBlank { null }
            }
            else -> return null
        }
        if (host.isBlank()) return null

        // SOCKS cannot authenticate through OkHttp: drop credentials but keep the proxy.
        if (type == Proxy.Type.SOCKS && user != null) {
            user = null; pass = null
        }
        return ProxyEntry(raw = line, type = type, host = host, port = port, user = user, pass = pass)
    }
}

enum class RotationStrategy { ROUND_ROBIN, RANDOM, STICKY }

/**
 * Run-scoped proxy pool: rotation strategies, per-target stickiness and
 * temporary quarantine of failing proxies.
 */
class ProxyPool(
    private val entries: List<ProxyEntry>,
    private val strategy: RotationStrategy = RotationStrategy.ROUND_ROBIN,
    private val quarantineOnFailure: Boolean = true
) {
    private val cursor = AtomicInteger(0)
    private val sticky = HashMap<String, ProxyEntry>()
    private val failureCounts = HashMap<String, Int>()
    private val quarantined = HashSet<String>()

    val size: Int get() = entries.size
    val usableSize: Int get() = synchronized(this) { entries.count { it.raw !in quarantined } }
    fun all(): List<ProxyEntry> = entries

    @Synchronized
    fun next(target: String? = null): ProxyEntry? {
        val usable = entries.filter { it.raw !in quarantined }
        if (usable.isEmpty()) return null
        return when (strategy) {
            RotationStrategy.STICKY -> {
                if (target != null && sticky.containsKey(target)) sticky[target]
                else usable[cursor.getAndIncrement().mod(usable.size)].also {
                    if (target != null) sticky[target] = it
                }
            }
            RotationStrategy.RANDOM -> usable[Random.nextInt(usable.size)]
            RotationStrategy.ROUND_ROBIN -> usable[cursor.getAndIncrement().mod(usable.size)]
        }
    }

    @Synchronized
    fun reportFailure(entry: ProxyEntry?) {
        if (entry == null || !quarantineOnFailure) return
        val count = (failureCounts[entry.raw] ?: 0) + 1
        failureCounts[entry.raw] = count
        if (count >= 3) {
            quarantined.add(entry.raw)
            sticky.entries.removeAll { it.value.raw == entry.raw }
        }
    }

    @Synchronized
    fun reportSuccess(entry: ProxyEntry?) {
        if (entry != null) failureCounts[entry.raw] = 0
    }

    @Synchronized
    fun snapshotRaw(): List<String> = entries.map {
        if (it.raw in quarantined) it.raw + "  ⚠ محجوز" else it.raw
    }
}

/** Simple rotating User-Agent pool configured once in Settings (a user constant). */
class UserAgentPool(list: List<String>) {
    private val agents: List<String> = list.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    private val cursor = AtomicInteger(0)

    val size: Int get() = agents.size
    fun isEmpty(): Boolean = agents.isEmpty()
    fun all(): List<String> = agents

    fun next(): String? =
        if (agents.isEmpty()) null else agents[cursor.getAndIncrement().mod(agents.size)]

    fun random(): String? =
        if (agents.isEmpty()) null else agents[Random.nextInt(agents.size)]

    companion object {
        val BROWSER_DEFAULTS = listOf(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
            "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:125.0) Gecko/20100101 Firefox/125.0"
        )
    }
}
