package com.kestrel.vpn.engine.core

import com.kestrel.vpn.domain.model.Protocol
import com.kestrel.vpn.domain.model.ProxyConfig
import com.kestrel.vpn.domain.model.SecurityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FingerprintHintsTest {
    private fun cfg(key: String) = ProxyConfig(
        canonicalKey = key, protocol = Protocol.VLESS, host = "1.2.3.4", port = 443,
        credential = "id", security = SecurityType.REALITY, realityPublicKey = "k"
    )

    @Test
    fun `no hint by default so the link's own fingerprint is used`() {
        assertEquals("", FingerprintHints.hint(cfg("fp-none")))
    }

    @Test
    fun `a trial hint is used until cleared`() {
        val c = cfg("fp-trial")
        FingerprintHints.setTrial(c, "firefox")
        assertEquals("firefox", FingerprintHints.hint(c))
        FingerprintHints.clearTrial(c)
        assertEquals("", FingerprintHints.hint(c))
    }

    @Test
    fun `a committed fingerprint is remembered and an empty commit forgets it`() {
        val c = cfg("fp-commit")
        FingerprintHints.commit(c, "ios")
        assertEquals("ios", FingerprintHints.hint(c))
        FingerprintHints.commit(c, "")
        assertEquals("", FingerprintHints.hint(c))
    }

    @Test
    fun `the user's explicit fingerprint always wins over a learned one`() {
        val c = cfg("fp-user")
        FingerprintHints.commit(c, "firefox")
        assertEquals("safari", FingerprintHints.effectiveOverride(c, "safari"))
        assertEquals("firefox", FingerprintHints.effectiveOverride(c, ""))
    }

    @Test
    fun `exhausted servers are skipped until a fingerprint works for them`() {
        val c = cfg("fp-exhausted")
        assertFalse(FingerprintHints.isExhausted(c))
        FingerprintHints.markExhausted(c)
        assertTrue(FingerprintHints.isExhausted(c))
        FingerprintHints.commit(c, "firefox")
        assertFalse(FingerprintHints.isExhausted(c))
    }

    @Test
    fun `the android fingerprint is never offered as a fallback`() {
        assertFalse(FingerprintHints.FALLBACKS.contains("android"))
        assertTrue(FingerprintHints.FALLBACKS.isNotEmpty())
    }

    @Test
    fun `learned hints stay bounded`() {
        repeat(600) { FingerprintHints.commit(cfg("fp-bulk-$it"), "ios") }
        val remembered = (0 until 600).count { FingerprintHints.hint(cfg("fp-bulk-$it")) == "ios" }
        assertTrue("remembered=$remembered", remembered <= 401)
    }
}
