package com.mobilerun.portal.service

import java.net.InetAddress
import java.security.MessageDigest

internal object LocalTransportSecurity {
    fun bindAddress(localOnly: Boolean): InetAddress? =
        if (localOnly) InetAddress.getByName("127.0.0.1") else null

    fun tokenMatches(provided: String?, expected: String): Boolean {
        if (provided == null) return false
        return MessageDigest.isEqual(
            provided.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8),
        )
    }
}
