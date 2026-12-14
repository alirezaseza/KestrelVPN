package com.kestrel.vpn.engine.scheduler

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveConcurrencyControllerTest {

    @Test
    fun `initial value is clamped into the allowed range`() {
        assertEquals(12, AdaptiveConcurrencyController(initialConcurrency = 100).currentLimit(false))
        assertEquals(2, AdaptiveConcurrencyController(initialConcurrency = 0).currentLimit(false))
    }

    @Test
    fun `constrained device caps the limit at four`() {
        val c = AdaptiveConcurrencyController()
        assertEquals(4, c.currentLimit(deviceConstrained = true))
    }

    @Test
    fun `constrained device halves the limit down to the minimum`() {
        val c = AdaptiveConcurrencyController()
        assertEquals(4, c.recordOutcome(timedOut = false, deviceConstrained = true))
        assertEquals(2, c.recordOutcome(timedOut = false, deviceConstrained = true))
        assertEquals(2, c.recordOutcome(timedOut = false, deviceConstrained = true))
    }

    @Test
    fun `ten stable successes raise the limit by one`() {
        val c = AdaptiveConcurrencyController()
        repeat(9) { assertEquals(8, c.recordOutcome(timedOut = false, deviceConstrained = false)) }
        assertEquals(9, c.recordOutcome(timedOut = false, deviceConstrained = false))
    }

    @Test
    fun `limit never exceeds the maximum`() {
        val c = AdaptiveConcurrencyController(initialConcurrency = 12)
        repeat(30) { c.recordOutcome(timedOut = false, deviceConstrained = false) }
        assertEquals(12, c.currentLimit(false))
    }

    @Test
    fun `a timeout spike over a full window halves the limit`() {
        val c = AdaptiveConcurrencyController()
        repeat(7) { assertEquals(8, c.recordOutcome(timedOut = true, deviceConstrained = false)) }
        assertEquals(4, c.recordOutcome(timedOut = true, deviceConstrained = false))
    }

    @Test
    fun `a single timeout resets the stable streak`() {
        val c = AdaptiveConcurrencyController()
        repeat(9) { c.recordOutcome(timedOut = false, deviceConstrained = false) }
        c.recordOutcome(timedOut = true, deviceConstrained = false)
        // The streak restarted, so nine more successes are still not enough.
        repeat(9) { assertEquals(8, c.recordOutcome(timedOut = false, deviceConstrained = false)) }
    }

    @Test
    fun `limit never drops below the minimum`() {
        val c = AdaptiveConcurrencyController(initialConcurrency = 2)
        repeat(20) { c.recordOutcome(timedOut = true, deviceConstrained = false) }
        assertEquals(2, c.currentLimit(false))
    }
}
