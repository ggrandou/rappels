package net.grandou.rappels.recognize

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import net.grandou.rappels.BuildConfig

/** The barcode engine of this build (ZXing). */
fun newCodeEngine(): CodeEngine? = BarcodeReader()

fun codeEngineVersion(): String? = "ZXing ${BuildConfig.ZXING_VERSION}"

/**
 * Reads product barcodes, QR codes and Datamatrix. ZXing cannot rotate camera planes, so the image is also
 * tried a quarter turn away, for linear barcodes held the other way. Not thread-safe.
 */
private class BarcodeReader : CodeEngine {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A,
                    BarcodeFormat.CODE_128, BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX,
                ),
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.ALSO_INVERTED to true,
            ),
        )
    }

    override fun read(image: GrayImage): ScannedCode? = readUpright(image) ?: readUpright(image.rotated())

    private fun readUpright(image: GrayImage): ScannedCode? = try {
        val source = PlanarYUVLuminanceSource(image.bytes, image.width, image.height, 0, 0, image.width, image.height, false)
        val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
        val twoD = result.barcodeFormat == BarcodeFormat.QR_CODE || result.barcodeFormat == BarcodeFormat.DATA_MATRIX
        ProductCode.value(result.text)?.let { ScannedCode(it, twoD) }
    } catch (e: ReaderException) {
        null
    } finally {
        reader.reset()
    }
}
