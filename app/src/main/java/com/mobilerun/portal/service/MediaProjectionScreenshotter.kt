package com.mobilerun.portal.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Base64
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import com.mobilerun.portal.ui.ScreenCaptureActivity
import java.io.ByteArrayOutputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean

/** One-off MediaProjection screenshot path for API 26-29. */
class MediaProjectionScreenshotter private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val projectionManager =
        appContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var pending: PendingCapture? = null
    private var cachedPermission: CachedPermission? = null

    private data class PendingCapture(
        val future: CompletableFuture<String>,
        val width: Int,
        val height: Int,
        val density: Int,
        val timeoutRunnable: Runnable,
    )

    private data class CachedPermission(val resultCode: Int, val data: Intent)

    fun capture(): CompletableFuture<String> {
        val future = CompletableFuture<String>()
        val metrics = resolveDisplayMetrics()
        val timeoutRunnable = Runnable { completePending("error: screenshot_timeout") }
        val capture = synchronized(lock) {
            if (pending != null) {
                future.complete("error: screenshot_in_flight")
                return future
            }
            PendingCapture(
                future,
                metrics.widthPixels,
                metrics.heightPixels,
                metrics.densityDpi,
                timeoutRunnable,
            ).also { pending = it }
        }
        mainHandler.postDelayed(timeoutRunnable, CAPTURE_TIMEOUT_MS)
        val cached = synchronized(lock) {
            cachedPermission?.let { CachedPermission(it.resultCode, Intent(it.data)) }
        }
        if (cached == null) launchPermissionPrompt()
        else startScreenshotService(cached.resultCode, cached.data)
        return capture.future
    }

    fun onPermissionResultFromService(resultCode: Int, data: Intent?): CompletableFuture<String> {
        val capture = synchronized(lock) { pending }
        if (capture == null) return CompletableFuture.completedFuture("error: no_pending_capture")
        if (resultCode != Activity.RESULT_OK || data == null) {
            clearCachedPermission()
            completePending("error: permission_denied")
            return capture.future
        }
        synchronized(lock) { cachedPermission = CachedPermission(resultCode, Intent(data)) }
        runCapture(capture, resultCode, data, allowPromptRetry = true)
        return capture.future
    }

    private fun startScreenshotService(resultCode: Int, data: Intent) {
        try {
            val intent = Intent(appContext, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_CAPTURE_SCREENSHOT
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            appContext.startForegroundService(intent)
        } catch (error: Exception) {
            Log.e(TAG, "Failed to start screenshot service", error)
            completePending("error: ${error.message}")
        }
    }

    private fun runCapture(
        capture: PendingCapture,
        resultCode: Int,
        data: Intent,
        allowPromptRetry: Boolean,
    ) {
        val thread = HandlerThread("MediaProjectionScreenshot").apply { start() }
        val handler = Handler(thread.looper)
        handler.post {
            var projection: MediaProjection? = null
            var display: android.hardware.display.VirtualDisplay? = null
            var reader: ImageReader? = null
            val done = AtomicBoolean(false)
            fun cleanup() {
                runCatching { display?.release() }
                runCatching { reader?.close() }
                runCatching { projection?.stop() }
                thread.quitSafely()
            }
            try {
                projection = projectionManager.getMediaProjection(resultCode, data)
                if (projection == null) {
                    if (allowPromptRetry && requestFreshPermissionPrompt()) {
                        cleanup()
                        return@post
                    }
                    completePending("error: projection_null")
                    cleanup()
                    return@post
                }
                projection.registerCallback(object : MediaProjection.Callback() {
                    override fun onStop() {
                        if (done.compareAndSet(false, true)) {
                            completePending("error: projection_stopped")
                            cleanup()
                        }
                    }
                }, handler)
                reader = ImageReader.newInstance(
                    capture.width,
                    capture.height,
                    PixelFormat.RGBA_8888,
                    2,
                )
                reader.setOnImageAvailableListener({ source ->
                    if (!done.compareAndSet(false, true)) return@setOnImageAvailableListener
                    var image: Image? = null
                    try {
                        image = source.acquireLatestImage()
                        completePending(
                            if (image == null) "error: no_image"
                            else encodeImage(image, capture.width, capture.height),
                        )
                    } catch (error: Exception) {
                        completePending("error: ${error.message}")
                    } finally {
                        runCatching { image?.close() }
                        cleanup()
                    }
                }, handler)
                display = projection.createVirtualDisplay(
                    "portal-screenshot",
                    capture.width,
                    capture.height,
                    capture.density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.surface,
                    null,
                    handler,
                )
            } catch (error: Exception) {
                Log.e(TAG, "Error starting screenshot capture", error)
                if (allowPromptRetry && requestFreshPermissionPrompt()) {
                    cleanup()
                    return@post
                }
                if (done.compareAndSet(false, true)) {
                    completePending("error: ${error.message}")
                    cleanup()
                }
            }
        }
    }

    private fun launchPermissionPrompt(): Boolean = try {
        appContext.startActivity(Intent(appContext, ScreenCaptureActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
        true
    } catch (error: Exception) {
        completePending("error: ${error.message}")
        false
    }

    private fun requestFreshPermissionPrompt(): Boolean {
        clearCachedPermission()
        return launchPermissionPrompt()
    }

    private fun clearCachedPermission() = synchronized(lock) { cachedPermission = null }

    private fun encodeImage(image: Image, width: Int, height: Int): String {
        val plane = image.planes[0]
        val rowPadding = plane.rowStride - plane.pixelStride * width
        val paddedWidth = width + if (plane.pixelStride > 0) rowPadding / plane.pixelStride else 0
        val raw = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
        raw.copyPixelsFromBuffer(plane.buffer)
        val cropped = if (rowPadding == 0) raw else Bitmap.createBitmap(raw, 0, 0, width, height)
        val output = ByteArrayOutputStream()
        val encoded = cropped.compress(Bitmap.CompressFormat.PNG, 100, output)
        if (cropped !== raw) raw.recycle()
        cropped.recycle()
        return if (encoded) Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        else "error: png_encode_failed"
    }

    private fun completePending(result: String) {
        val capture = synchronized(lock) { pending.also { pending = null } }
        if (capture != null) {
            mainHandler.removeCallbacks(capture.timeoutRunnable)
            capture.future.complete(result)
        }
    }

    private fun resolveDisplayMetrics(): DisplayMetrics {
        val manager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return DisplayMetrics().also {
            @Suppress("DEPRECATION")
            manager.defaultDisplay.getRealMetrics(it)
        }
    }

    companion object {
        private const val TAG = "MediaProjScreenshot"
        private const val CAPTURE_TIMEOUT_MS = 15_000L
        @Volatile private var instance: MediaProjectionScreenshotter? = null
        fun getInstance(context: Context): MediaProjectionScreenshotter =
            instance ?: synchronized(this) {
                instance ?: MediaProjectionScreenshotter(context).also { instance = it }
            }
    }
}
