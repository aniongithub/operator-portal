package com.mobilerun.portal

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalUsbConformanceInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun runtimeMeetsAndroid11ProductFloor() {
        assertTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
        assertEquals(context.packageName, packageInfo(0).packageName)
    }

    @Test
    fun localUsbManifestExcludesExternalEntryPointsAndMediaCapturePermissions() {
        assertTrue(BuildConfig.LOCAL_ONLY)
        val packageManager = context.packageManager
        val forbidden = listOf(
            "com.mobilerun.portal.service.ReverseConnectionService",
            "com.mobilerun.portal.skydive.SkydiveService",
            "com.mobilerun.portal.update.UpdateInstallReceiver",
        )
        val packageInfo = packageInfo(
            PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS,
        )
        val packagedComponents = buildSet {
            packageInfo.services.orEmpty().mapTo(this) { it.name }
            packageInfo.receivers.orEmpty().mapTo(this) { it.name }
        }
        forbidden.forEach { className ->
            assertFalse("$className must not be packaged", className in packagedComponents)
        }

        val requestedPermissions =
            packageInfo(PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        assertFalse(
            android.Manifest.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION in requestedPermissions,
        )
        assertFalse(android.Manifest.permission.RECORD_AUDIO in requestedPermissions)
    }

    @Test
    fun shellCompatibleProviderRetainsLocalCapabilitiesAndRejectsCloudControls() {
        assertEquals("success", query("content://com.mobilerun.portal/version").getString("status"))
        assertEquals(
            "success",
            query("content://com.mobilerun.portal/triggers/catalog").getString("status"),
        )
        val cloud = query("content://com.mobilerun.portal/cloud/status")
        assertEquals("error", cloud.getString("status"))
        assertTrue(cloud.getString("error").contains("unavailable"))
    }

    private fun query(rawUri: String): JSONObject {
        context.contentResolver.query(Uri.parse(rawUri), null, null, null, null).use { cursor ->
            requireNotNull(cursor)
            check(cursor.moveToFirst())
            return JSONObject(cursor.getString(cursor.getColumnIndexOrThrow("result")))
        }
    }

    private fun packageInfo(flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(flags.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, flags)
        }
}
