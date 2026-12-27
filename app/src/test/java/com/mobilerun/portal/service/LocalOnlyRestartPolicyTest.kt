package com.mobilerun.portal.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalOnlyRestartPolicyTest {
    @Test
    fun `restores an explicitly enabled local server in no a11y mode`() {
        assertTrue(
            LocalOnlyCapabilityPolicy.shouldRestoreLocalServer(
                noA11yMode = true,
                socketServerEnabled = true,
                websocketEnabled = false,
            ),
        )
    }

    @Test
    fun `does not start a service when accessibility owns local servers`() {
        assertFalse(
            LocalOnlyCapabilityPolicy.shouldRestoreLocalServer(
                noA11yMode = false,
                socketServerEnabled = true,
                websocketEnabled = true,
            ),
        )
    }

    @Test
    fun `does not start a service when local servers are disabled`() {
        assertFalse(
            LocalOnlyCapabilityPolicy.shouldRestoreLocalServer(
                noA11yMode = true,
                socketServerEnabled = false,
                websocketEnabled = false,
            ),
        )
    }
}
