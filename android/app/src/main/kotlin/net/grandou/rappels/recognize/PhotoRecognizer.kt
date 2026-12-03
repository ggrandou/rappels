package net.grandou.rappels.recognize

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import java.io.Closeable
import net.grandou.rappels.BuildConfig
import net.grandou.rappels.ocr.BoxGuess
import net.grandou.rappels.ocr.BoxOcr
import net.grandou.rappels.ocr.OcrWord

/**
 * The two slow readers (image recognition and OCR). A reader that fails is logged and finds nothing: the photo
 * stays usable. Everything, [close] included, must run on the same thread.
 */
class PhotoRecognizer(context: Context) : Closeable {
    private val appContext = context.applicationContext
    private val ocr = BoxOcr(appContext)
    private var model: VisionModel? = null

    fun icons(picture: Bitmap): List<IconGuess> = attempt("vision") {
        (model ?: VisionModel(appContext).also { model = it }).recognize(picture)
    } ?: emptyList()

    fun words(picture: Bitmap): List<OcrWord> = attempt("ocr") { ocr.read(picture) } ?: emptyList()

    private fun <T> attempt(what: String, block: () -> T): T? = try {
        val started = System.currentTimeMillis()
        block().also { if (BuildConfig.DEBUG) Log.d(TAG, "$what ${System.currentTimeMillis() - started} ms: $it") }
    } catch (e: Throwable) { // a missing native library or too little memory must not close the app
        Log.e(TAG, "$what failed", e)
        null
    }

    override fun close() {
        ocr.close()
        model?.close()
        model = null
    }

    companion object {
        const val TAG = "Recognize"

        fun recognition(code: ScannedCode?, icons: List<IconGuess>, words: List<OcrWord>) =
            Recognition(code, icons, BoxGuess.name(words), BoxGuess.quantity(words))
    }
}
