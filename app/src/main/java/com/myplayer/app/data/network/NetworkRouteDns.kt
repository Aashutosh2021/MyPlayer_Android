package com.myplayer.app.data.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Shared proxy + DNS-over-HTTPS (DoH) routing helper ported from Studio using OkHttp + org.json only.
 *
 * When Secure DNS is enabled, hostnames are resolved against Cloudflare or Google over HTTPS via
 * fixed IP endpoints so a blocking/poisoning ISP DNS cannot interfere. Answers are cached using
 * record TTL (clamped to [MIN_TTL_MS]..[MAX_TTL_MS]) with fallback to [Dns.SYSTEM].
 */
object NetworkRouteDns : Dns {

    enum class SecureDnsMode(val endpoint: String?) {
        OFF(null),
        CLOUDFLARE("https://1.1.1.1/dns-query"),
        GOOGLE("https://8.8.8.8/resolve"),
        ;

        companion object {
            fun fromString(raw: String): SecureDnsMode = when (raw.trim().uppercase()) {
                "CLOUDFLARE", "DOH_CLOUDFLARE", "1.1.1.1" -> CLOUDFLARE
                "GOOGLE", "DOH_GOOGLE", "8.8.8.8" -> GOOGLE
                else -> OFF
            }
        }
    }

    private const val MIN_TTL_MS = 30_000L
    private const val MAX_TTL_MS = 5 * 60_000L
    private const val DEFAULT_TTL_MS = 5 * 60_000L
    private const val RECORD_TYPE_A = 1
    private const val RECORD_TYPE_AAAA = 28

