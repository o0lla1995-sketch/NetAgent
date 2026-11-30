package com.netagent.ai.data.remote

import android.annotation.SuppressLint
import com.netagent.ai.data.pools.ProxyEntry
import com.netagent.ai.domain.model.HttpResult
import com.netagent.ai.domain.model.RequestSpec
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Executes one RequestSpec (already target-substituted) and captures the full
 * response — including network errors — for the agent to inspect. Supports
 * per-request proxying (HTTP with Basic auth, or SOCKS without auth).
 */
class HttpExecutor {

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()

    fun execute(spec: RequestSpec, proxy: ProxyEntry? = null): HttpResult {
        if (spec.url.isBlank()) {
            return HttpResult(networkError = "URL فارغ", statusCode = -1)
        }
        val client = clientFor(spec, proxy)
        val started = System.currentTimeMillis()
        return try {
            val request = buildRequest(spec)
            client.newCall(request).execute().use { response ->
                val bytes = response.body?.bytes()?.copyOf(MAX_BODY_BYTES)
                val charset = response.header("Content-Type")
                    ?.substringAfter("charset=", "")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { charsetFromName(it) }.getOrNull() }
                HttpResult(
                    statusCode = response.code,
                    headers = response.headers.toMultimap()
                        .mapValues { e -> e.value.joinToString("; ") },
                    body = (bytes ?: ByteArray(0)).toString(charset ?: Charsets.UTF_8),
                    latencyMs = System.currentTimeMillis() - started
                )
            }
        } catch (e: Exception) {
            HttpResult(
                networkError = e.message ?: e.javaClass.simpleName,
                latencyMs = System.currentTimeMillis() - started
            )
        }
    }

    private fun charsetFromName(name: String): java.nio.charset.Charset =
        java.nio.charset.Charset.forName(name.trim().trim('"'))

    private fun clientFor(spec: RequestSpec, proxy: ProxyEntry?): OkHttpClient {
        val b = baseClient.newBuilder()
            .readTimeout(spec.timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(spec.timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(spec.timeoutMs * 2, TimeUnit.MILLISECONDS)
            .followRedirects(spec.followRedirects)
        if (spec.insecureTls) {
            val tm = trustAll()
            val ssl: SSLContext = SSLContext.getInstance("TLS")
            ssl.init(null, arrayOf<TrustManager>(tm), SecureRandom())
            b.sslSocketFactory(ssl.socketFactory, tm)
            b.hostnameVerifier { _, _ -> true }
        }
        if (proxy != null) {
            b.proxy(java.net.Proxy(proxy.type, proxy.sockAddress()))
            if (proxy.user != null && proxy.supportsAuth) {
                val user = proxy.user
                val pass = proxy.pass ?: ""
                b.proxyAuthenticator { _, _ ->
                    Request.Builder()
                        .header("Proxy-Authorization", Credentials.basic(user, pass))
                        .build()
                }
            }
        }
        return b.build()
    }

    private fun buildRequest(spec: RequestSpec): Request {
        val builder = Request.Builder().url(spec.url.trim())
        spec.headerMap().forEach { (k, v) -> builder.header(k, v) }
        val method = spec.method.uppercase()
        val body = spec.body?.takeIf { method !in setOf("GET", "HEAD") }
        val mediaType = (spec.headerMap()["Content-Type"] ?: "application/octet-stream").toMediaType()
        return when {
            body != null -> builder.method(method, body.toRequestBody(mediaType)).build()
            method == "GET" || method == "HEAD" -> builder.method(method, null).build()
            else -> builder.method(method, ByteArray(0).toRequestBody(mediaType)).build()
        }
    }

    @SuppressLint("CustomX509TrustManager")
    private fun trustAll(): X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    }

    companion object {
        private const val MAX_BODY_BYTES = 256 * 1024
    }
}
