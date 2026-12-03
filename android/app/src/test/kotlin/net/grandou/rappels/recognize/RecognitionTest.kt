package net.grandou.rappels.recognize

import net.grandou.rappels.ocr.PackQuantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognitionTest {
    @Test fun gs1CodesGiveTheProductNumber() {
        assertEquals("3400930000014", BarcodeReader.codeValue("\u001d010340093000001417270100 10AB12".replace(" ", "")))
        assertEquals("3400930000014", BarcodeReader.codeValue("(01)03400930000014(17)270100"))
        assertEquals("3017620422003", BarcodeReader.codeValue("3017620422003"))
        assertEquals("https://example.org/p", BarcodeReader.codeValue("https://example.org/p"))
        assertNull(BarcodeReader.codeValue("  "))
    }

    @Test fun promptsOfAnIconAddUpAndNothingIsNotReturned() {
        // Image along the first axis; two prompts of "dog" match it, "nothing" and "cat" do not
        val ranked = IconScores.rank(floatArrayOf(1f, 0f), floatArrayOf(1f, 0f, 1f, 0f, 0f, 1f, 0f, 1f), listOf("dog", "dog", "", "cat"), 10f)
        assertEquals(listOf("dog"), ranked.map { it.key })
        assertTrue(ranked.single().score > 0.99f)
    }

    @Test fun textAndImageMustAgreeTwiceAfterAiming() {
        val auto = AutoCapture(aimingMillis = 1000)
        val dog = listOf(IconGuess("dog", 0.9f))
        assertFalse(auto.onIcons(dog, 2000))
        assertTrue(auto.onIcons(dog, 2500))
        assertFalse(auto.onText("Doliprane", 100))
        assertFalse(auto.onText("DOLIPRANE", 500))
        assertTrue(auto.onText("Doliprane", 1500))
        assertFalse(auto.onText(null, 1600))
        assertFalse(auto.onText(null, 1700))
    }

    @Test fun unsureImageNeverTriggers() {
        val auto = AutoCapture(aimingMillis = 0)
        val maybe = listOf(IconGuess("dog", 0.5f))
        assertFalse(auto.onIcons(maybe, 10))
        assertFalse(auto.onIcons(maybe, 20))
    }

    @Test fun theBoxContentsComeBeforeTheImage() {
        val r = Recognition(icons = listOf(IconGuess("medication", 0.8f)), quantity = PackQuantity(30, "comprimé", "tablet"))
        assertEquals(listOf("tablet", "medication"), r.offeredIcons)
        assertEquals("tablet", r.chosenIcon)
        assertNull(Recognition(icons = listOf(IconGuess("dog", 0.3f))).chosenIcon)
    }
}
