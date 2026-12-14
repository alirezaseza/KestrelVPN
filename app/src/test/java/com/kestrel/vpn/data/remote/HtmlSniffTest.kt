package com.kestrel.vpn.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlSniffTest {
    @Test
    fun `login pages are detected even with a bom or leading whitespace`() {
        assertTrue(looksLikeHtml("<!DOCTYPE html><html><body>Login</body></html>"))
        assertTrue(looksLikeHtml("\uFEFF  \n<HTML lang=en>"))
        assertTrue(looksLikeHtml("\r\n<body>blocked</body>"))
    }

    @Test
    fun `config lists and base64 blobs are not html`() {
        assertFalse(looksLikeHtml("vless://id@1.2.3.4:443?type=tcp#a\nvmess://abc"))
        assertFalse(looksLikeHtml("dmxlc3M6Ly9pZEAxLjIuMy40OjQ0Mw=="))
        assertFalse(looksLikeHtml(""))
    }
}
