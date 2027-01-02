package io.github.akubaru.cuplik

import android.content.Context
import android.os.Build

/** Prototype-only log of timings. Never add screen text or images here. */
object TestReport {
    private const val MAX_CHARS = 20_000

    private fun prefs(context: Context) =
        context.getSharedPreferences("report", Context.MODE_PRIVATE)

    @Synchronized
    fun add(context: Context, line: String) {
        if (!BuildConfig.PROTOTYPE) return
        val text = (prefs(context).getString("text", "") + line + "\n").takeLast(MAX_CHARS)
        prefs(context).edit().putString("text", text).apply()
    }

    fun clear(context: Context) = prefs(context).edit().clear().apply()

    fun read(context: Context) =
        "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} " +
            "(API ${Build.VERSION.SDK_INT})\n" + prefs(context).getString("text", "")
}
