package io.github.akubaru.cuplik

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.security.advancedprotection.AdvancedProtectionManager
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Walks the user through the two setup steps. */
class SetupActivity : Activity() {
    private lateinit var serviceOn: View
    private lateinit var serviceOff: List<View>
    private lateinit var blocked: View
    private lateinit var onDemandOn: View
    private lateinit var onDemandOff: List<View>
    private var report: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        with(column) {
            addText(R.string.intro)

            addTitle(R.string.step_service)
            addText(R.string.step_service_body)
            serviceOn = addText(R.string.done).apply {
                setTextColor(getColor(R.color.success))
                typeface = Typeface.DEFAULT_BOLD
            }
            blocked = addText(R.string.advanced_protection)
            serviceOff = listOf(
                addButton(R.string.open_accessibility) {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                addText(R.string.greyed),
                addButton(R.string.open_app_info) {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null),
                        )
                    )
                },
            )

            addTitle(R.string.bank_title)
            onDemandOn = addText(R.string.bank_on).apply {
                setTextColor(getColor(R.color.success))
                typeface = Typeface.DEFAULT_BOLD
            }
            onDemandOff = listOf(
                addText(R.string.bank_body),
                addText(OnDemandService.grantCommand(context)).apply {
                    typeface = Typeface.MONOSPACE
                    textSize = 13f
                    setTextIsSelectable(true)
                },
                addButton(R.string.copy_command) {
                    copy(OnDemandService.grantCommand(this@SetupActivity))
                },
            )

            addTitle(R.string.step_tile)
            addText(R.string.step_tile_body)
            if (Build.VERSION.SDK_INT >= 33) addButton(R.string.add_tile, ::requestTile)

            if (BuildConfig.PROTOTYPE) addReport()
        }

        val scroll = ScrollView(this).apply { addView(column) }
        scroll.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            view.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom)
            insets
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val onDemand = OnDemandService.isAvailable(this)
        if (onDemand) CuplikAccessibilityService.instance?.turnOffIfOnDemand()
        onDemandOn.show(onDemand)
        onDemandOff.forEach { it.show(!onDemand) }
        val on = onDemand || isServiceEnabled()
        serviceOn.show(on)
        serviceOff.forEach { it.show(!on) }
        blocked.show(isAdvancedProtectionOn())
        report?.text = TestReport.read(this)
    }

    private fun isServiceEnabled() = getSystemService(AccessibilityManager::class.java)
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { it.resolveInfo.serviceInfo.packageName == packageName }

    private fun isAdvancedProtectionOn() = Build.VERSION.SDK_INT >= 36 &&
        getSystemService(AdvancedProtectionManager::class.java)
            ?.isAdvancedProtectionEnabled == true

    private fun requestTile() {
        if (Build.VERSION.SDK_INT < 33) return
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, CaptureTileService::class.java),
            getString(R.string.app_name),
            Icon.createWithResource(this, R.drawable.ic_tile),
            mainExecutor,
        ) { }
    }

    private fun LinearLayout.addReport() {
        addText(R.string.report_note)
        addButton(R.string.copy_report) {
            copy(TestReport.read(this@SetupActivity))
        }
        addButton(R.string.clear_report) {
            TestReport.clear(this@SetupActivity)
            refresh()
        }
        report = TextView(context).apply {
            textSize = 12f
            setTextIsSelectable(true)
        }.also(::addView)
    }

    private fun copy(text: String) = getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("Cuplik", text))

    private fun View.show(visible: Boolean) {
        visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun LinearLayout.addTitle(label: Int) = addText(label).apply {
        textSize = 20f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, paddingBottom * 2, 0, paddingBottom)
    }

    private fun LinearLayout.addText(label: Int) = addText(getString(label))

    private fun LinearLayout.addText(label: String) = TextView(context).apply {
        text = label
        textSize = 16f
        setPadding(0, 0, 0, (10 * resources.displayMetrics.density).toInt())
    }.also(::addView)

    private fun LinearLayout.addButton(label: Int, action: () -> Unit) = Button(context).apply {
        setText(label)
        isAllCaps = false
        setOnClickListener { action() }
    }.also { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
}
