package com.kestrel.vpn.vpn

import com.kestrel.vpn.domain.model.Protocol
import com.kestrel.vpn.domain.model.ProxyConfig
import com.kestrel.vpn.domain.model.SecurityType
import com.kestrel.vpn.domain.model.ServerTestResult
import com.kestrel.vpn.domain.model.ServerTier
import com.kestrel.vpn.domain.model.ServerWithResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FailoverPolicyTest {
    private fun s(key: String) = ServerWithResult(
        ProxyConfig(
            canonicalKey = key, protocol = Protocol.TROJAN, host = "$key.example.com",
            port = 443, credential = "pw", security = SecurityType.TLS
        ),
        null
    )

    @Test
    fun `skips servers that already failed this session`() {
        val next = FailoverPolicy.next(listOf(s("a"), s("b"), s("c")), setOf("a", "b"))
        assertEquals("c", next?.config?.canonicalKey)
    }

    @Test
    fun `returns null when every candidate failed`() {
        assertNull(FailoverPolicy.next(listOf(s("a")), setOf("a")))
    }

    @Test
    fun `keeps best-first order`() {
        assertEquals("a", FailoverPolicy.next(listOf(s("a"), s("b")), emptySet())?.config?.canonicalKey)
    }

    private fun withTier(key: String, tier: ServerTier) = ServerWithResult(
        s(key).config,
        ServerTestResult(
            canonicalKey = key, networkKey = "n", tier = tier, pingMs = 100, jitterMs = 5, speedKbps = 1000,
            score = 50.0, emaSuccessRate = 0.7, consecutiveFailures = 0, lastTestedAtMs = 0L,
            cooldownUntilMs = 0L, testedWithSpeed = true
        )
    )

    @Test
    fun `dead servers are only a last resort`() {
        val list = listOf(withTier("dead", ServerTier.DEAD), withTier("ok", ServerTier.GOOD))
        assertEquals("ok", FailoverPolicy.next(list, emptySet())?.config?.canonicalKey)
        assertEquals("dead", FailoverPolicy.next(list, setOf("ok"))?.config?.canonicalKey)
    }

    @Test
    fun `untested servers are preferred over dead ones`() {
        val list = listOf(withTier("dead", ServerTier.DEAD), s("fresh"))
        assertEquals("fresh", FailoverPolicy.next(list, emptySet())?.config?.canonicalKey)
    }
}
