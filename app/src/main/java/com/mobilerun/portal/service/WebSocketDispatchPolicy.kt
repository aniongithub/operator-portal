package com.mobilerun.portal.service

internal enum class WebSocketDispatchBucket {
    SIGNALING,
    LIGHTWEIGHT,
    COMMAND,
    INSTALL,
    SMS,
    LOCATION,
}

internal object WebSocketDispatchPolicy {
    fun bucketForNormalizedMethod(normalizedMethod: String): WebSocketDispatchBucket {
        return when {
            normalizedMethod == "install" -> WebSocketDispatchBucket.INSTALL
            normalizedMethod.startsWith("sms/") -> WebSocketDispatchBucket.SMS
            // Waits up to 10 s for a fix, so it must not hold up commands.
            normalizedMethod == "location/get" -> WebSocketDispatchBucket.LOCATION
            else -> WebSocketDispatchBucket.COMMAND
        }
    }

    /**
     * Commands, installs, SMS calls and location reads act for a caller whose call failed with its
     * socket and may be retried, so they run only while that socket is current.
     */
    fun requiresOriginSocket(bucket: WebSocketDispatchBucket): Boolean =
        bucket == WebSocketDispatchBucket.COMMAND ||
            bucket == WebSocketDispatchBucket.INSTALL ||
            bucket == WebSocketDispatchBucket.SMS ||
            bucket == WebSocketDispatchBucket.LOCATION

    internal fun shouldTraceExecutionTiming(normalizedMethod: String): Boolean =
        normalizedMethod == "state" ||
            normalizedMethod == "packages" ||
            normalizedMethod == "screenshot"
}
