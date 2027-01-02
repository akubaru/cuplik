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
import android.graphics.Insets
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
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
    private val finder: ImageNodeFinder?,
    private val images: List<ImageCandidate>,
    private val onClosed: () -> Unit,
) : SelectionView.Listener {
    private val context =
        ContextThemeWrapper(service, android.R.style.Theme_DeviceDefault_DayNight)
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val density = service.resources.displayMetrics.density
    private val defaultHint = if (finder == null) R.string.hint else R.string.hint_tap
    private var selection: Box? = null
    private var safe = Insets.NONE
    private var closed = false
    private var editorPanel: LinearLayout? = null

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

    private val selectionView = SelectionView(context, screen, images, this)

    // Not clickable, so strokes can start underneath the hint.
    private val hint = TextView(context).apply {
        setTextColor(Color.WHITE)
        setText(defaultHint)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = pill()
    }
    private val closeButton = barButton(R.string.close_symbol) { close() }.apply {
        contentDescription = service.getString(R.string.close)
        background = pill()
    }
    private val bar = LinearLayout(context).apply {
        background = pill()
        isClickable = true
        visibility = View.INVISIBLE
    }

    fun show() {
        root.addView(selectionView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(
            hint,
            FrameLayout.LayoutParams(
                WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ),
        )
        root.addView(
            closeButton, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END)
        )
        root.addView(bar, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        showActions()
        bar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placeBar() }

        root.setOnApplyWindowInsetsListener { _, insets ->
            safe = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
            hint.translationY = (safe.top + dp(12)).toFloat()
            closeButton.translationY = (safe.top + dp(8)).toFloat()
            closeButton.translationX = -(safe.right + dp(8)).toFloat()
            editorPanel?.setPadding(dp(8), dp(8), dp(8), dp(8) + maxOf(safe.bottom, keyboard))
            placeBar()
            insets
        }
        val params = WindowManager.LayoutParams(
            MATCH_PARENT, MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE,
        ).apply {
            title = service.getString(R.string.app_name)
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

    override fun onTouchStart() {
        bar.visibility = View.INVISIBLE
        hint.visibility = View.INVISIBLE
        closeButton.visibility = View.INVISIBLE
    }

    override fun onSelected(box: Box?) {
        selection = box
        closeButton.visibility = if (box == null) View.VISIBLE else View.INVISIBLE
        hint.visibility = if (box == null) View.VISIBLE else View.INVISIBLE
        bar.visibility = if (box == null) View.INVISIBLE else View.VISIBLE
        placeBar()
    }

    override fun onTap(x: Int, y: Int): Box? {
        if (finder == null) return null
        val hit = finder.pick(images, x, y)
        TestReport.add(
            service,
            if (hit == null) "tap: none"
            else "tap: ${hit.confidence} ${hit.className.substringAfterLast('.')} " +
                "${hit.box.width}x${hit.box.height}",
        )
        hint.setText(if (hit == null) R.string.not_found else defaultHint)
        return hit?.box
    }

    private fun showActions() {
        bar.addView(barButton(R.string.copy_image) { withCrop("copy image", ::copyImage) })
        if (BuildConfig.PROTOTYPE) bar.addView(barButton(R.string.copy_text, ::readText))
        bar.addView(barButton(R.string.share) { withCrop("share", ::share) })
        bar.addView(
            barButton(R.string.close_symbol) { close() }
                .apply { contentDescription = service.getString(R.string.close) }
        )
    }

    private fun placeBar() {
        val box = selection ?: return
        if (bar.width == 0 || root.width == 0) return
        val gap = dp(14)
        val centered = (box.left + box.right) / 2 - bar.width / 2
        val minX = safe.left + dp(8)
        val maxX = root.width - safe.right - dp(8) - bar.width
        bar.translationX = centered.coerceIn(minX, maxOf(minX, maxX)).toFloat()
        bar.translationY = BarPlacement.top(
            box, bar.height, gap, safe.top, root.height - safe.bottom
        ).toFloat()
    }

    private fun barButton(label: Int, action: () -> Unit) = TextView(context).apply {
        setText(label)
        setTextColor(Color.WHITE)
        textSize = 15f
        gravity = Gravity.CENTER
        minHeight = dp(48)
        minWidth = dp(48)
        setPadding(dp(14), 0, dp(14), 0)
        val ripple = TypedValue()
        context.theme.resolveAttribute(
            android.R.attr.selectableItemBackgroundBorderless, ripple, true
        )
        setBackgroundResource(ripple.resourceId)
        accessibilityDelegate = ButtonRole
        setOnClickListener { action() }
    }

    private object ButtonRole : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(
            host: View, info: android.view.accessibility.AccessibilityNodeInfo,
        ) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = "android.widget.Button"
        }
    }

    private fun pill() = GradientDrawable().apply {
        setColor(0xF0202124.toInt())
        cornerRadius = 24 * density
    }

    private fun crop(box: Box) = Bitmap.createBitmap(screen, box.left, box.top, box.width, box.height)

    /** Writes the crop in the background, then runs [use] on the main thread. */
    private fun withCrop(label: String, use: (Uri) -> Unit) {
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

    private fun copyImage(uri: Uri) {
        setClip(ClipData.newUri(service.contentResolver, "Cuplik", uri))
    }

    private fun share(uri: Uri) {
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

    // Prototype only until beta 3.
    private fun readText() {
        val box = selection ?: return
        hint.setText(R.string.reading)
        hint.visibility = View.VISIBLE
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
        hint.visibility = View.INVISIBLE
        bar.visibility = View.INVISIBLE
        val editor = EditText(context).apply {
            setText(result.text)
            setTextColor(Color.WHITE)
            maxLines = 8
        }
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xF0202124.toInt())
            isClickable = true
            addView(editor, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(barButton(R.string.copy) {
                setClip(ClipData.newPlainText("Cuplik", editor.text.toString()))
                close()
            })
            addView(barButton(R.string.close) { close() })
        }
        editorPanel = panel
        root.addView(panel, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        root.requestApplyInsets()
    }

    private fun setClip(clip: ClipData) {
        service.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        // Android 13+ shows its own clipboard confirmation.
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(service, R.string.copied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun <T> runInBackground(work: () -> T, done: (T) -> Unit) {
        selectionView.isEnabled = false
        for (i in 0 until bar.childCount - 1) bar.getChildAt(i).isEnabled = false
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
