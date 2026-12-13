package net.grandou.rappels.recognize

/** A barcode or QR code read on an item. No database is connected yet: only its value is kept. */
data class ScannedCode(val value: String, val twoDimensional: Boolean)

/**
 * Linear barcodes carry little redundancy: ZXing now and then reads one in a busy scene (keyboard, text). One is
 * only believed when the same value is read twice within a few pictures. QR and Datamatrix, which correct their
 * own errors, are believed at once. UPC-E is not read at all: it was the easiest to see where there is none.
 */
class CodeConfirmation(private val within: Int = 5) {
    private val lastSeen = HashMap<String, Int>()
    private var pictures = 0

    /** To call once per picture, with what was read on it; returns it once it can be believed. */
    @Synchronized
    fun confirm(read: ScannedCode?): ScannedCode? {
        pictures++
        if (read == null || read.twoDimensional) return read
        val before = lastSeen.put(read.value, pictures)
        return read.takeIf { before != null && pictures - before <= within }
    }

    /**
     * For a photo, which will not be followed by others: a barcode read on it that nothing confirms is also believed
     * if reading it [again], differently, gives the same.
     */
    fun confirmStill(read: ScannedCode?, again: () -> ScannedCode?): ScannedCode? =
        confirm(read) ?: read?.takeIf { again() == it }
}

/** A grey-level image without row padding: [bytes] holds exactly [width] x [height] values. */
class GrayImage(val bytes: ByteArray, val width: Int, val height: Int) {
    /** Quarter turn clockwise. */
    fun rotated(): GrayImage {
        val out = ByteArray(bytes.size)
        for (y in 0 until height) for (x in 0 until width) out[x * height + (height - 1 - y)] = bytes[y * width + x]
        return GrayImage(out, height, width)
    }

    companion object {
        /** Packs a camera plane whose rows are padded to [rowStride] bytes. */
        fun of(plane: ByteArray, rowStride: Int, width: Int, height: Int): GrayImage {
            if (rowStride == width) return GrayImage(plane.copyOf(width * height), width, height)
            val packed = ByteArray(width * height)
            for (y in 0 until height) System.arraycopy(plane, y * rowStride, packed, y * width, width)
            return GrayImage(packed, width, height)
        }
    }
}

/** What a code says, whatever engine read it. */
object ProductCode {
    private const val MAX_LENGTH = 500

    /** The product number of a GS1 code (drug boxes: GTIN, then expiry and lot), otherwise the text as it is. */
    fun value(text: String): String? {
        val clean = text.removePrefix("]d2").removePrefix("]C1").trim { it <= ' ' }
        val gs1 = Regex("^(?:\\(01\\)|01)(\\d{14})(?=$|\\D|1[0-7]|21)").find(clean)
        val value = gs1?.groupValues?.get(1)?.removePrefix("0") ?: clean
        return value.take(MAX_LENGTH).ifEmpty { null }
    }
}
