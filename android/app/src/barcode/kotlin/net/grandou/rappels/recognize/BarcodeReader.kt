package net.grandou.rappels.recognize

import com.google.zxing.BarcodeFormat
import com.google.zxing.Binarizer
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.ResultPoint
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

    override fun read(image: GrayImage): CodeRead? {
        decode(all, image, 0, ::HybridBinarizer)?.let { return it }
        var turned = image.rotated()
        decode(all, turned, 1, ::HybridBinarizer)?.let { return it }
        decode(twoDimensional, image, 0, ::GlobalHistogramBinarizer)?.let { return it }
        for (quarters in 1..3) {
            if (quarters > 1) turned = turned.rotated()
            decode(twoDimensional, turned, quarters, ::GlobalHistogramBinarizer)?.let { return it }
        }
        return null
    }

    /** [image] is the picture given to [read], turned [quarters] quarter turns: the area found is turned back. */
    private fun decode(
        reader: MultiFormatReader, image: GrayImage, quarters: Int, binarizer: (LuminanceSource) -> Binarizer,
    ): CodeRead? = try {
        val source = PlanarYUVLuminanceSource(image.bytes, image.width, image.height, 0, 0, image.width, image.height, false)
        val result = reader.decodeWithState(BinaryBitmap(binarizer(source)))
        val twoD = result.barcodeFormat == BarcodeFormat.QR_CODE || result.barcodeFormat == BarcodeFormat.DATA_MATRIX
        ProductCode.value(result.text)?.let {
            CodeRead(ScannedCode(it, twoD), area(result.resultPoints.filterNotNull(), twoD, image).turned(-quarters))
        }
    } catch (e: ReaderException) {
        null
    } finally {
        reader.reset()
    }

    /**
     * Around the points ZXing reports: the ends of one scan line for a barcode (given a height), the finder
     * patterns or corners of a 2D code (given a margin).
     */
    private fun area(points: List<ResultPoint>, twoDimensional: Boolean, image: GrayImage): Area {
        if (points.isEmpty()) return Area(0f, 0f, 1f, 1f)
        var left = points.minOf { it.x }
        var right = points.maxOf { it.x }
        var top = points.minOf { it.y }
        var bottom = points.maxOf { it.y }
        val size = maxOf(right - left, bottom - top)
        val margin = size * if (twoDimensional) 0.15f else 0.05f
        left -= margin; right += margin; top -= margin; bottom += margin
        if (!twoDimensional) {
            val half = size * 0.2f
            if (right - left < 2 * half) { val x = (left + right) / 2; left = x - half; right = x + half }
            if (bottom - top < 2 * half) { val y = (top + bottom) / 2; top = y - half; bottom = y + half }
        }
        return Area.of(left, top, right, bottom, image.width, image.height)
    }
}
