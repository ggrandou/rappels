package net.grandou.rappels.ui

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.StockMode

class StockTextTest {
    private val pills = Item(name = "X", unit = "comprimé", packaging = "boîte", unitsPerPackage = 30.0)

    @Test fun openedBoxIsCountedAsABox() {
        val t = stockText(pills, 74.0)
        assertEquals("3 boîtes", t.main)
        assertEquals("dont 1 entamée (14 comprimés) · 74 comprimés en tout", t.detail)
        assertEquals("3 boîtes · 74 comprimés", t.line)
    }

    @Test fun exactMultipleHasNoOpenedBox() {
        val t = stockText(pills, 60.0)
        assertEquals("2 boîtes", t.main)
        assertEquals("60 comprimés en tout", t.detail)
    }

    @Test fun onlyAnOpenedBoxLeft() {
        val t = stockText(pills, 14.0)
        assertEquals("1 boîte entamée", t.main)
        assertEquals("14 comprimés", t.detail)
        assertEquals("1 boîte entamée · 14 comprimés", t.line)
    }

    @Test fun oneFullBox() {
        assertEquals("1 boîte", stockText(pills, 30.0).main)
    }

    @Test fun masculineLot() {
        val t = stockText(pills.copy(packaging = "paquet"), 40.0)
        assertEquals("dont 1 entamé (10 comprimés) · 40 comprimés en tout", t.detail)
    }

    @Test fun noLotMeansPlainUnits() {
        val t = stockText(pills.copy(unitsPerPackage = null), 74.0)
        assertEquals("74 comprimés", t.main)
        assertNull(t.detail)
        assertEquals("74 comprimés", t.line)
    }

    @Test fun lotWithoutNameIsCalledLot() {
        assertEquals("2 lots", stockText(pills.copy(packaging = null), 45.0).main)
    }

    @Test fun nothingLeft() {
        assertEquals("0 comprimé", stockText(pills, 0.0).main)
    }

    @Test fun containerModeCountsContainers() {
        val tube = Item(name = "Crème", unit = "tube", stockMode = StockMode.CONTAINERS, unitsPerPackage = 30.0)
        assertEquals("1 tube", stockText(tube, 1.0).main)
        assertEquals("4 tubes", stockText(tube, 4.0).line)
        assertNull(stockText(tube, 4.0).detail)
    }

    @Test fun labelsAgreeWithTheContainer() {
        assertEquals("Tube vide ?", emptyQuestion("tube"))
        assertEquals("Boîte vide ?", emptyQuestion(" boîte "))
        assertEquals("Tube terminé", finishedTag("tube"))
        assertEquals("Boîte terminée", finishedTag("boîte"))
        assertEquals("Pot terminé", finishedTag(" pot "))
        assertEquals("Retirer un flacon du stock", removeLabel("flacon"))
        assertEquals("Retirer une boîte du stock", removeLabel("boîte"))
        assertEquals("Un tube retiré du stock", removedText("tube"))
        assertEquals("Une boîte retirée du stock", removedText("boîte"))
    }

    @Test fun floatingPointDriftIsIgnored() {
        assertEquals("1 boîte", stockText(pills, 30.0 - 1e-12).main)
    }
}
