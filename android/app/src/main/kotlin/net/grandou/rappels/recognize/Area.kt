package net.grandou.rappels.recognize

/** A rectangle on a picture, as fractions of its width and height: it holds at any size of that picture. */
data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    /** Where this rectangle ends up once the picture is turned [quarters] quarter turns clockwise. */
    fun turned(quarters: Int): Area =
        (0 until Math.floorMod(quarters, 4)).fold(this) { a, _ -> Area(1 - a.bottom, a.left, 1 - a.top, a.right) }

    companion object {
        fun of(left: Float, top: Float, right: Float, bottom: Float, width: Int, height: Int) = Area(
            (left / width).coerceIn(0f, 1f), (top / height).coerceIn(0f, 1f),
            (right / width).coerceIn(0f, 1f), (bottom / height).coerceIn(0f, 1f),
        )

        /** The center square of a picture: what image recognition looks at. */
        fun centerSquare(width: Int, height: Int): Area {
            val side = minOf(width, height)
            val left = (width - side) / 2f
            val top = (height - side) / 2f
            return of(left, top, left + side, top + side, width, height)
        }
    }
}

/** A code read on a picture, and where. */
class CodeRead(val code: ScannedCode, val area: Area)
