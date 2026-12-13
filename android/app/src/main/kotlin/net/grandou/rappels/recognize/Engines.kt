package net.grandou.rappels.recognize

import android.graphics.Bitmap
import java.io.Closeable
import net.grandou.rappels.BuildConfig
import net.grandou.rappels.ocr.OcrWord

/**
 * The recognition engines. Each is optional, at build time (`-Prappels.<key>=false` leaves its code,
 * libraries and data out) and at run time ("Plus" > "Avancé"). All are built and on by default. [key] is stored
 * in the settings: never rename one. The drug database stands alone: it is asked with a code, read words or typed text.
 */
enum class Engine(val key: String, val label: String, val detail: String, val built: Boolean) {
    BARCODE("barcode", "Codes-barres et QR codes", "Lit le code d'une boîte", BuildConfig.ENGINE_BARCODE),
    DRUGS("bdpm", "Base des médicaments (BDPM)", "Retrouve le médicament d'après le code, le texte lu ou le nom saisi", BuildConfig.ENGINE_BDPM),
    VISION("vision", "Reconnaissance d'image (IA)", "Propose une icône d'après l'objet", BuildConfig.ENGINE_VISION),
    OCR("ocr", "Lecture du texte (OCR)", "Propose le nom et la quantité par lot", BuildConfig.ENGINE_OCR),
    LISTS("lists", "Listes de rappels", "Propose des rappels d'après l'objet ou son nom", BuildConfig.ENGINE_LISTS);

    companion object {
        /** What can run: built in this app and not turned off by the user. */
        fun active(disabled: Set<String>, built: Set<Engine> = entries.filter { it.built }.toSet()): Set<Engine> =
            built.filterNot { it.key in disabled }.toSet()

        /** The engines that read the camera: without any, adding from a photo is not offered. */
        fun readingPictures(engines: Set<Engine>): Set<Engine> = engines - DRUGS - LISTS
    }
}

/** Not thread-safe, as the other engines. */
interface CodeEngine {
    fun read(image: GrayImage): CodeRead?
}

interface VisionEngine : Closeable {
    fun recognize(picture: Bitmap): List<IconGuess>
}

interface TextEngine : Closeable {
    /** The usable words of [picture], in reading order and in its pixels. */
    fun read(picture: Bitmap): List<OcrWord>
}
