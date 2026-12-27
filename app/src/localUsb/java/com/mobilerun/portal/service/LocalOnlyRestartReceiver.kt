package com.mobilerun.portal.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.mobilerun.portal.config.ConfigManager

internal fun shouldRestoreLocalServer(
    noA11yMode: Boolean,
    socketServerEnabled: Boolean,
    websocketEnabled: Boolean,
): Boolean = noA11yMode && (socketServerEnabled || websocketEnabled)

class LocalOnlyRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val config = ConfigManager.getInstance(context)
        if (!shouldRestoreLocalServer(
                noA11yMode = config.noA11yMode,
                socketServerEnabled = config.socketServerEnabled,
                websocketEnabled = config.websocketEnabled,
            )
        ) {
            return
        }

        try {
            context.startForegroundService(Intent(context, PortalService::class.java))
        } catch (error: RuntimeException) {
            Log.e(TAG, "Could not restore local servers after $action", error)
        }
    }

    private companion object {
        const val TAG = "LocalOnlyRestart"
    }
}
