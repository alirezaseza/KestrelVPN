package com.kestrel.vpn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionSnapshotTest {

    @Test
    fun `default snapshot is disconnected and idle`() {
        val s = ConnectionSnapshot()
        assertEquals(ConnectionStatus.DISCONNECTED, s.status)
        assertFalse(s.isActiveOrTransitioning)
        assertFalse(s.isOfflineWhileConnected)
    }

    @Test
    fun `connecting connected and failing over count as active`() {
        listOf(ConnectionStatus.CONNECTING, ConnectionStatus.CONNECTED, ConnectionStatus.FAILING_OVER)
            .forEach { assertTrue("$it", ConnectionSnapshot(status = it).isActiveOrTransitioning) }
    }

    @Test
    fun `disconnected disconnecting and error do not count as active`() {
        listOf(ConnectionStatus.DISCONNECTED, ConnectionStatus.DISCONNECTING, ConnectionStatus.ERROR)
            .forEach { assertFalse("$it", ConnectionSnapshot(status = it).isActiveOrTransitioning) }
    }
}
