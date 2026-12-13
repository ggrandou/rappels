package net.grandou.rappels.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoxGuessTest {
    /** One line of words, 10 px per letter. */
    private fun line(text: String, top: Int = 0, height: Int = 20, confidence: Float = 90f): List<OcrWord> {
        var x = 0
        return text.split(" ").map { w ->
            OcrWord(w, x, top, x + w.length * 10, top + height, confidence).also { x += w.length * 10 + 8 }
        }
    }

    private fun quantity(text: String) = BoxGuess.quantity(line(text))

    @Test fun countedContents() {
        assertEquals(PackQuantity(30, "comprimé", "tablet"), quantity("30 comprimés pelliculés"))
        assertEquals(PackQuantity(90, "gélule", "capsule"), quantity("Boîte de 90 GELULES"))
        assertEquals(PackQuantity(12, "sachet", "sachet"), quantity("12sachets"))
    }

    @Test fun measuredContents() {
        assertEquals(PackQuantity(200, "ml"), quantity("Sirop 200 ml"))
        assertEquals(PackQuantity(3, "kg"), quantity("Croquettes 3 kg"))
    }

    @Test fun strengthsAndPosologyAreNotContents() {
        assertNull(quantity("Paracétamol 1 g"))
        assertNull(quantity("500 mg"))
        assertNull(quantity("2,5 g"))
        assertNull(quantity("100 mg/50 ml"))
        assertNull(quantity("1 comprimé par jour"))
    }

    @Test fun nameIsTheBiggestLine() {
        val words = line("Laboratoire Exemple", top = 0, height = 15) +
            line("DOLIPRANE", top = 40, height = 60) + line("30 comprimés", top = 130, height = 25)
        assertEquals("DOLIPRANE", BoxGuess.name(words))
    }

    @Test fun nameKeepsItsNeighboursOfTheSameSize() {
        assertEquals("Eau Précieuse", BoxGuess.name(line("Eau Précieuse", height = 50)))
    }

    @Test fun dosageAloneOrDoubtfulTextGivesNoName() {
        assertNull(BoxGuess.name(line("1000 mg comprimés", height = 50)))
        assertNull(BoxGuess.name(line("Doliprane", confidence = 40f)))
    }

    @Test fun howMuchToTakeIsNotWhatTheBoxHolds() {
        listOf(
            "2 comprimés par jour", "6 comprimés maximum par jour", "pas plus de 6 comprimés", "Ne pas dépasser 8 gélules",
            "1 à 2 comprimés", "2 comprimés 3 fois par jour", "2 sachets matin et soir", "4 doses par 24 heures",
            "jusqu’à 3 comprimés", "Prendre 2 gélules", "20 ml par prise",
        ).forEach { assertNull(it, quantity(it)) }
        // The contents written next to it are still read
        assertEquals(30, quantity("30 comprimés 2 comprimés par jour")?.amount)
        assertEquals(16, quantity("pas plus de 6 comprimés par jour boîte de 16 comprimés")?.amount)
    }
}
