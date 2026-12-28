package com.mobilerun.portal.providerprobe

import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ForeignUidProviderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val versionUri = Uri.parse("content://com.mobilerun.portal/version")
    private val socketUri = Uri.parse("content://com.mobilerun.portal/toggle_socket_server")

    @Test
    fun separatelySignedForeignUidCannotReadOrMutatePortalProvider() {
        val portalUid = context.packageManager
            .getApplicationInfo("com.mobilerun.portal", 0)
            .uid
        assertNotEquals("probe must run under a foreign app UID", portalUid, context.applicationInfo.uid)

        assertThrows(SecurityException::class.java) {
            context.contentResolver.query(versionUri, null, null, null, null)?.close()
        }
        assertThrows(SecurityException::class.java) {
            context.contentResolver.insert(
                socketUri,
                ContentValues().apply { put("enabled", true) },
            )
        }
        assertThrows(SecurityException::class.java) {
            context.contentResolver.bulkInsert(socketUri, arrayOf(ContentValues()))
        }
        assertThrows(SecurityException::class.java) {
            context.contentResolver.update(socketUri, ContentValues(), null, null)
        }
        assertThrows(SecurityException::class.java) {
            context.contentResolver.delete(socketUri, null, null)
        }
        assertThrows(SecurityException::class.java) {
            context.contentResolver.call(
                "com.mobilerun.portal",
                "probe",
                null,
                Bundle.EMPTY,
            )
        }
        assertThrows(SecurityException::class.java) {
            context.contentResolver.openFileDescriptor(versionUri, "r")?.close()
        }
    }
}
