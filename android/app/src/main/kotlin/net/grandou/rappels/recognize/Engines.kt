package net.grandou.rappels.recognize

import android.graphics.Bitmap
import java.io.Closeable
import net.grandou.rappels.BuildConfig
import net.grandou.rappels.ocr.OcrWord

/**
 * The three recognition engines. Each is optional, at build time (`-Prappels.<key>=false` leaves its code,
 * libraries and data out) and at run time ("Plus" > "Avancé"). All are built and on by default. [key] is stored
 * in the settings: never rename one.
 */
enum class Engine(val key: String, val label: String, val detail: String, val built: Boolean) {
    BARCODE("barcode", "Codes-barres et QR codes", "Lit le code d'une boîte", BuildConfig.ENGINE_BARCODE),
    VISION("vision", "Reconnaissance d'image (IA)", "Propose une icône d'après l'objet", BuildConfig.ENGINE_VISION),
    OCR("ocr", "Lecture du texte (OCR)", "Propose le nom et la quantité par lot", BuildConfig.ENGINE_OCR);

    companion object {
        /** What can run: built in this app and not turned off by the user. */
        fun active(disabled: Set<String>, built: Set<Engine> = entries.filter { it.built }.toSet()): Set<Engine> =
            built.filterNot { it.key in disabled }.toSet()
    }
}

/** Not thread-safe, as the other engines. */
interface CodeEngine {
    fun read(image: GrayImage): ScannedCode?
}

interface VisionEngine : Closeable {
    fun recognize(picture: Bitmap): List<IconGuess>
}

interface TextEngine : Closeable {
    /** The usable words of [picture], in reading order and in its pixels. */
    fun read(picture: Bitmap): List<OcrWord>
}
