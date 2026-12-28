package com.mobilerun.portal.service

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Bounds auto-accept behavior to the short window after a portal-initiated action.
 */
object AutoAcceptGate {
    private const val INSTALL_TTL_MS = 90_000L

    private val installAllowedUntilMs = AtomicLong(0L)
    private val installTreeDumped = AtomicBoolean(false)

    fun armInstall(ttlMs: Long = INSTALL_TTL_MS) {
        installAllowedUntilMs.set(System.currentTimeMillis() + ttlMs)
        installTreeDumped.set(false)
    }

    fun disarmInstall() {
        installAllowedUntilMs.set(0L)
    }

    fun isInstallArmed(now: Long = System.currentTimeMillis()): Boolean {
        val until = installAllowedUntilMs.get()
        if (until == 0L) return false
        if (now <= until) return true
        installAllowedUntilMs.compareAndSet(until, 0L)
        return false
    }

    fun shouldDumpInstallTree(): Boolean {
        return installTreeDumped.compareAndSet(false, true)
    }

}
