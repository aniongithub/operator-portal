package com.mobilerun.portal.ui

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import com.mobilerun.portal.service.AutoAcceptGate
import com.mobilerun.portal.service.ScreenCaptureService

/** Invisible activity that requests one MediaProjection grant for screenshot capture. */
class ScreenCaptureActivity : Activity() {
    companion object {
        private const val REQUEST_CODE_CAPTURE = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            AutoAcceptGate.armMediaProjection()
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CODE_CAPTURE)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_CODE_CAPTURE) {
            super.onActivityResult(requestCode, resultCode, data)
            return
        }
        AutoAcceptGate.disarmMediaProjection()
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_CAPTURE_SCREENSHOT
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        startForegroundService(serviceIntent)
        finish()
    }
}
