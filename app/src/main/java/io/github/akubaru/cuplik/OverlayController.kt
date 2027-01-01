package io.github.akubaru.cuplik

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.util.concurrent.ExecutorService

/** Owns the full-screen selection window from show to close. */
class OverlayController(
    private val service: AccessibilityService,
    private val worker: ExecutorService,
    private val screen: Bitmap,
    private val finder: ImageNodeFinder,
    private val images: List<ImageCandidate>,
    private val onClosed: () -> Unit,
) {
    private val context =
        ContextThemeWrapper(service, android.R.style.Theme_DeviceDefault_DayNight)
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val density = service.resources.displayMetrics.density
    private var selection: Box? = null
    private var closed = false

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = close()
    }

    private val root = object : FrameLayout(context) {
        private val back: Any? =
            if (Build.VERSION.SDK_INT >= 33) OnBackInvokedCallback { close() } else null

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (Build.VERSION.SDK_INT >= 33) {
                findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, back as OnBackInvokedCallback
                )
            }
        }

        override fun onDetachedFromWindow() {
            if (Build.VERSION.SDK_INT >= 33) {
                findOnBackInvokedDispatcher()
                    ?.unregisterOnBackInvokedCallback(back as OnBackInvokedCallback)
            }
            super.onDetachedFromWindow()
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) close()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private val message = TextView(context).apply {
        setTextColor(Color.WHITE)
        setText(R.string.hint)
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }
    private val actions = LinearLayout(context)
    private val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(0xE6202124.toInt())
        setPadding(dp(8), dp(8), dp(8), dp(8))
        // Keeps touches on the panel from starting a new selection.
        isClickable = true
    }

    fun show() {
        root.addView(
            SelectionView(context, screen, images, ::onStroke, ::onTap),
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
        panel.addView(message)
        panel.addView(actions)
        root.addView(panel, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        showActions()
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                    WindowInsets.Type.ime()
            )
            panel.setPadding(dp(8) + bars.left, dp(8), dp(8) + bars.right, dp(8) + bars.bottom)
            insets
        }
        val params = WindowManager.LayoutParams(
            MATCH_PARENT, MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE,
        ).apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        }
        windowManager.addView(root, params)
        service.registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    fun close() {
        if (closed) return
        closed = true
        service.unregisterReceiver(screenOff)
        windowManager.removeViewImmediate(root)
        onClosed()
    }

    private fun onStroke(box: Box?) {
        selection = box
        message.setText(R.string.hint)
        showActions()
    }

    private fun onTap(x: Int, y: Int): Box? {
        val hit = finder.pick(images, x, y)
        TestReport.add(
            service,
            if (hit == null) "tap: none"
            else "tap: ${hit.confidence} ${hit.className.substringAfterLast('.')} " +
                "${hit.box.width}x${hit.box.height}",
        )
        selection = hit?.box
        message.setText(if (hit == null) R.string.not_found else R.string.hint)
        showActions()
        return hit?.box
    }

    private fun showActions() {
        actions.removeAllViews()
        if (selection != null) {
            addAction(R.string.copy_image) { withCrop("copy image") { copyImage(it) } }
            addAction(R.string.copy_text) { readText() }
            addAction(R.string.share) { withCrop("share") { share(it) } }
        }
        addAction(R.string.close) { close() }
    }

    private fun addAction(label: Int, action: () -> Unit) {
        val button = Button(context).apply {
            setText(label)
            maxLines = 2
            setOnClickListener { action() }
        }
        actions.addView(button, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    }

    private fun crop(box: Box) = Bitmap.createBitmap(screen, box.left, box.top, box.width, box.height)

    /** Writes the crop in the background, then runs [use] on the main thread. */
    private fun withCrop(label: String, use: (android.net.Uri) -> Unit) {
        val box = selection ?: return
        runInBackground({
            val start = SystemClock.elapsedRealtime()
            val uri = CropCache.store(service, crop(box))
            TestReport.add(
                service,
                "$label ${box.width}x${box.height}: ${SystemClock.elapsedRealtime() - start}ms",
            )
            uri
        }) { uri ->
            use(uri)
            close()
        }
    }

    private fun copyImage(uri: android.net.Uri) {
        setClip(ClipData.newUri(service.contentResolver, "Cuplik", uri))
    }

    private fun share(uri: android.net.Uri) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        service.startActivity(
            Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun readText() {
        val box = selection ?: return
        message.setText(R.string.reading)
        actions.removeAllViews()
        addAction(R.string.close) { close() }
        runInBackground({
            val result = OcrEngine.read(service, crop(box))
            TestReport.add(
                service,
                "ocr ${box.width}x${box.height}: init ${result.initMillis}ms, " +
                    "read ${result.readMillis}ms, ${result.text.length} chars, " +
                    "confidence ${result.confidence}",
            )
            result
        }, ::showText)
    }

    private fun showText(result: OcrResult) {
        val editor = EditText(context).apply {
            setText(result.text)
            setTextColor(Color.WHITE)
            maxLines = 8
        }
        message.text = "${result.initMillis + result.readMillis} ms"
        panel.addView(editor, 1, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        actions.removeAllViews()
        addAction(R.string.copy) {
            setClip(ClipData.newPlainText("Cuplik", editor.text.toString()))
            close()
        }
        addAction(R.string.close) { close() }
    }

    private fun setClip(clip: ClipData) {
        service.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        // Android 13+ shows its own clipboard confirmation.
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(service, R.string.copied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun <T> runInBackground(work: () -> T, done: (T) -> Unit) {
        root.findViewWithTag<View>(SelectionView.TAG)?.isEnabled = false
        for (i in 0 until actions.childCount - 1) actions.getChildAt(i).isEnabled = false
        worker.execute {
            val result = runCatching(work)
            main.post {
                if (closed) return@post
                result.mapCatching(done).onFailure {
                    TestReport.add(service, "FAILED ${it.javaClass.simpleName} ${it.message}")
                    Toast.makeText(
                        service, service.getString(R.string.failed, it.message), Toast.LENGTH_LONG
                    ).show()
                    close()
                }
            }
        }
    }

    private fun dp(value: Int) = (value * density).toInt()
}
