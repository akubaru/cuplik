package io.github.akubaru.cuplik

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class SetupActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var report: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = TextView(this).apply { textSize = 16f }
        report = TextView(this).apply {
            textSize = 12f
            setTextIsSelectable(true)
        }
        column.addView(status)
        column.addButton(R.string.open_accessibility) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        column.addButton(R.string.open_app_info) {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null),
                )
            )
        }
        column.addView(TextView(this).apply { setText(R.string.report_note) })
        column.addButton(R.string.copy_report) {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Cuplik", TestReport.read(this)))
        }
        column.addButton(R.string.clear_report) {
            TestReport.clear(this)
            refresh()
        }
        column.addView(report)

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
        status.setText(
            if (CuplikAccessibilityService.instance != null) R.string.status_on
            else R.string.status_off
        )
        report.text = TestReport.read(this)
    }

    private fun LinearLayout.addButton(label: Int, action: () -> Unit) = addView(
        Button(this@SetupActivity).apply {
            setText(label)
            setOnClickListener { action() }
        }
    )
}
