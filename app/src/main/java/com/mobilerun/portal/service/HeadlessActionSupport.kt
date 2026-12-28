package com.mobilerun.portal.service

object HeadlessActionSupport {
    fun isAllowed(normalizedMethod: String): Boolean {
        return normalizedMethod == "version" ||
            normalizedMethod == "timezone/get" ||
            normalizedMethod == "location/get" ||
            normalizedMethod == "global" ||
            normalizedMethod == "screen/keepAwake/set" ||
            normalizedMethod == "screen/keepAwake/status" ||
            normalizedMethod == "cloud/reconnectAfterRestart/status" ||
            normalizedMethod == "app/deep-links" ||
            normalizedMethod == "app/deep-link/resolve" ||
            normalizedMethod == "clipboard/get" ||
            normalizedMethod == "clipboard/set" ||
            normalizedMethod.startsWith("sms/") ||
            normalizedMethod.startsWith("triggers/")
    }
}
