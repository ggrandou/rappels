package net.grandou.rappels.recognize

import org.junit.Assert.assertEquals
import org.junit.Test

class AreaTest {
    private val topLeft = Area(0f, 0f, 0.25f, 0.5f)

    @Test fun followsThePictureWhenItIsTurned() {
        assertEquals(Area(0.5f, 0f, 1f, 0.25f), topLeft.turned(1))
        assertEquals(Area(0.75f, 0.5f, 1f, 1f), topLeft.turned(2))
        assertEquals(topLeft, topLeft.turned(4))
        assertEquals(topLeft.turned(3), topLeft.turned(-1))
    }

    @Test fun theCenterSquareIsCutFromTheLongSide() {
        assertEquals(Area(0f, 0.125f, 1f, 0.875f), Area.centerSquare(300, 400))
        assertEquals(Area(0.125f, 0f, 0.875f, 1f), Area.centerSquare(400, 300))
    }
}
