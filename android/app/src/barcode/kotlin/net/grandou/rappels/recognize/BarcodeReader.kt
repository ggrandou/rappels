package net.grandou.rappels.recognize

import com.google.zxing.BarcodeFormat
import com.google.zxing.Binarizer
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import net.grandou.rappels.BuildConfig

/** The barcode engine of this build (ZXing). */
fun newCodeEngine(): CodeEngine? = BarcodeReader()

fun codeEngineVersion(): String? = "ZXing ${BuildConfig.ZXING_VERSION}"

/**
 * Reads product barcodes, QR codes and Datamatrix. ZXing cannot rotate camera planes, so the image is also
 * tried a quarter turn away, for linear barcodes held the other way. 2D codes get a second chance with a single
 * threshold for the whole picture, in the four orientations: the local threshold misses Datamatrix printed as
 * separate dots, as on drug boxes, and such a code was only found one way up. Not thread-safe.
 */
private class BarcodeReader : CodeEngine {
    private val all = reader(
        BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A,
        BarcodeFormat.CODE_128, BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX,
    )
    private val twoDimensional = reader(BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX)

    private fun reader(vararg formats: BarcodeFormat) = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to formats.toList(),
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.ALSO_INVERTED to true,
            ),
        )
    }

    override fun read(image: GrayImage): ScannedCode? {
        decode(all, image, ::HybridBinarizer)?.let { return it }
        var turned = image.rotated()
        decode(all, turned, ::HybridBinarizer)?.let { return it }
        decode(twoDimensional, image, ::GlobalHistogramBinarizer)?.let { return it }
        repeat(3) { quarter ->
            if (quarter > 0) turned = turned.rotated()
            decode(twoDimensional, turned, ::GlobalHistogramBinarizer)?.let { return it }
        }
        return null
    }

    private fun decode(reader: MultiFormatReader, image: GrayImage, binarizer: (LuminanceSource) -> Binarizer): ScannedCode? = try {
        val source = PlanarYUVLuminanceSource(image.bytes, image.width, image.height, 0, 0, image.width, image.height, false)
        val result = reader.decodeWithState(BinaryBitmap(binarizer(source)))
        val twoD = result.barcodeFormat == BarcodeFormat.QR_CODE || result.barcodeFormat == BarcodeFormat.DATA_MATRIX
        ProductCode.value(result.text)?.let { ScannedCode(it, twoD) }
    } catch (e: ReaderException) {
        null
    } finally {
        reader.reset()
    }
}
