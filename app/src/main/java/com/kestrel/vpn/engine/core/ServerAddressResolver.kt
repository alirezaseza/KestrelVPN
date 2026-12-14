package com.kestrel.vpn.engine.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.kestrel.vpn.domain.model.ProxyConfig
import com.kestrel.vpn.domain.model.SecurityType
import com.kestrel.vpn.domain.model.TransportType
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Small thread-safe LRU cache for DNS results with separate lifetimes for hits and misses.
 *
 * Misses are cached too: a scan walks thousands of servers and many of their domains are dead or
 * blocked. Without a negative entry every probe of such a domain waited for the full resolver timeout.
 * Pure Kotlin (injectable clock) so it is unit-tested without Android.
 */
internal class ResolveCache(
    private val maxEntries: Int = 2048,
    private val positiveTtlMs: Long = 5 * 60_000L,
    private val negativeTtlMs: Long = 60_000L,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    class Lookup(val known: Boolean, val ip: String?)

    private class Entry(val ip: String?, val atMs: Long)

    private val map = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(host: String): Lookup {
        val entry = map[host] ?: return MISS
        val ttl = if (entry.ip != null) positiveTtlMs else negativeTtlMs
        if (clock() - entry.atMs >= ttl) {
            map.remove(host)
            return MISS
        }
        return Lookup(known = true, ip = entry.ip)
    }

    /** Stores a result; [ip] == null records "could not resolve". */
    @Synchronized
    fun put(host: String, ip: String?) {
        map[host] = Entry(ip, clock())
    }

    /** Stores [ip] only when no live entry exists (a late real answer must not be overwritten by a timeout). */
    @Synchronized
    fun putIfAbsent(host: String, ip: String?) {
        if (!get(host).known) put(host, ip)
    }

    @Synchronized
    fun size(): Int = map.size

    private companion object {
        val MISS = Lookup(known = false, ip = null)
    }
}

/**
 * Resolves a proxy server's domain with the phone's own resolver, bound to the PHYSICAL network
 * (so it works while another tunnel is up), before sing-box starts. sing-box then dials the IP
 * and no longer depends on the DoH lookup (https://8.8.8.8) that is often blocked.
 * If resolution fails the config is returned unchanged and sing-box resolves it as before.
 * SNI / Host header are pinned to the original domain so TLS and CDN routing keep working.
 *
 * Hardening over the first version: bounded worker pool, identical concurrent lookups share one
 * task, results (and failures) are cached with a size limit, every physical network is tried
 * (validated ones first) before falling back to the system resolver.
 */
internal object ServerAddressResolver {
    private const val TIMEOUT_MS = 3_000L
    private const val MAX_THREADS = 8
    private val IPV4_LITERAL = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    private val cache = ResolveCache()
    private val inFlight = ConcurrentHashMap<String, Future<String?>>()
    private val pool = ThreadPoolExecutor(
        MAX_THREADS, MAX_THREADS, 30L, TimeUnit.SECONDS,
        LinkedBlockingQueue<Runnable>(),
        ThreadFactory { r -> Thread(r, "kestrel-resolve").apply { isDaemon = true } }
    ).apply { allowCoreThreadTimeOut(true) }

    fun resolve(context: Context, config: ProxyConfig): ProxyConfig {
        val host = config.host
        if (isIpLiteral(host)) return config
        val ip = lookup(context, host) ?: return config
        return config.copy(
            host = ip,
            sni = if (config.security != SecurityType.NONE) config.sni.ifBlank { host } else config.sni,
            hostHeader = when (config.transport) {
                TransportType.WS, TransportType.HTTPUPGRADE, TransportType.HTTP -> config.hostHeader.ifBlank { host }
                else -> config.hostHeader
            }
        )
    }

    internal fun isIpLiteral(host: String): Boolean =
        host.contains(':') || IPV4_LITERAL.matches(host)

    private fun lookup(context: Context, host: String): String? {
        val cached = cache.get(host)
        if (cached.known) return cached.ip
        val appContext = context.applicationContext ?: context
        val future = inFlight.computeIfAbsent(host) {
            pool.submit(Callable<String?> {
                try {
                    val ip = resolveOnPhysicalNetwork(appContext, host)
                    cache.put(host, ip)
                    ip
                } finally {
                    inFlight.remove(host)
                }
            })
        }
        return try {
            future.get(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } catch (t: Throwable) {
            // Do not cancel: other callers share this task and a late answer still fills the cache.
            cache.putIfAbsent(host, null)
            null
        }
    }

    private fun resolveOnPhysicalNetwork(context: Context, host: String): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val networks = if (cm == null) emptyList() else physicalNetworks(cm)
        for (network in networks) {
            val addrs = runCatching { network.getAllByName(host) }.getOrNull()
            pickAddress(addrs)?.let { return it }
        }
        return pickAddress(runCatching { InetAddress.getAllByName(host) }.getOrNull())
    }

    private fun pickAddress(addrs: Array<InetAddress>?): String? {
        if (addrs == null || addrs.isEmpty()) return null
        val best = addrs.firstOrNull { it is Inet4Address } ?: addrs.first()
        return best.hostAddress?.substringBefore('%')
    }

    @Suppress("DEPRECATION")
    private fun physicalNetworks(cm: ConnectivityManager): List<Network> =
        cm.allNetworks
            .filter { n ->
                val caps = cm.getNetworkCapabilities(n)
                caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            }
            // A validated network (real internet) beats one that merely exists.
            .sortedByDescending { n ->
                if (cm.getNetworkCapabilities(n)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) 1 else 0
            }
}
