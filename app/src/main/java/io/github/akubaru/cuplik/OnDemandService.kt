package io.github.akubaru.cuplik

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast

/** Edits the system's colon-separated list of accessibility services, leaving others alone. */
object ServiceList {
    fun add(current: String?, packageName: String, className: String): String =
        (without(current, packageName, className) + "$packageName/$className").joinToString(":")

    fun remove(current: String?, packageName: String, className: String): String =
        without(current, packageName, className).joinToString(":")

    private fun without(current: String?, packageName: String, className: String): List<String> {
        // Android writes either the full class name or the short ".Name" form.
        val names = setOf(
            "$packageName/$className",
            "$packageName/${className.removePrefix(packageName)}",
        )
        return current.orEmpty().split(':').filter { it.isNotBlank() && it !in names }
    }
}

/**
 * Keeps the accessibility service off except during a capture, so apps that refuse to run next
 * to one (many banking apps) keep working. Needs a permission that only adb can grant.
 * Main thread only.
 */
object OnDemandService {
    private const val CONNECT_TIMEOUT_MILLIS = 5000L
    private val main = Handler(Looper.getMainLooper())
    private var requestedAt = 0L

    val isPending get() = requestedAt != 0L

    fun isAvailable(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    /** Turns the service on. It starts the capture itself once connected. */
    fun start(context: Context) {
        if (isPending) return
        val app = context.applicationContext
        requestedAt = SystemClock.elapsedRealtime()
        edit(app) { ServiceList.add(it, app.packageName, CLASS_NAME) }
        Settings.Secure.putInt(app.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        main.postDelayed({
            requestedAt = 0L
            edit(app) { ServiceList.remove(it, app.packageName, CLASS_NAME) }
            TestReport.add(app, "FAILED service did not start")
            Toast.makeText(app, R.string.service_timeout, Toast.LENGTH_LONG).show()
        }, CONNECT_TIMEOUT_MILLIS)
    }

    /** Ends the wait. Returns how long the service took to connect. */
    fun finishStart(): Long {
        main.removeCallbacksAndMessages(null)
        return (SystemClock.elapsedRealtime() - requestedAt).also { requestedAt = 0L }
    }

    private fun edit(context: Context, change: (String?) -> String) {
        val resolver = context.contentResolver
        val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        Settings.Secure.putString(resolver, key, change(Settings.Secure.getString(resolver, key)))
    }

    private val CLASS_NAME: String = CuplikAccessibilityService::class.java.name

    fun grantCommand(context: Context) =
        "adb shell pm grant ${context.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}"
}
