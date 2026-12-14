package com.kestrel.vpn.engine.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolveCacheTest {
    private var now = 1_000_000L

    private fun cache(max: Int = 3) = ResolveCache(
        maxEntries = max,
        positiveTtlMs = 10_000L,
        negativeTtlMs = 2_000L,
        clock = { now }
    )

    @Test
    fun `unknown host is a miss`() {
        assertFalse(cache().get("a.example").known)
    }

    @Test
    fun `hit is served until its ttl expires`() {
        val c = cache()
        c.put("a.example", "1.2.3.4")
        now += 9_999L
        assertEquals("1.2.3.4", c.get("a.example").ip)
        now += 2L
        assertFalse(c.get("a.example").known)
    }

    @Test
    fun `failure is remembered but only for the shorter negative ttl`() {
        val c = cache()
        c.put("dead.example", null)
        val hit = c.get("dead.example")
        assertTrue(hit.known)
        assertNull(hit.ip)
        now += 2_001L
        assertFalse(c.get("dead.example").known)
    }

    @Test
    fun `least recently used entry is evicted at the size limit`() {
        val c = cache(max = 3)
        c.put("a", "1.1.1.1")
        c.put("b", "2.2.2.2")
        c.put("c", "3.3.3.3")
        c.get("a") // a becomes most recent
        c.put("d", "4.4.4.4") // evicts b
        assertEquals(3, c.size())
        assertTrue(c.get("a").known)
        assertFalse(c.get("b").known)
        assertTrue(c.get("d").known)
    }

    @Test
    fun `putIfAbsent never overwrites a live answer`() {
        val c = cache()
        c.put("a.example", "1.2.3.4")
        c.putIfAbsent("a.example", null)
        assertEquals("1.2.3.4", c.get("a.example").ip)
        c.putIfAbsent("b.example", null)
        assertTrue(c.get("b.example").known)
    }
}
