package io.github.akubaru.cuplik

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import java.util.concurrent.Executors

class CuplikAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var overlay: OverlayController? = null
    private var busy = false

    override fun onServiceConnected() {
        instance = this
        CropCache.clearExpired(this)
        when {
            OnDemandService.isPending -> {
                TestReport.add(this, "\nservice on in ${OnDemandService.finishStart()}ms")
                capture()
            }
            // Left on by a crash or a reboot in the middle of a capture.
            OnDemandService.isAvailable(this) -> turnOffIfOnDemand()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The frozen picture no longer matches the screen after a rotation.
        overlay?.close()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        shutDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutDown()
        worker.shutdown()
        super.onDestroy()
    }

    /** In on-demand mode the service lives only as long as one capture. */
    fun turnOffIfOnDemand() {
        if (busy || overlay != null || !OnDemandService.isAvailable(this)) return
        instance = null
        disableSelf()
        TestReport.add(this, "service off")
    }

    private fun shutDown() {
        instance = null
        overlay?.close()
        main.removeCallbacksAndMessages(null)
        busy = false
    }

    /** Closes the control center, freezes the screen, then shows the selection overlay. */
    @SuppressLint("MissingPermission") // The broadcast is only restricted from Android 12 on.
    fun capture() {
        if (busy || overlay != null) return
        busy = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            @Suppress("DEPRECATION")
            sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
        }
        val start = SystemClock.elapsedRealtime()
        main.postDelayed({ waitForShade(start) }, SHADE_MIN_MILLIS)
    }

    private fun waitForShade(start: Long) {
        val waited = SystemClock.elapsedRealtime() - start
        val open = isShadeOpen()
        if (open && waited < SHADE_MAX_MILLIS) {
            main.postDelayed({ waitForShade(start) }, 40)
            return
        }
        // One more beat lets the last animation frame leave the screen.
        main.postDelayed({ shoot(waited, open) }, 60)
    }

    private fun isShadeOpen(): Boolean {
        val screenHeight = resources.displayMetrics.heightPixels
        val rect = Rect()
        return windows.any {
            it.getBoundsInScreen(rect)
            it.type == AccessibilityWindowInfo.TYPE_SYSTEM && rect.height() > screenHeight / 2
        }
    }

    private fun shoot(shadeMillis: Long, shadeStillOpen: Boolean) {
        val start = SystemClock.elapsedRealtime()
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                try {
                    val bitmap = result.toBitmap()
                    val shotMillis = SystemClock.elapsedRealtime() - start
                    if (!BuildConfig.PROTOTYPE) {
                        main.post { showOverlay(bitmap, null, emptyList()) }
                        return
                    }
                    val snapshot = NodeReader.read(windows)
                    val nodeMillis = SystemClock.elapsedRealtime() - start - shotMillis
                    val finder = ImageNodeFinder(
                        bitmap.width, bitmap.height,
                        (MIN_IMAGE_DP * resources.displayMetrics.density).toInt(),
                    )
                    val images = finder.find(snapshot.nodes)
                    TestReport.add(
                        this@CuplikAccessibilityService,
                        describe(shadeMillis, shadeStillOpen, shotMillis, nodeMillis, snapshot, images),
                    )
                    main.post { showOverlay(bitmap, finder, images) }
                } catch (e: Exception) {
                    fail(e.javaClass.simpleName)
                }
            }

            override fun onFailure(errorCode: Int) = fail("screenshot $errorCode")
        })
    }

    private fun showOverlay(bitmap: Bitmap, finder: ImageNodeFinder?, images: List<ImageCandidate>) {
        busy = false
        if (instance !== this) return
        overlay = OverlayController(this, worker, bitmap, finder, images) {
            overlay = null
            turnOffIfOnDemand()
        }.also { it.show() }
    }

    private fun fail(reason: String) {
        TestReport.add(this, "FAILED $reason")
        main.post {
            busy = false
            Toast.makeText(this, getString(R.string.failed, reason), Toast.LENGTH_LONG).show()
            turnOffIfOnDemand()
        }
    }

    private fun describe(
        shadeMillis: Long,
        shadeStillOpen: Boolean,
        shotMillis: Long,
        nodeMillis: Long,
        snapshot: NodeSnapshot,
        images: List<ImageCandidate>,
    ): String {
        val certain = images.count { it.confidence == Confidence.CERTAIN }
        val classes = snapshot.nodes.groupingBy { it.className.substringAfterLast('.') }
            .eachCount().entries.sortedByDescending { it.value }.take(8)
            .joinToString { "${it.key}:${it.value}" }
        return "\n[${snapshot.packages.joinToString()}]\n" +
            "shade ${shadeMillis}ms${if (shadeStillOpen) " STILL OPEN" else ""}, " +
            "shot ${shotMillis}ms, nodes ${snapshot.nodes.size} in ${nodeMillis}ms" +
            "${if (snapshot.truncated) " TRUNCATED" else ""}\n" +
            "images certain $certain, maybe ${images.size - certain}\n$classes"
    }

    private fun ScreenshotResult.toBitmap(): Bitmap = hardwareBuffer.use { buffer ->
        val wrapped = checkNotNull(Bitmap.wrapHardwareBuffer(buffer, colorSpace)) { "buffer" }
        wrapped.copy(Bitmap.Config.ARGB_8888, false).also { wrapped.recycle() }
    }

    companion object {
        private const val SHADE_MIN_MILLIS = 250L
        private const val SHADE_MAX_MILLIS = 1500L
        private const val MIN_IMAGE_DP = 48

        /** Set while the user has the service switched on. Main thread only. */
        var instance: CuplikAccessibilityService? = null
            private set
    }
}
