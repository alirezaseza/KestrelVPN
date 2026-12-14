package com.kestrel.vpn.engine.selection

import com.kestrel.vpn.domain.model.Protocol
import com.kestrel.vpn.domain.model.ProxyConfig
import com.kestrel.vpn.domain.model.ServerTier
import com.kestrel.vpn.engine.core.TlsPolicy
import com.kestrel.vpn.engine.probe.ConnectivityChecker
import com.kestrel.vpn.engine.probe.PingProbeOutcome
import com.kestrel.vpn.engine.probe.ProxyProber
import com.kestrel.vpn.engine.probe.SpeedProbeOutcome
import com.kestrel.vpn.engine.scheduler.InMemoryConfigRepo
import com.kestrel.vpn.engine.scoring.ServerScorer
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerCheckerTest {
    private val config = ProxyConfig(
        canonicalKey = "k1", protocol = Protocol.VLESS, host = "node.example.com",
        port = 443, credential = "uuid-1"
    )
    private val alive = PingProbeOutcome(alive = true, pingMs = 150, jitterMs = 10, timedOut = false)
    private val dead = PingProbeOutcome(alive = false, pingMs = null, jitterMs = null, timedOut = false, failureReason = "refused")

    private class FakeProber(
        var ping: PingProbeOutcome,
        var speed: SpeedProbeOutcome = SpeedProbeOutcome(success = true, speedKbps = 5_000, timedOut = false)
    ) : ProxyProber {
        var pingCalls = 0
        var speedCalls = 0
        override suspend fun runPingStage(config: ProxyConfig, samples: Int): PingProbeOutcome {
            pingCalls++
            return ping
        }
        override suspend fun runSpeedStage(config: ProxyConfig, payloadKb: Int): SpeedProbeOutcome {
            speedCalls++
            return speed
        }
    }

    private class FakeConnectivity(
        var reachable: Boolean = true,
        var deviceKbps: Int? = null
    ) : ConnectivityChecker {
        override suspend fun isInternetReachable(): Boolean = reachable
        override suspend fun deviceDownloadKbps(): Int? = deviceKbps
    }

    private fun checker(repo: InMemoryConfigRepo, prober: ProxyProber, net: ConnectivityChecker) =
        ServerChecker(repo, prober, ServerScorer(), net, mockk<TlsPolicy>(relaxed = true))

    @Test
    fun `phone without internet is reported and nothing is tested or saved`() = runTest {
        val repo = InMemoryConfigRepo(listOf(config))
        val prober = FakeProber(alive)
        val out = checker(repo, prober, FakeConnectivity(reachable = false)).check(config, "wifi", 512)
        assertEquals(ServerCheckOutcome.DeviceOffline, out)
        assertEquals(0, prober.pingCalls)
        assertNull(repo.getTestResult("k1", "wifi"))
    }

    @Test
    fun `server without ping is NoPing and recorded as dead`() = runTest {
        val repo = InMemoryConfigRepo(listOf(config))
        val prober = FakeProber(dead)
        val out = checker(repo, prober, FakeConnectivity()).check(config, "wifi", 512)
        assertEquals(ServerCheckOutcome.NoPing, out)
        assertEquals(2, prober.pingCalls) // one retry
        assertEquals(ServerTier.DEAD, repo.getTestResult("k1", "wifi")?.tier)
    }

    @Test
    fun `no ping while the phone went offline never punishes the server`() = runTest {
        val repo = InMemoryConfigRepo(listOf(config))
        val net = object : ConnectivityChecker {
            private var calls = 0
            // reachable at the start, gone when the verdict is made
            override suspend fun isInternetReachable(): Boolean = calls++ == 0
        }
        val out = checker(repo, FakeProber(dead), net).check(config, "wifi", 512)
        assertEquals(ServerCheckOutcome.DeviceOffline, out)
        assertNull(repo.getTestResult("k1", "wifi"))
    }

    @Test
    fun `ping only mode accepts a server as soon as it answers`() = runTest {
        val repo = InMemoryConfigRepo(listOf(config))
        val prober = FakeProber(alive)
        val out = checker(repo, prober, FakeConnectivity()).check(config, "wifi", 512, checkSpeed = false)
        assertEquals(ServerCheckOutcome.Online(150, 0), out)
        assertEquals(0, prober.speedCalls)
        assertFalse(repo.getTestResult("k1", "wifi")!!.testedWithSpeed)
    }

    @Test
    fun `fast server is online and its speed is stored as measured`() = runTest {
        val repo = InMemoryConfigRepo(listOf(config))
        val out = checker(repo, FakeProber(alive), FakeConnectivity()).check(config, "wifi", 512)
        assertEquals(ServerCheckOutcome.Online(150, 5_000), out)
        val saved = repo.getTestResult("k1", "wifi")!!
        assertTrue(saved.testedWithSpeed)
        assertEquals(5_000, saved.speedKbps)
    }

    @Test
    fun `slow server is TooSlow when the phone connection itself is fine`() = runTest {
        val repo = InMemoryConfigRepo(listOf(config))
        val prober = FakeProber(alive, SpeedProbeOutcome(success = true, speedKbps = 50, timedOut = false))
        val out = checker(repo, prober, FakeConnectivity(deviceKbps = 20_000)).check(config, "wifi", 512)
        assertEquals(ServerCheckOutcome.TooSlow(50), out)
    }

    @Test
    fun `slow result is not blamed on the server when the phone is slower than the minimum`() = runTest {
        val repo = InMemoryConfigRepo(listOf(config))
        val prober = FakeProber(alive, SpeedProbeOutcome(success = true, speedKbps = 50, timedOut = false))
        val out = checker(repo, prober, FakeConnectivity(deviceKbps = 100)).check(config, "wifi", 512)
        assertTrue(out is ServerCheckOutcome.Online)
    }

    @Test
    fun `speed is shown but never rejects when the minimum is not enforced`() = runTest {
        val repo = InMemoryConfigRepo(listOf(config))
        val prober = FakeProber(alive, SpeedProbeOutcome(success = true, speedKbps = 50, timedOut = false))
        val out = checker(repo, prober, FakeConnectivity(deviceKbps = 20_000))
            .check(config, "wifi", 512, enforceMinSpeed = false)
        assertEquals(ServerCheckOutcome.Online(150, 50), out)
        assertNotNull(repo.getTestResult("k1", "wifi"))
    }
}
