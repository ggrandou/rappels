package net.grandou.rappels.recognize

import com.google.zxing.BarcodeFormat
import com.google.zxing.datamatrix.DataMatrixWriter
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeReaderTest {
    private val gs1 = "010340093000000710LOT1\u001d21123456\u001d17290531"

    /**
     * A Datamatrix as printed on a dark drug box: separate light dots, blurred and grainy as a camera sees them, off
     * the middle of the picture.
     */
    private fun dotted(dot: Double, blur: Int, grain: Int): GrayImage {
        val code = DataMatrixWriter().encode(gs1, BarcodeFormat.DATA_MATRIX, 1, 1)
        val module = 7
        val width = 640
        val height = 480
        val sharp = IntArray(width * height) { 25 }
        for (row in 0 until code.height) for (column in 0 until code.width) {
            if (!code[column, row]) continue
            for (y in 0 until module) for (x in 0 until module) {
                val dx = x - (module - 1) / 2.0
                val dy = y - (module - 1) / 2.0
                if (dx * dx + dy * dy <= dot * module * dot * module) sharp[(100 + row * module + y) * width + 300 + column * module + x] = 210
            }
        }
        val random = Random(1)
        val side = 2 * blur + 1
        val bytes = ByteArray(width * height) { i ->
            val x = i % width
            val y = i / width
            var seen = sharp[i]
            if (x in 3 until width - 3 && y in 3 until height - 3) {
                var sum = 0
                for (dy in -blur..blur) for (dx in -blur..blur) sum += sharp[(y + dy) * width + x + dx]
                seen = sum / (side * side)
            }
            (seen + (random.nextGaussian() * grain).toInt()).coerceIn(0, 255).toByte()
        }
        return GrayImage(bytes, width, height)
    }

    @Test fun readsADatamatrixPrintedAsDotsAnyWayUp() {
        val engine = newCodeEngine()!!
        for ((dot, blur, grain) in listOf(Triple(0.44, 2, 4), Triple(0.44, 2, 12), Triple(0.48, 2, 8))) {
            var image = dotted(dot, blur, grain)
            repeat(4) { turn ->
                assertEquals("dot $dot blur $blur grain $grain turn $turn", ScannedCode("3400930000007", true), engine.read(image)?.code)
                image = image.rotated()
            }
        }
    }

    @Test fun tellsWhereTheCodeIs() {
        val engine = newCodeEngine()!!
        var image = dotted(0.48, 2, 4)
        // Where the dots were drawn: the symbol starts at (300, 100), 7 pixels per module
        val symbol = DataMatrixWriter().encode(gs1, BarcodeFormat.DATA_MATRIX, 1, 1)
        var drawn = Area.of(300f, 100f, 300f + symbol.width * 7, 100f + symbol.height * 7, image.width, image.height)
        repeat(4) { turn ->
            val area = engine.read(image)!!.area
            assertEquals("turn $turn", (drawn.left + drawn.right) / 2, (area.left + area.right) / 2, 0.03f)
            assertEquals("turn $turn", (drawn.top + drawn.bottom) / 2, (area.top + area.bottom) / 2, 0.03f)
            assertTrue("turn $turn: $area", area.right - area.left >= 0.9f * (drawn.right - drawn.left))
            assertTrue("turn $turn: $area", area.bottom - area.top >= 0.9f * (drawn.bottom - drawn.top))
            image = image.rotated()
            drawn = drawn.turned(1)
        }
    }

    @Test fun findsNothingOnAPlainPicture() {
        assertNull(newCodeEngine()!!.read(GrayImage(ByteArray(640 * 480) { 25 }, 640, 480)))
    }
}
