package com.kestrel.vpn.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DiagnosticsLogHardeningTest {
    @After
    fun tearDown() {
        DiagnosticsLog.detachFile()
        DiagnosticsLog.clear()
    }

    @Test
    fun `clock times and mac like strings are not mistaken for ipv6`() {
        val text = "started 12:34:56 mac aa:bb:cc ratio 3:4"
        assertEquals(text, DiagnosticsLog.redact(text))
    }

    @Test
    fun `compressed and full ipv6 addresses are redacted`() {
        assertFalse(DiagnosticsLog.redact("peer ::1 up").contains("::1"))
        assertFalse(DiagnosticsLog.redact("peer fe80::1ff:fe23:4567:890a x").contains("fe80"))
        assertFalse(DiagnosticsLog.redact("peer 2001:0db8:85a3:0000:0000:8a2e:0370:7334 x").contains("2001"))
        assertTrue(DiagnosticsLog.redact("2001:db8::1").contains("<ip6>"))
    }

    @Test
    fun `mirror file stays bounded and keeps the newest lines`() {
        val f = File.createTempFile("diag", ".log")
        try {
            DiagnosticsLog.clear()
            DiagnosticsLog.attachFile(f)
            val filler = "x".repeat(400)
            repeat(2_000) { DiagnosticsLog.add("t", "line $it $filler") }
            assertTrue("file too large: ${f.length()}", f.length() <= 260L * 1024L)
            assertTrue(f.readText().contains("line 1999"))
        } finally {
            f.delete()
        }
    }

    @Test
    fun `previous session is exposed after re-attaching`() {
        val f = File.createTempFile("diag", ".log")
        try {
            DiagnosticsLog.clear()
            DiagnosticsLog.attachFile(f)
            DiagnosticsLog.add("t", "before the crash")
            DiagnosticsLog.attachFile(f)
            assertTrue(DiagnosticsLog.dump().contains("before the crash"))
        } finally {
            f.delete()
        }
    }
}
