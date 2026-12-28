package com.mobilerun.portal.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTransportSecurityTest {
    @Test
    fun `local only address is IPv4 loopback`() {
        val address = LocalTransportSecurity.bindAddress(localOnly = true)

        assertEquals("127.0.0.1", address?.hostAddress)
        assertTrue(address?.isLoopbackAddress == true)
    }

    @Test
    fun `upstream address preserves wildcard binding`() {
        assertNull(LocalTransportSecurity.bindAddress(localOnly = false))
    }

    @Test
    fun `token comparison rejects missing or different tokens`() {
        assertFalse(LocalTransportSecurity.tokenMatches(null, "expected"))
        assertFalse(LocalTransportSecurity.tokenMatches("other", "expected"))
        assertTrue(LocalTransportSecurity.tokenMatches("expected", "expected"))
    }
}
