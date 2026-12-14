package com.kestrel.vpn.data.parser

import com.kestrel.vpn.domain.model.Protocol
import com.kestrel.vpn.domain.model.SecurityType
import com.kestrel.vpn.domain.model.TransportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ConfigNormalizerTest {
    private fun raw(host: String = "example.com", port: Int = 443, credential: String = "id") = RawParsedConfig(
        protocol = Protocol.TROJAN, host = host, port = port, credential = credential, security = SecurityType.TLS
    )

    @Test
    fun `hosts are lowercased and stripped of brackets and trailing dots`() {
        assertEquals("example.com", ConfigNormalizer.normalizeHost(" EXAMPLE.com. "))
        assertEquals("2001:db8::1", ConfigNormalizer.normalizeHost("[2001:DB8::1]"))
    }

    @Test
    fun `hosts with separators or spaces are rejected`() {
        assertNull(ConfigNormalizer.normalizeHost("a b.com"))
        assertNull(ConfigNormalizer.normalizeHost("a.com/x"))
        assertNull(ConfigNormalizer.normalizeHost("   "))
        assertNull(ConfigNormalizer.normalizeHost(null))
    }

    @Test
    fun `equivalent spellings share one canonical key`() {
        val a = ConfigNormalizer.normalize(raw(host = "Example.COM"))
        val b = ConfigNormalizer.normalize(raw(host = "example.com."))
        assertEquals(a!!.canonicalKey, b!!.canonicalKey)
    }

    @Test
    fun `any real difference changes the canonical key`() {
        val base = ConfigNormalizer.normalize(raw())!!.canonicalKey
        assertNotEquals(base, ConfigNormalizer.normalize(raw(port = 8443))!!.canonicalKey)
        assertNotEquals(base, ConfigNormalizer.normalize(raw(credential = "other"))!!.canonicalKey)
    }

    @Test
    fun `invalid ports and empty credentials are rejected`() {
        assertNull(ConfigNormalizer.normalize(raw(port = 0)))
        assertNull(ConfigNormalizer.normalize(raw(port = 70000)))
        assertNull(ConfigNormalizer.normalize(raw(credential = "  ")))
    }

    @Test
    fun `vision flow variants collapse to one name`() {
        assertEquals("xtls-rprx-vision", ConfigNormalizer.normalizeFlow("xtls-rprx-vision-udp443"))
        assertEquals("", ConfigNormalizer.normalizeFlow(null))
    }

    @Test
    fun `alpn is sorted and deduplicated`() {
        assertEquals("h2,http/1.1", ConfigNormalizer.normalizeAlpn("http/1.1, H2,h2"))
        assertEquals("", ConfigNormalizer.normalizeAlpn(" "))
    }

    @Test
    fun `websocket links never keep h2 alpn`() {
        val cfg = ConfigNormalizer.normalize(raw().copy(transport = TransportType.WS, alpn = "h2,http/1.1"))
        assertNotNull(cfg)
        assertEquals("http/1.1", cfg!!.alpn)
    }

    @Test
    fun `paths always start with a slash`() {
        assertEquals("/", ConfigNormalizer.normalizePath(""))
        assertEquals("/a", ConfigNormalizer.normalizePath("a"))
        assertEquals("/a", ConfigNormalizer.normalizePath("/a"))
    }
}
