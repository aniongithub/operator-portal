package com.mobilerun.portal.service

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalOnlyCapabilityPolicyTest {
    @Test
    fun `blocks every cloud content provider path`() {
        assertTrue(LocalOnlyCapabilityPolicy.isExternalProviderPath("/cloud/connect"))
        assertTrue(LocalOnlyCapabilityPolicy.isExternalProviderPath("/cloud/tasks/launch"))
        assertTrue(LocalOnlyCapabilityPolicy.isExternalProviderPath("/configure_reverse_connection"))
        assertFalse(LocalOnlyCapabilityPolicy.isExternalProviderPath("/toggle_socket_server"))
    }

    @Test
    fun `allows only uncredentialed loopback URLs in local mode`() {
        assertTrue(LocalOnlyCapabilityPolicy.allowsUrl(true, "http://127.0.0.1:8080/file"))
        assertTrue(LocalOnlyCapabilityPolicy.allowsUrl(true, "ws://[::1]:8081/"))
        assertFalse(LocalOnlyCapabilityPolicy.allowsUrl(true, "https://example.com/file"))
        assertFalse(LocalOnlyCapabilityPolicy.allowsUrl(true, "http://user@localhost/file"))
        assertTrue(LocalOnlyCapabilityPolicy.allowsUrl(false, "https://example.com/file"))
    }

    @Test
    fun `local websocket can drive preserved streaming primitives only in local mode`() {
        assertTrue(LocalOnlyCapabilityPolicy.allowsWebSocketStreaming(true, true, false))
        assertFalse(LocalOnlyCapabilityPolicy.allowsWebSocketStreaming(false, true, false))
        assertTrue(LocalOnlyCapabilityPolicy.allowsWebSocketStreaming(false, false, true))
    }

    @Test
    fun `local rtc configuration rejects external ICE servers`() {
        assertTrue(LocalOnlyCapabilityPolicy.rtcConfigurationIsLocal(JSONObject()))
        assertTrue(
            LocalOnlyCapabilityPolicy.rtcConfigurationIsLocal(
                JSONObject().put("iceServers", JSONArray()),
            ),
        )
        assertFalse(
            LocalOnlyCapabilityPolicy.rtcConfigurationIsLocal(
                JSONObject().put(
                    "iceServers",
                    JSONArray().put(JSONObject().put("urls", "stun:stun.example.com:3478")),
                ),
            ),
        )
    }
}
