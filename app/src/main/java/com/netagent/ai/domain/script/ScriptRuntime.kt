package com.netagent.ai.domain.script

import com.netagent.ai.data.pools.ProxyEntry
import com.netagent.ai.data.pools.ProxyParser
import com.netagent.ai.data.pools.ProxyPool
import com.netagent.ai.data.pools.UserAgentPool
import com.netagent.ai.data.remote.HttpExecutor
import com.netagent.ai.domain.model.HttpResult
import com.netagent.ai.domain.model.KeyValuePair
import com.netagent.ai.domain.model.RequestSpec
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.Function
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.UniqueTag

/**
 * THE AGENT-PROGRAMMER RUNTIME.
 *
 * The LLM writes JavaScript (`function EXECUTE(target, ctx) {...}`); this class
 * compiles, validates and executes it inside a hardened Rhino sandbox:
 *  - interpreter mode only (no runtime bytecode generation on Android)
 *  - wall-clock + HTTP-call budget per attempt
 *  - LiveConnect entry points removed (no Java/Packages access from JS)
 *  - HTTP.send is the only egress
 *  - engine constants (proxy pool, user-agent pool, default timeout) are
 *    injected automatically unless the script overrides them
 */
class ScriptRuntime(
    private val http: HttpExecutor,
    private val proxies: ProxyPool?,
    private val userAgents: UserAgentPool,
    private val defaults: RuntimeDefaults
) {

    private class AttemptState(val httpBudget: Int) {
        var httpCalls = 0
        var lastRequest: ScriptSnapshot? = null
        var lastResponse: HttpResult? = null
        val logLines = mutableListOf<String>()
    }

    /** Static validation: compiles and requires EXECUTE to be defined. */
    fun validate(script: String) {
        val cx = enterSafe()
        try {
            val scope = cx.initStandardObjects()
            stripLiveConnect(scope)
            cx.evaluateString(scope, script, "agent_script", 1, null)
            val fn = scope.get("EXECUTE", scope)
            if (fn !is Function) {
                throw ScriptValidationException("الكود لا يعرّف الدالة المطلوبة: function EXECUTE(target, ctx)")
            }
        } catch (e: ScriptValidationException) {
            throw e
        } catch (e: Exception) {
            throw ScriptValidationException(describe(e))
        } finally {
            Context.exit()
        }
    }

    /**
     * Runs ONE attempt of the mission script for [target]. Blocking — call
     * from Dispatchers.IO.
     */
    fun executeAttempt(
        script: String,
        target: String,
        attempt: Int,
        maxAttempts: Int,
        missionName: String,
        httpBudget: Int = 3
    ): ScriptOutcome {
        val state = AttemptState(httpBudget)
        val cx = enterSafe()
        try {
            val scope = cx.initStandardObjects()
            stripLiveConnect(scope)
            installBindings(cx, scope, state)

            cx.evaluateString(scope, script, "agent_script", 1, null)
            val fn = scope.get("EXECUTE", scope) as? Function
                ?: return state.toOutcome(
                    action = "RETRY",
                    scriptError = "الكود لا يعرّف الدالة EXECUTE(target, ctx)"
                )
            (cx as? SafeContext)?.wallDeadline = System.currentTimeMillis() + WALL_LIMIT_MS

            val ctxObj = newObject(cx, scope) {
                put("target", target)
                put("attempt", attempt.toDouble())
                put("maxAttempts", maxAttempts.toDouble())
                put("missionName", missionName)
                put("proxiesEnabled", proxies != null && proxies.usableSize > 0)
                put("proxyCount", (proxies?.usableSize ?: 0).toDouble())
                put("uaCount", userAgents.size.toDouble())
            }
            val raw = fn.call(cx, scope, scope, arrayOf(target, ctxObj))
            return mapResult(cx, scope, raw, state)
        } catch (t: Throwable) {
            return state.toOutcome(action = "RETRY", scriptError = describe(t))
        } finally {
            Context.exit()
        }
    }

    // ------------------------------------------------------------------ sandbox

    private class SafeContext : Context() {
        var wallDeadline: Long = Long.MAX_VALUE
    }

    private class SafeContextFactory : ContextFactory() {
        override fun makeContext(): Context =
            SafeContext().apply {
                optimizationLevel = -1
                instructionObserverThreshold = 20_000
            }

        override fun observeInstructionCount(cx: Context, instructionCount: Int) {
            val sc = cx as? SafeContext ?: return
            if (System.currentTimeMillis() > sc.wallDeadline) {
                throw EvaluatorException("تجاوز الكود الحد الزمني للتنفيذ (script timeout)")
            }
        }
    }

    private fun enterSafe(): Context {
        ensureGlobalFactory()
        val cx = Context.enter()
        cx.optimizationLevel = -1
        return cx
    }

    // ------------------------------------------------------------------ bindings

    private fun installBindings(cx: Context, scope: Scriptable, state: AttemptState) {
        // HTTP: the only egress from the sandbox.
        val httpObj = newObject(cx, scope) { }
        ScriptableObject.putProperty(httpObj, "send", object : BaseFunction() {
            override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any {
                if (args.isEmpty() || args[0] !is Scriptable) {
                    throw EvaluatorException("HTTP.send يتوقع كائن طلب: {url, method, headers, body, ...}")
                }
                state.httpCalls++
                if (state.httpCalls > state.httpBudget) {
                    throw EvaluatorException("تجاوز الكود ميزانية الطلبات لهذه المحاولة (HTTP budget)")
                }
                return executeHttp(cx, scope, args[0] as Scriptable, state)
            }
        })
        ScriptableObject.putProperty(scope, "HTTP", httpObj)

        // UA pool — user constant from Settings.
        ScriptableObject.putProperty(scope, "UA", newObject(cx, scope) {
            put("size", object : BaseFunction() {
                override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any =
                    userAgents.size.toDouble()
            })
            put("next", object : BaseFunction() {
                override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any =
                    userAgents.next() ?: Undefined.instance
            })
            put("random", object : BaseFunction() {
                override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any =
                    userAgents.random() ?: Undefined.instance
            })
        })

        // PROXY pool — user constant from Settings; size()==0 when disabled.
        ScriptableObject.putProperty(scope, "PROXY", newObject(cx, scope) {
            put("size", object : BaseFunction() {
                override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any =
                    (proxies?.usableSize ?: 0).toDouble()
            })
            put("next", object : BaseFunction() {
                override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any =
                    proxies?.next(argTarget(args))?.raw ?: Undefined.instance
            })
        })

        ScriptableObject.putProperty(scope, "LOG", object : BaseFunction() {
            override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any {
                val line = args.filterNotNull().joinToString(" ") { Context.toString(it) }.take(300)
                if (line.isNotBlank() && state.logLines.size < 40) state.logLines.add(line)
                return Undefined.instance
            }
        })
    }

    private fun argTarget(args: Array<out Any?>): String? =
        args.firstOrNull { it is String } as? String

    /** Builds the request, applies engine constants, sends, returns a JS response object. */
    private fun executeHttp(cx: Context, scope: Scriptable, req: Scriptable, state: AttemptState): Any {
        val url = optJsString(req, "url")
            ?: throw EvaluatorException("HTTP.send: الحقل url مطلوب")
        val method = (optJsString(req, "method") ?: "GET").uppercase()
        var headers = readHeaders(optJs(req, "headers") as? Scriptable)

        // User-Agent constant: script may pick explicitly; otherwise engine rotates.
        val explicitUa = optJsString(req, "userAgent")
        val hasUaHeader = headers.any { it.key.equals("User-Agent", true) }
        when {
            !explicitUa.isNullOrBlank() ->
                headers = upsert(headers, "User-Agent", explicitUa)
            (defaults.forceUserAgent || !hasUaHeader) && !userAgents.isEmpty() ->
                headers = upsert(headers, "User-Agent", userAgents.next() ?: "")
        }

        // Proxy constant: script may pin one by its raw text; otherwise engine rotates.
        val explicitProxyRaw = optJsString(req, "proxy")
        val proxy: ProxyEntry? = when {
            !explicitProxyRaw.isNullOrBlank() ->
                proxies?.all()?.firstOrNull { it.raw == explicitProxyRaw }
                    ?: ProxyParser.parse(explicitProxyRaw)
                    ?: throw EvaluatorException("HTTP.send: صيغة البروكسي غير مفهومة: $explicitProxyRaw")
            defaults.proxiesEnabled && proxies != null && proxies.usableSize > 0 -> proxies.next()
            else -> null
        }

        val timeoutMs = (optJsDouble(req, "timeoutMs")?.toLong() ?: defaults.timeoutMs)
            .coerceIn(3_000, 180_000)

        val spec = RequestSpec(
            method = method,
            url = url.trim(),
            headers = headers,
            body = optJsString(req, "body"),
            timeoutMs = timeoutMs,
            followRedirects = optJsBool(req, "followRedirects") ?: true,
            insecureTls = optJsBool(req, "insecureTls") ?: false
        )

        state.lastRequest = spec.toSnapshot()
        val res = http.execute(spec, proxy)
        state.lastResponse = res

        return newObject(cx, scope) {
            put("statusCode", res.statusCode.toDouble())
            put("body", res.body)
            put("headers", headersToJs(cx, scope, res.headers))
            put("latencyMs", res.latencyMs.toDouble())
            put("error", res.networkError)
            put("ok", res.networkError == null && res.statusCode > 0)
        }
    }

    // ------------------------------------------------------------------ result mapping

    private fun mapResult(cx: Context, scope: Scriptable, raw: Any?, state: AttemptState): ScriptOutcome {
        if (raw == null || raw === Undefined.instance || raw !is Scriptable) {
            return state.toOutcome(
                action = "RETRY",
                scriptError = "EXECUTE يجب أن يعيد كائناً {action, reason, criteria, request, response}"
            )
        }
        val action = optJsString(raw, "action") ?: "RETRY"
        val reason = optJsString(raw, "reason") ?: ""
        val delay = optJsDouble(raw, "nextDelayMs")?.toLong()
            ?: optJsDouble(raw, "next_delay_ms")?.toLong()

        val checks = mutableListOf<ScriptCheck>()
        val criteriaObj = optJs(raw, "criteria") as? Scriptable
        if (criteriaObj != null) {
            val checksArr = optJs(criteriaObj, "checks") as? Scriptable
            if (checksArr != null) {
                for (id in checksArr.ids) {
                    val item = checksArr.get(id.toString(), checksArr) as? Scriptable ?: continue
                    val label = optJsString(item, "label") ?: "شرط"
                    val passed = optJsBool(item, "passed") ?: false
                    checks.add(ScriptCheck(label, passed))
                }
            }
        }

        val reqObj = optJs(raw, "request") as? Scriptable
        val snapshot: ScriptSnapshot? = reqObj?.let {
            ScriptSnapshot(
                method = optJsString(it, "method") ?: "",
                url = optJsString(it, "url") ?: "",
                headersJson = headersToPlainJson(optJs(it, "headers") as? Scriptable),
                body = optJsString(it, "body") ?: ""
            )
        }

        val resObj = optJs(raw, "response") as? Scriptable
        val lastRes = state.lastResponse

        return state.toOutcome(
            action = action,
            reason = reason,
            checks = checks,
            request = snapshot ?: state.lastRequest,
            statusCode = resObj?.let { optJsDouble(it, "statusCode") }?.toInt() ?: lastRes?.statusCode ?: -1,
            responseBody = (if (resObj != null) optJsString(resObj, "body") else null) ?: lastRes?.body ?: "",
            responseHeadersJson = headersToPlainJson(if (resObj != null) optJs(resObj, "headers") as? Scriptable else null)
                .ifBlank { headersToPlainJsonRaw(lastRes) },
            nextDelayMs = delay
        )
    }

    private fun AttemptState.toOutcome(
        action: String,
        reason: String = "",
        checks: List<ScriptCheck> = emptyList(),
        request: ScriptSnapshot? = null,
        statusCode: Int = -1,
        responseBody: String = "",
        responseHeadersJson: String = "",
        scriptError: String = "",
        nextDelayMs: Long? = null
    ): ScriptOutcome {
        val req = request ?: lastRequest
        val res = lastResponse
        val code = if (statusCode != -1) statusCode else res?.statusCode ?: -1
        val body = responseBody.ifBlank { res?.body ?: "" }
        return ScriptOutcome(
            action = action,
            reason = reason,
            checks = checks,
            request = req,
            statusCode = code,
            responseBody = body,
            responseHeadersJson = responseHeadersJson.ifBlank { headersToPlainJsonRaw(res) },
            scriptError = scriptError,
            nextDelayMs = nextDelayMs,
            logLines = logLines.toList()
        )
    }

    // ------------------------------------------------------------------ JS helpers

    /** Builds a JS object with properly-typed members (numbers as doubles). */
    private class JsBuilder(private val cx: Context, private val scope: Scriptable) {
        val obj: Scriptable = cx.newObject(scope)
        fun put(name: String, value: Any?) {
            when (value) {
                null -> ScriptableObject.putProperty(obj, name, Undefined.instance)
                is Number -> ScriptableObject.putProperty(obj, name, value.toDouble())
                else -> ScriptableObject.putProperty(obj, name, value)
            }
        }
    }

    private fun newObject(cx: Context, scope: Scriptable, build: JsBuilder.() -> Unit = {}): Scriptable {
        val b = JsBuilder(cx, scope)
        b.build()
        return b.obj
    }

    private fun readHeaders(o: Scriptable?): List<KeyValuePair> {
        if (o == null) return emptyList()
        val out = mutableListOf<KeyValuePair>()
        for (id in o.ids) {
            val key = id.toString()
            val v = o.get(key, o)
            if (v !== UniqueTag.NOT_FOUND && v !== Undefined.instance && v != null) {
                out.add(KeyValuePair(key, Context.toString(v)))
            }
        }
        return out
    }

    private fun upsert(headers: List<KeyValuePair>, key: String, value: String): List<KeyValuePair> {
        val out = headers.filter { !it.key.equals(key, true) }.toMutableList()
        out.add(KeyValuePair(key, value))
        return out
    }

    private fun headersToJs(cx: Context, scope: Scriptable, headers: Map<String, String>): Scriptable {
        val o: Scriptable = cx.newObject(scope)
        headers.entries.take(25).forEach { (k, v) -> ScriptableObject.putProperty(o, k, v) }
        return o
    }

    private fun headersToPlainJson(o: Scriptable?): String {
        if (o == null) return ""
        return try {
            val json = org.json.JSONObject()
            for (id in o.ids) {
                val v = o.get(id.toString(), o)
                if (v !== UniqueTag.NOT_FOUND && v !== Undefined.instance && v != null) {
                    json.put(id.toString(), Context.toString(v))
                }
            }
            json.toString()
        } catch (e: Exception) {
            ""
        }
    }

    private fun headersToPlainJsonRaw(res: HttpResult?): String {
        if (res == null) return ""
        return try {
            val json = org.json.JSONObject()
            res.headers.entries.take(25).forEach { (k, v) -> json.put(k, v.take(400)) }
            json.toString()
        } catch (e: Exception) {
            ""
        }
    }

    private fun RequestSpec.toSnapshot(): ScriptSnapshot = ScriptSnapshot(
        method = method,
        url = url,
        headersJson = try {
            val json = org.json.JSONObject()
            headerMap().forEach { (k, v) -> json.put(k, v) }
            json.toString()
        } catch (e: Exception) { "" },
        body = body ?: ""
    )

    private fun optJs(o: Scriptable, name: String): Any? {
        val v = o.get(name, o)
        return if (v === UniqueTag.NOT_FOUND || v === Undefined.instance) null else v
    }

    private fun optJsString(o: Scriptable, name: String): String? {
        val v = optJs(o, name) ?: return null
        return try {
            Context.toString(v).takeIf { it.isNotBlank() && it != "undefined" && it != "null" }
        } catch (e: Exception) {
            null
        }
    }

    private fun optJsDouble(o: Scriptable, name: String): Double? {
        val v = optJs(o, name) ?: return null
        return try {
            Context.toNumber(v)
        } catch (e: Exception) {
            null
        }
    }

    private fun optJsBool(o: Scriptable, name: String): Boolean? {
        val v = optJs(o, name) ?: return null
        return try {
            Context.toBoolean(v)
        } catch (e: Exception) {
            null
        }
    }

    private fun describe(t: Throwable): String {
        val base = when (t) {
            is RhinoException -> (t.message ?: t.javaClass.simpleName) +
                if (t.lineNumber() > 0) " (سطر ${t.lineNumber()})" else ""
            else -> t.message ?: t.javaClass.simpleName
        }
        return base.take(500)
    }

    companion object {
        private const val WALL_LIMIT_MS = 120_000L

        private val factory = SafeContextFactory()
        @Volatile private var globalReady = false

        private fun ensureGlobalFactory() {
            if (!globalReady) {
                synchronized(this) {
                    if (!globalReady) {
                        ContextFactory.initGlobal(factory)
                        globalReady = true
                    }
                }
            }
        }

        /** Removes LiveConnect roots so scripts cannot reach Java classes. */
        private fun stripLiveConnect(scope: Scriptable) {
            listOf(
                "Packages", "java", "javax", "org", "com", "net", "edu",
                "getClass", "importClass", "importPackage", "JavaAdapter", "JavaImporter"
            ).forEach { scope.delete(it) }
        }
    }
}
