package com.kestrel.vpn.vpn

import com.kestrel.vpn.domain.model.ServerTier
import com.kestrel.vpn.domain.model.ServerWithResult

/** Pure failover selection, extracted from the service so it can be unit-tested. */
object FailoverPolicy {
    /**
     * First candidate (already sorted best-first) that has not failed in this session.
     * A server the last scan measured as DEAD is only a last resort: it is used when nothing else is
     * left, instead of being switched to while a better candidate is still available further down.
     */
    fun next(candidates: List<ServerWithResult>, failedKeys: Set<String>): ServerWithResult? {
        val remaining = candidates.filter { it.config.canonicalKey !in failedKeys }
        return remaining.firstOrNull { it.tier != ServerTier.DEAD } ?: remaining.firstOrNull()
    }
}