    private class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long,
    )

    private data class DohResult(
        val addresses: List<InetAddress>,
        val minTtlSeconds: Long?,
    )

    @Volatile
    var secureDnsMode: SecureDnsMode = SecureDnsMode.OFF
        set(value) {
            field = value
            cache.clear()
        }

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .proxy(Proxy.NO_PROXY)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> =
        lookupWithMode(hostname, secureDnsMode)

    /** Returns an OkHttp [Dns] instance pinned to [mode], backed by the shared TTL cache. */
    fun dnsFor(mode: SecureDnsMode): Dns =
        if (mode == SecureDnsMode.OFF) {
            Dns.SYSTEM
        } else {
            object : Dns {
                override fun lookup(hostname: String): List<InetAddress> = lookupWithMode(hostname, mode)
            }
        }

    fun clearCache() {
        cache.clear()
    }

    /**
     * Configures proxy, proxy authentication, and DoH DNS on [builder].
     * Uses [InetSocketAddress.createUnresolved] so building the client never performs DNS on the caller thread.
     */
    fun applyProxyAndDns(
        builder: OkHttpClient.Builder,
        proxyEnabled: Boolean,
        proxyType: String,
        proxyUrl: String,
        proxyUsername: String,
        proxyPassword: String,
        secureDnsMode: String,
    ): OkHttpClient.Builder {
        val dnsMode = SecureDnsMode.fromString(secureDnsMode)
        builder.dns(dnsFor(dnsMode))

        if (!proxyEnabled || proxyUrl.isBlank()) {
            return builder
        }

        val parsed = parseProxyEndpoint(proxyType, proxyUrl)
        if (parsed != null) {
            val (resolvedType, host, port, embeddedUser, embeddedPass) = parsed
            if (resolvedType == Proxy.Type.DIRECT) {
                builder.proxy(Proxy.NO_PROXY)
            } else {
                builder.proxy(Proxy(resolvedType, InetSocketAddress.createUnresolved(host, port)))
                val user = proxyUsername.ifEmpty { embeddedUser.orEmpty() }
                val pass = proxyPassword.ifEmpty { embeddedPass.orEmpty() }
                if (resolvedType == Proxy.Type.HTTP && (user.isNotEmpty() || pass.isNotEmpty())) {
                    val credential = Credentials.basic(user, pass)
                    builder.proxyAuthenticator { _, response ->
                        if (response.request.header("Proxy-Authorization") != null) {
                            null
                        } else {
                            response.request.newBuilder()
                                .header("Proxy-Authorization", credential)
                                .build()
                        }
                    }
                }
            }
        }
        return builder
    }

    /** Sends a GET request to [targetUrl] using [client] and returns round-trip latency in milliseconds. */
    suspend fun testConnection(
        client: OkHttpClient,
        targetUrl: String = "https://www.youtube.com/generate_204",
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(targetUrl).get().build()
            val startNs = System.nanoTime()
            client.newCall(request).execute().use { response ->
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code} from $targetUrl")
                }
                Result.success(elapsedMs.coerceAtLeast(0L))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun lookupWithMode(host: String, mode: SecureDnsMode): List<InetAddress> {
        val endpoint = mode.endpoint ?: return Dns.SYSTEM.lookup(host)
        if (host.isBlank() || isIpLiteral(host)) {
            return Dns.SYSTEM.lookup(host)
        }

        val cacheKey = "${mode.name}:$host"
        val now = System.currentTimeMillis()
        cache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let { return it.addresses }

        val ipv4 = runCatching { queryDoh(endpoint, host, RECORD_TYPE_A) }.getOrNull()
        val ipv6 = runCatching { queryDoh(endpoint, host, RECORD_TYPE_AAAA) }.getOrNull()

        val addresses = buildList {
            if (ipv4 != null) addAll(ipv4.addresses)
            if (ipv6 != null) addAll(ipv6.addresses)
        }

        if (addresses.isEmpty()) {
            // Do not leave the app offline if the DoH server is unreachable.
            return Dns.SYSTEM.lookup(host)
        }

        val minTtlSec = listOfNotNull(ipv4?.minTtlSeconds, ipv6?.minTtlSeconds).minOrNull()
        val ttlMs = minTtlSec
            ?.let { (it * 1000L).coerceIn(MIN_TTL_MS, MAX_TTL_MS) }
            ?: DEFAULT_TTL_MS

        cache[cacheKey] = CacheEntry(addresses, now + ttlMs)
        return addresses
    }

    private fun queryDoh(endpoint: String, host: String, recordType: Int): DohResult {
        val url = endpoint.toHttpUrl().newBuilder()
            .addQueryParameter("name", host)
            .addQueryParameter("type", recordType.toString())
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .build()

        dohClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return DohResult(emptyList(), null)
            val bodyText = response.body?.string() ?: return DohResult(emptyList(), null)
            val answers = JSONObject(bodyText).optJSONArray("Answer") ?: return DohResult(emptyList(), null)

            val addresses = mutableListOf<InetAddress>()
            var minTtl: Long? = null

            for (i in 0 until answers.length()) {
                val record = answers.optJSONObject(i) ?: continue
                if (record.optInt("type", -1) != recordType) continue
                if (record.isNull("data")) continue
                val data = record.optString("data").trim()
                if (!isIpLiteralForType(data, recordType)) continue

                val parsed = runCatching { InetAddress.getByName(data) }.getOrNull()
                    ?.let { InetAddress.getByAddress(host, it.address) }
                    ?: continue
                addresses.add(parsed)

                if (record.has("TTL") && !record.isNull("TTL")) {
                    val ttl = record.optLong("TTL", -1L)
                    if (ttl > 0L) {
                        minTtl = if (minTtl == null) ttl else minOf(minTtl, ttl)
                    }
                }
            }
            return DohResult(addresses, minTtl)
        }
    }

    private data class ParsedProxy(
        val type: Proxy.Type,
        val host: String,
        val port: Int,
        val username: String?,
        val password: String?,
    )

    private fun parseProxyEndpoint(proxyType: String, rawUrl: String): ParsedProxy? {
        val trimmed = rawUrl.trim()
        val normalizedUri = if ("://" in trimmed) trimmed else "http://$trimmed"
        val uri = runCatching { URI(normalizedUri) }.getOrNull() ?: return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null

        val typeHint = proxyType.trim().uppercase()
        val scheme = uri.scheme?.lowercase().orEmpty()
        val resolvedType = when {
            "DIRECT" in typeHint -> Proxy.Type.DIRECT
            "SOCKS" in typeHint || scheme.startsWith("socks") -> Proxy.Type.SOCKS
            else -> Proxy.Type.HTTP
        }

        val defaultPort = if (resolvedType == Proxy.Type.SOCKS) 1080 else 8080
        val port = if (uri.port in 1..65535) uri.port else defaultPort

        val userInfo = uri.userInfo
        val embeddedUser = userInfo?.substringBefore(':')
        val embeddedPass = userInfo?.takeIf { ':' in it }?.substringAfter(':')

        return ParsedProxy(resolvedType, host, port, embeddedUser, embeddedPass)
    }

    private fun isIpLiteral(host: String): Boolean =
        host.firstOrNull()?.isDigit() == true || host.contains(':')

    private fun isIpLiteralForType(data: String, recordType: Int): Boolean =
        when (recordType) {
            RECORD_TYPE_A -> data.isNotEmpty() && data.all { it.isDigit() || it == '.' }
            RECORD_TYPE_AAAA -> data.contains(':') && data.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
            else -> false
        }
}
