package io.github.akubaru.cuplik

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.FileProvider
import java.io.File

/** Keeps only the latest crop, in private cache, for about an hour. */
object CropCache {
    private const val LIFETIME_MILLIS = 60 * 60 * 1000L

    private fun dir(context: Context) = File(context.cacheDir, "crops")

    fun clear(context: Context) {
        dir(context).deleteRecursively()
    }

    /** Covers alarms lost to a reboot. */
    fun clearExpired(context: Context) {
        val oldest = System.currentTimeMillis() - LIFETIME_MILLIS
        if (dir(context).listFiles().orEmpty().any { it.lastModified() < oldest }) clear(context)
    }

    fun store(context: Context, crop: Bitmap): Uri {
        clear(context)
        // Replaces the alarm of the previous crop, so a new crop gets its full hour.
        scheduleExpiry(context)
        val folder = dir(context).apply { mkdirs() }
        // A fresh name per crop keeps apps from showing a cached older image.
        val file = File(folder, "cuplik-${System.currentTimeMillis()}.png")
        file.outputStream().use { out ->
            check(crop.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG" }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    private fun scheduleExpiry(context: Context) {
        val expire = PendingIntent.getBroadcast(
            context, 0, Intent(context, CropExpiryReceiver::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + LIFETIME_MILLIS,
            expire,
        )
    }
}

class CropExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = CropCache.clear(context)
}
