package io.github.akubaru.cuplik

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

class OcrResult(val text: String, val initMillis: Long, val readMillis: Long, val confidence: Int)

/** Offline text recognition. Blocking: call from a background thread. */
object OcrEngine {
    private val languages = listOf("ind", "eng")

    fun read(context: Context, image: Bitmap): OcrResult {
        val start = SystemClock.elapsedRealtime()
        val root = prepareData(context)
        val api = TessBaseAPI()
        try {
            check(api.init(root.absolutePath, languages.joinToString("+"))) { "OCR init" }
            api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            val ready = SystemClock.elapsedRealtime()
            api.setImage(image)
            val text = api.utF8Text.orEmpty().trim()
            val done = SystemClock.elapsedRealtime()
            return OcrResult(text, ready - start, done - ready, api.meanConfidence())
        } finally {
            api.recycle()
        }
    }

    private fun prepareData(context: Context): File {
        val root = File(context.filesDir, "ocr")
        val data = File(root, "tessdata").apply { mkdirs() }
        for (language in languages) {
            val target = File(data, "$language.traineddata")
            if (target.exists()) continue
            val partial = File(data, "$language.part")
            context.assets.open("tessdata/$language.traineddata").use { input ->
                partial.outputStream().use { input.copyTo(it) }
            }
            check(partial.renameTo(target)) { "OCR data" }
        }
        return root
    }
}
