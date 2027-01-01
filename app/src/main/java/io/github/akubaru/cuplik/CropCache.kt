package io.github.akubaru.cuplik

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Keeps only the latest crop, in private cache. Timed cleanup arrives in beta 1. */
object CropCache {
    private fun dir(context: Context) = File(context.cacheDir, "crops")

    fun clear(context: Context) {
        dir(context).deleteRecursively()
    }

    fun store(context: Context, crop: Bitmap): Uri {
        clear(context)
        val folder = dir(context).apply { mkdirs() }
        // A fresh name per crop keeps apps from showing a cached older image.
        val file = File(folder, "cuplik-${System.currentTimeMillis()}.png")
        file.outputStream().use { out ->
            check(crop.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG" }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }
}
