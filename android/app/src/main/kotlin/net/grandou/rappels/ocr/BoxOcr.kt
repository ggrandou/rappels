package net.grandou.rappels.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.Closeable
import java.io.File

/**
 * Reads the text of a picture with Tesseract (offline). One instance is kept while the camera is open, so the
 * engine is only started once. Not thread-safe.
 */
class BoxOcr(context: Context) : Closeable {
    private val appContext = context.applicationContext
    private var engine: TessBaseAPI? = null

    private fun engine(): TessBaseAPI = engine ?: TessBaseAPI().also { tess ->
        val dataDir = installLanguageData(appContext)
        if (!tess.init(dataDir.path, LANGUAGE)) {
            tess.recycle()
            error("Tesseract init failed")
        }
        tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
        engine = tess
    }

    /** The usable words of [picture], in reading order and in its pixels. */
    fun read(picture: Bitmap): List<OcrWord> = BoxText.usableWords(recognize(picture))

    private fun recognize(picture: Bitmap): List<OcrWord> {
        val tess = engine()
        val gray = grayscale(picture) // in colour, Tesseract's page analysis often misses large dark titles
        try {
            tess.setImage(gray)
            tess.utF8Text // runs the recognition; the iterator below reads its result
            val it = tess.resultIterator ?: return emptyList()
            val level = TessBaseAPI.PageIteratorLevel.RIL_WORD
            val words = mutableListOf<OcrWord>()
            it.begin()
            do {
                val text = it.getUTF8Text(level) ?: continue
                val box = it.getBoundingRect(level)
                words += OcrWord(text, box.left, box.top, box.right, box.bottom, it.confidence(level))
            } while (it.next(level))
            it.delete()
            return words
        } finally {
            tess.clear()
            gray.recycle()
        }
    }

    override fun close() {
        engine?.recycle()
        engine = null
    }

    /** Tesseract reads its data from a real directory: copy `assets/tessdata` there once (per app version). */
    private fun installLanguageData(context: Context): File {
        val root = File(context.filesDir, "ocr")
        val file = File(root, "tessdata/$LANGUAGE.traineddata")
        val size = context.assets.openFd("tessdata/$LANGUAGE.traineddata").use { it.length }
        if (!file.exists() || file.length() != size) {
            file.parentFile!!.mkdirs()
            context.assets.open("tessdata/$LANGUAGE.traineddata").use { input -> file.outputStream().use { input.copyTo(it) } }
        }
        return root
    }

    private fun grayscale(source: Bitmap): Bitmap {
        val gray = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
        Canvas(gray).drawBitmap(source, 0f, 0f, paint)
        return gray
    }

    private companion object {
        const val LANGUAGE = "fra"
    }
}
