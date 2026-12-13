package net.grandou.rappels.recognize

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import java.io.Closeable
import net.grandou.rappels.BuildConfig
import net.grandou.rappels.ocr.BoxGuess
import net.grandou.rappels.ocr.OcrWord

/**
 * The two slow readers (image recognition and text), those of [engines] only. A reader that is off, absent or
 * failing finds nothing: the photo stays usable. Everything, [close] included, must run on the same thread.
 */
class PhotoRecognizer(context: Context, private val engines: Set<Engine>) : Closeable {
    private val appContext = context.applicationContext
    private var vision: VisionEngine? = null
    private var text: TextEngine? = null

    fun icons(picture: Bitmap): List<IconGuess> = if (Engine.VISION !in engines) emptyList() else attempt("vision") {
        (vision ?: newVisionEngine(appContext).also { vision = it })?.recognize(picture)
    } ?: emptyList()

    fun words(picture: Bitmap): List<OcrWord> = if (Engine.OCR !in engines) emptyList() else attempt("ocr") {
        (text ?: newTextEngine(appContext).also { text = it })?.read(picture)
    } ?: emptyList()

    private fun <T> attempt(what: String, block: () -> T): T? = try {
        val started = System.currentTimeMillis()
        block().also { if (BuildConfig.DEBUG) Log.d(TAG, "$what ${System.currentTimeMillis() - started} ms: $it") }
    } catch (e: Throwable) { // a missing native library or too little memory must not close the app
        Log.e(TAG, "$what failed", e)
        null
    }

    override fun close() {
        text?.close()
        vision?.close()
        text = null
        vision = null
    }

    companion object {
        const val TAG = "Recognize"

        fun recognition(code: ScannedCode?, icons: List<IconGuess>, words: List<OcrWord>, product: Product? = null) =
            Recognition(code, icons, BoxGuess.name(words), BoxGuess.quantity(words), product)
    }
}
