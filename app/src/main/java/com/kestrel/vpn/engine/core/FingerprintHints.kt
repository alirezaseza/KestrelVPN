package com.kestrel.vpn.engine.core

import android.content.Context
import android.content.SharedPreferences
import com.kestrel.vpn.domain.model.ProxyConfig
import java.util.concurrent.ConcurrentHashMap

/**
 * Per-server uTLS fingerprint that is known to work, learned automatically.
 *
 * Why: sing-box's "chrome" fingerprint sends a post-quantum hybrid key share (X25519MLKEM768).
 * Some REALITY servers (older Xray builds) cannot authenticate that ClientHello and answer with the
 * real fallback site's certificate, which sing-box reports as "reality verification failed" - even
 * though the very same link works in v2rayN/v2rayNG (their older uTLS "chrome" has no hybrid share).
 * When a REALITY server fails that way, the prober tries fingerprints without the hybrid share and
 * remembers the one that works, so the tap-check, smart connect and the real VPN start all use it.
 *
 * The user's explicit fingerprint setting always wins and disables this logic.
 */
object FingerprintHints {
    /**
     * Tried in this order after the link's own fingerprint failed. None sends a hybrid PQ key share.
     * "android" is NOT here: with REALITY sing-box fails it locally with "nil ecdhe_key" (it has no
     * usable key share), so it can never work and only wastes a probe.
     */
    val FALLBACKS: List<String> = listOf("firefox", "ios")

    private val trial = ConcurrentHashMap<String, String>()
    /** Servers for which every fallback already failed: key -> time (ms). Skipped for [EXHAUSTED_TTL_MS]. */
    private val exhausted = ConcurrentHashMap<String, Long>()
    private const val EXHAUSTED_TTL_MS = 10 * 60 * 1000L
    /** Upper bounds so a 10k-server scan can not grow these maps (and SharedPreferences) without limit. */
    private const val MAX_LEARNED = 400
    private const val MAX_EXHAUSTED = 2_000
    private val learned = ConcurrentHashMap<String, String>()
    @Volatile private var prefs: SharedPreferences? = null

    fun attach(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences("fp_hints", Context.MODE_PRIVATE)
            p.all.forEach { (k, v) -> if (v is String && v in FALLBACKS) learned[k] = v }
            prefs = p
        }
    }

    /** Fingerprint to force for this server right now ("" = use the link's own). */
    fun hint(config: ProxyConfig): String = trial[config.canonicalKey] ?: learned[config.canonicalKey].orEmpty()

    /** What is really used: the user's setting, else the learned/trial hint, else "" (link's own). */
    fun effectiveOverride(config: ProxyConfig, userOverride: String): String =
        userOverride.ifBlank { hint(config) }

    /** Use [fp] for this server on the next start ("" = back to the link's own). */
    fun setTrial(config: ProxyConfig, fp: String) {
        trial[config.canonicalKey] = fp
    }

    /** All fallbacks failed for this server: do not retry them on every scan round (4x the probe load). */
    fun markExhausted(config: ProxyConfig) {
        val now = System.currentTimeMillis()
        if (exhausted.size >= MAX_EXHAUSTED) exhausted.entries.removeAll { now - it.value >= EXHAUSTED_TTL_MS }
        // Still full of live entries: forget the oldest half rather than grow.
        if (exhausted.size >= MAX_EXHAUSTED) {
            exhausted.entries.sortedBy { it.value }.take(MAX_EXHAUSTED / 2).forEach { exhausted.remove(it.key) }
        }
        exhausted[config.canonicalKey] = now
    }

    fun isExhausted(config: ProxyConfig): Boolean {
        val t = exhausted[config.canonicalKey] ?: return false
        if (System.currentTimeMillis() - t < EXHAUSTED_TTL_MS) return true
        exhausted.remove(config.canonicalKey)
        return false
    }

    fun clearTrial(config: ProxyConfig) { trial.remove(config.canonicalKey) }

    /** The trial worked: keep it (fp == "" forgets any older hint and goes back to the link's own). */
    fun commit(config: ProxyConfig, fp: String) {
        val key = config.canonicalKey
        trial.remove(key)
        exhausted.remove(key)
        if (fp.isEmpty()) {
            learned.remove(key)
            prefs?.edit()?.remove(key)?.apply()
        } else {
            learned[key] = fp
            val editor = prefs?.edit()
            editor?.putString(key, fp)
            // Bounded: drop arbitrary surplus entries (a lost hint is simply re-learned on the next failure).
            if (learned.size > MAX_LEARNED) {
                learned.keys.filter { it != key }.take(learned.size - MAX_LEARNED).forEach { k ->
                    learned.remove(k)
                    editor?.remove(k)
                }
            }
            editor?.apply()
        }
    }
}
