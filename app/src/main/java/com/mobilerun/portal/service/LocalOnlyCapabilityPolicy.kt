package com.mobilerun.portal.service

import org.json.JSONObject
import java.net.URI

internal object LocalOnlyCapabilityPolicy {
    private val externalProviderPaths = setOf(
        "/cloud/connect",
        "/cloud/status",
        "/cloud/tasks/launch",
        "/cloud/reconnect_after_restart",
        "/configure_reverse_connection",
        "/toggle_production_mode",
    )

    private val externalActionMethods = setOf(
        "cloud/reconnectAfterRestart/set",
        "cloud/reconnectAfterRestart/status",
    )

    fun isExternalProviderPath(path: String): Boolean = path in externalProviderPaths

    fun isExternalAction(method: String): Boolean = method in externalActionMethods

    fun isLoopbackUrl(value: String): Boolean {
        val uri = try {
            URI(value)
        } catch (_: IllegalArgumentException) {
            return false
        }
        if (uri.scheme?.lowercase() !in setOf("http", "https", "ws", "wss")) return false
        if (uri.userInfo != null) return false
        val host = uri.host?.removeSurrounding("[", "]")?.lowercase() ?: return false
        return host == "localhost" || host == "127.0.0.1" || host == "::1"
    }

    fun allowsUrl(localOnly: Boolean, value: String): Boolean = !localOnly || isLoopbackUrl(value)

    fun allowsWebSocketStreaming(
        localOnly: Boolean,
        isLocalWebSocket: Boolean,
        isReverseWebSocket: Boolean,
    ): Boolean = isReverseWebSocket || (localOnly && isLocalWebSocket)

    fun shouldRestoreLocalServer(
        noA11yMode: Boolean,
        socketServerEnabled: Boolean,
        websocketEnabled: Boolean,
    ): Boolean = noA11yMode && (socketServerEnabled || websocketEnabled)

    fun rtcConfigurationIsLocal(params: JSONObject): Boolean {
        val iceServers = params.optJSONArray("iceServers") ?: return true
        return iceServers.length() == 0
    }
}
