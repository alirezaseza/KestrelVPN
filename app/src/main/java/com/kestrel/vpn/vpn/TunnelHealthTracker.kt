package com.kestrel.vpn.vpn

/**
 * Turns a stream of health-probe outcomes into decisions. Extracted from the service so the
 * "how many failures before failover" rule is testable without Android.
 *
 * - A device that is simply offline is not the server's fault: it resets the streak and never fails over.
 * - Only "tunnel failed while the physical network is fine" counts toward failover.
 * - A probe that crashed says nothing about the tunnel: it neither resets nor extends the failure streak.
 */
internal class TunnelHealthTracker(private val maxConsecutiveFailures: Int) {

    data class Verdict(val offlineWhileConnected: Boolean, val shouldFailover: Boolean)

    private var failures = 0
    private var offline = false

    fun record(outcome: TunnelHealthOutcome): Verdict = when (outcome) {
        TunnelHealthOutcome.HEALTHY -> {
            failures = 0
            offline = false
            Verdict(offlineWhileConnected = false, shouldFailover = false)
        }
        TunnelHealthOutcome.DEVICE_OFFLINE -> {
            failures = 0
            offline = true
            Verdict(offlineWhileConnected = true, shouldFailover = false)
        }
        TunnelHealthOutcome.TUNNEL_FAILED_INTERNET_OK -> {
            failures++
            offline = false
            Verdict(offlineWhileConnected = false, shouldFailover = failures >= maxConsecutiveFailures)
        }
        TunnelHealthOutcome.PROBE_ERROR -> Verdict(offlineWhileConnected = offline, shouldFailover = false)
    }
}
