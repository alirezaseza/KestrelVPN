package com.kestrel.vpn.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ProxyLinkParserHardeningTest {
    private val parser = ProxyLinkParser()
    private val uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"
    private val pbk = "Zk1sWm5aaVhNa2N1c1ZGd0Q1d0M2a0tYb1BmV0Z2T3A"

    @Test
    fun `reality key in standard base64 with padding is converted for sing-box`() {
        val cfg = parser.parseLine(
            "vless://$uuid@1.2.3.4:443?type=tcp&security=reality&pbk=ab+cd/ef==&sid=ab&sni=a.com#R"
        )
        assertNotNull(cfg)
        assertEquals("ab-cd_ef", cfg!!.realityPublicKey)
    }

    @Test
    fun `an already url safe reality key is left untouched`() {
        val cfg = parser.parseLine("vless://$uuid@1.2.3.4:443?security=reality&pbk=$pbk&sid=0a1b&sni=a.com")
        assertEquals(pbk, cfg!!.realityPublicKey)
    }

    @Test
    fun `malformed reality short ids are rejected`() {
        val base = "vless://$uuid@1.2.3.4:443?security=reality&pbk=$pbk&sni=a.com"
        assertNull(parser.parseLine("$base&sid=abc"))               // odd length
        assertNull(parser.parseLine("$base&sid=xyz1"))              // not hex
        assertNull(parser.parseLine("$base&sid=0123456789abcdef01")) // longer than 8 bytes
        assertNotNull(parser.parseLine("$base&sid=0123456789abcdef"))
        assertNotNull(parser.parseLine(base))                        // empty is allowed
    }

    @Test
    fun `tcp header obfuscation is rejected for vless and vmess`() {
        assertNull(parser.parseLine("vless://$uuid@example.com:80?type=tcp&headerType=http&host=a.com"))
        assertNotNull(parser.parseLine("vless://$uuid@example.com:80?type=tcp&headerType=none"))
        val json = """{"add":"example.com","port":"80","id":"$uuid","net":"tcp","type":"http","ps":"x"}"""
        val link = "vmess://" + Base64.getEncoder().encodeToString(json.toByteArray())
        assertNull(parser.parseLine(link))
    }

    @Test
    fun `vless encryption other than none is rejected`() {
        assertNull(parser.parseLine("vless://$uuid@example.com:443?type=tcp&security=tls&encryption=mlkem768x25519plus.native.0rtt.abc"))
        assertNotNull(parser.parseLine("vless://$uuid@example.com:443?type=tcp&security=tls&encryption=none"))
    }

    @Test
    fun `xray style shadowsocks cipher names are mapped to the sing-box names`() {
        assertEquals("chacha20-ietf-poly1305", ConfigNormalizer.normalizeShadowsocksMethod("CHACHA20-POLY1305"))
        assertEquals("xchacha20-ietf-poly1305", ConfigNormalizer.normalizeShadowsocksMethod("xchacha20-poly1305"))
        assertEquals("aes-256-gcm", ConfigNormalizer.normalizeShadowsocksMethod(" aes-256-gcm "))
        val userInfo = Base64.getEncoder().withoutPadding().encodeToString("chacha20-poly1305:pw".toByteArray())
        val cfg = parser.parseLine("ss://$userInfo@example.com:8388#s")
        assertEquals("chacha20-ietf-poly1305", cfg!!.method)
    }

    @Test
    fun `short id and key helpers`() {
        assertTrue(ConfigNormalizer.isValidShortId(""))
        assertTrue(ConfigNormalizer.isValidShortId("ab"))
        assertFalse(ConfigNormalizer.isValidShortId("a"))
        assertEquals("", ConfigNormalizer.normalizeRealityKey(null))
    }
}
