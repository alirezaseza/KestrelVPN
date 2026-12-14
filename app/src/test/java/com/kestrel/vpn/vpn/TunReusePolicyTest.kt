package com.kestrel.vpn.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TunReusePolicyTest {
    @Test
    fun `signature ignores the order of packages`() {
        assertEquals(
            TunReusePolicy.signature("EXCLUDE", listOf("b.app", "a.app")),
            TunReusePolicy.signature("EXCLUDE", setOf("a.app", "b.app"))
        )
    }

    @Test
    fun `signature changes with mode or package set`() {
        val base = TunReusePolicy.signature("EXCLUDE", listOf("a"))
        assertNotEquals(base, TunReusePolicy.signature("INCLUDE", listOf("a")))
        assertNotEquals(base, TunReusePolicy.signature("EXCLUDE", listOf("a", "b")))
    }

    @Test
    fun `failover always keeps an existing tun so traffic is blocked not leaked`() {
        assertTrue(TunReusePolicy.shouldReuse(hasTun = true, isFailover = true, currentSignature = "x", newSignature = "y"))
    }

    @Test
    fun `manual switch reuses the tun only when the split plan is unchanged`() {
        assertTrue(TunReusePolicy.shouldReuse(true, false, "x", "x"))
        assertFalse(TunReusePolicy.shouldReuse(true, false, "x", "y"))
        assertFalse(TunReusePolicy.shouldReuse(true, false, null, "y"))
    }

    @Test
    fun `without an open tun there is nothing to reuse`() {
        assertFalse(TunReusePolicy.shouldReuse(false, true, "x", "x"))
    }
}
