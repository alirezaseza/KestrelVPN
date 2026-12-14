package com.kestrel.vpn.vpn

/**
 * When may the open TUN interface be kept while the core restarts? Pure logic, extracted from
 * KestrelVpnService so the leak-relevant rule is covered by unit tests.
 *
 * Keeping the TUN open black-holes traffic during a restart (kill-switch); closing it would send
 * traffic over the physical network. A manual server switch may reuse it only when the split-tunnel
 * plan is unchanged, because the plan is baked into the interface when it is established.
 */
internal object TunReusePolicy {
    fun signature(splitMode: Any?, splitPackages: Collection<String>): String =
        "$splitMode|${splitPackages.sorted().joinToString(",")}"

    fun shouldReuse(hasTun: Boolean, isFailover: Boolean, currentSignature: String?, newSignature: String): Boolean =
        hasTun && (isFailover || currentSignature == newSignature)
}
