package net.grandou.rappels.recognize

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer

/** A barcode or QR code read on an item. No database is connected yet: only its value is kept. */
data class ScannedCode(val value: String, val twoDimensional: Boolean)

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

/**
 * Reads product barcodes, QR codes and Datamatrix. ZXing cannot rotate camera planes, so the image is also
 * tried a quarter turn away, for linear barcodes held the other way. Not thread-safe.
 */
class BarcodeReader {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
                    BarcodeFormat.CODE_128, BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX,
                ),
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.ALSO_INVERTED to true,
            ),
        )
    }

    fun read(image: GrayImage): ScannedCode? = readUpright(image) ?: readUpright(image.rotated())

    private fun readUpright(image: GrayImage): ScannedCode? = try {
        val source = PlanarYUVLuminanceSource(image.bytes, image.width, image.height, 0, 0, image.width, image.height, false)
        val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
        val twoD = result.barcodeFormat == BarcodeFormat.QR_CODE || result.barcodeFormat == BarcodeFormat.DATA_MATRIX
        codeValue(result.text)?.let { ScannedCode(it, twoD) }
    } catch (e: ReaderException) {
        null
    } finally {
        reader.reset()
    }

    companion object {
        private const val MAX_LENGTH = 500

        /** The product number of a GS1 code (drug boxes: GTIN, then expiry and lot), otherwise the text as it is. */
        fun codeValue(text: String): String? {
            val clean = text.removePrefix("]d2").removePrefix("]C1").trim { it <= ' ' }
            val gs1 = Regex("^(?:\\(01\\)|01)(\\d{14})(?=$|\\D|1[0-7]|21)").find(clean)
            val value = gs1?.groupValues?.get(1)?.removePrefix("0") ?: clean
            return value.take(MAX_LENGTH).ifEmpty { null }
        }
    }
}
