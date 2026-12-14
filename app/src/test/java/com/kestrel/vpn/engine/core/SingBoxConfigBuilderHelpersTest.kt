package com.kestrel.vpn.engine.core

import com.kestrel.vpn.domain.model.Protocol
import com.kestrel.vpn.domain.model.ProxyConfig
import com.kestrel.vpn.domain.model.SecurityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SingBoxConfigBuilderHelpersTest {
    private fun reality(fp: String = "") = ProxyConfig(
        canonicalKey = "k", protocol = Protocol.VLESS, host = "1.2.3.4", port = 443, credential = "id",
        security = SecurityType.REALITY, sni = "www.example.com", fingerprint = fp,
        realityPublicKey = "ABCDEFGHIJKLMNOP", realityShortId = "ab12"
    )

    @Test
    fun `early data is split from the websocket path`() {
        assertEquals("/ws" to 2048, SingBoxConfigBuilder.splitEarlyData("/ws?ed=2048"))
        assertEquals("/ws" to 0, SingBoxConfigBuilder.splitEarlyData("/ws"))
        assertEquals("/" to 10, SingBoxConfigBuilder.splitEarlyData("?ed=10"))
    }

    @Test
    fun `other query parameters survive early data extraction`() {
        assertEquals("/ws?a=1" to 2048, SingBoxConfigBuilder.splitEarlyData("/ws?ed=2048&a=1"))
        assertEquals("/ws?a=1" to 64, SingBoxConfigBuilder.splitEarlyData("/ws?a=1&ed=64"))
    }

    @Test
    fun `the user override beats the link fingerprint`() {
        assertEquals("safari", SingBoxConfigBuilder.effectiveFingerprint(reality("chrome"), "safari"))
        assertEquals("chrome", SingBoxConfigBuilder.effectiveFingerprint(reality("chrome"), ""))
    }

    @Test
    fun `reality description never leaks the full public key`() {
        val line = SingBoxConfigBuilder.describeReality(reality(), "")!!
        assertTrue(line.contains("chrome(default)"))
        assertTrue(line.contains("pbk=ABCDEF"))
        assertFalse(line.contains("ABCDEFGHIJKLMNOP"))
        assertTrue(SingBoxConfigBuilder.describeReality(reality("firefox"), "ios")!!.contains("ios(override)"))
    }

    @Test
    fun `describeReality is silent for non reality configs`() {
        assertNull(SingBoxConfigBuilder.describeReality(reality().copy(security = SecurityType.TLS), ""))
    }
}
