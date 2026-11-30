package com.netagent.ai.domain.script

import com.netagent.ai.data.pools.ProxyParser
import com.netagent.ai.data.pools.ProxyPool
import com.netagent.ai.data.pools.UserAgentPool
import com.netagent.ai.data.prefs.AppSettings
import com.netagent.ai.data.remote.HttpExecutor

/** Builds the sandboxed runtime from current user constants (settings). */
object RuntimeFactory {

    fun build(http: HttpExecutor, settings: AppSettings): ScriptRuntime {
        val pool = if (settings.proxiesEnabled) {
            ProxyPool(
                ProxyParser.parseAll(settings.proxiesText),
                settings.proxyStrategy,
                settings.proxyQuarantine
            )
        } else null
        val ua = UserAgentPool(settings.uaText.lines().map { it.trim() })
        return ScriptRuntime(
            http = http,
            proxies = pool,
            userAgents = ua,
            defaults = RuntimeDefaults(
                timeoutMs = settings.defaultTimeoutSec * 1000L,
                autoUserAgent = settings.autoUserAgent,
                forceUserAgent = settings.forceUserAgent,
                proxiesEnabled = settings.proxiesEnabled
            )
        )
    }
}
