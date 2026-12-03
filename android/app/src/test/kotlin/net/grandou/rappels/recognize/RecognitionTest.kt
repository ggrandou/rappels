package net.grandou.rappels.recognize

import net.grandou.rappels.ocr.OcrWord
import net.grandou.rappels.ocr.PackQuantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognitionTest {
    @Test fun gs1CodesGiveTheProductNumber() {
        assertEquals("3400930000014", ProductCode.value("\u001d010340093000001417270100 10AB12".replace(" ", "")))
        assertEquals("3400930000014", ProductCode.value("(01)03400930000014(17)270100"))
        assertEquals("3017620422003", ProductCode.value("3017620422003"))
        assertEquals("https://example.org/p", ProductCode.value("https://example.org/p"))
        assertNull(ProductCode.value("  "))
    }

    @Test fun promptsOfAnIconAddUpAndNothingIsNotReturned() {
        // Image along the first axis; two prompts of "dog" match it, "nothing" and "cat" do not
        val ranked = IconScores.rank(floatArrayOf(1f, 0f), floatArrayOf(1f, 0f, 1f, 0f, 0f, 1f, 0f, 1f), listOf("dog", "dog", "", "cat"), 10f)
        assertEquals(listOf("dog"), ranked.map { it.key })
        assertTrue(ranked.single().score > 0.99f)
    }

    @Test fun aLinearCodeMustBeReadTwice() {
        val line = ScannedCode("03513866", twoDimensional = false)
        val square = ScannedCode("x", twoDimensional = true)
        val codes = CodeConfirmation(within = 3)
        assertNull(codes.confirm(line))
        repeat(3) { assertNull(codes.confirm(null)) }
        assertNull(codes.confirm(line)) // too long ago
        codes.confirm(null)
        assertEquals(line, codes.confirm(line))
        assertEquals(square, codes.confirm(square))
    }

    @Test fun theDrugDatabaseNeedsTheCodeReader() {
        val built = setOf(Engine.BARCODE, Engine.DRUGS)
        assertEquals(built, Engine.active(emptySet(), built))
        assertEquals(emptySet<Engine>(), Engine.active(setOf("barcode"), built))
    }

    @Test fun aProductIsPreferredToWhatThePictureSuggests() {
        val product = Product("DOLIPRANE 1000 mg", null, "tablet")
        val read = LiveFindings(Recognition(name = "Doli")).withCode(ScannedCode("3400935955838", false), product)
            .withCode(ScannedCode("https://example.org", true))
        assertEquals("DOLIPRANE 1000 mg", read.found.bestName)
        assertEquals("tablet", read.found.chosenIcon)
        assertEquals("3400935955838", read.found.code?.value)
        assertEquals("Doli", read.withoutCode().found.bestName)
    }

    @Test fun onlyBuiltAndEnabledEnginesRun() {
        val built = setOf(Engine.BARCODE, Engine.OCR)
        assertEquals(built, Engine.active(emptySet(), built))
        assertEquals(setOf(Engine.OCR), Engine.active(setOf("barcode", "vision"), built))
    }

    private fun word(text: String, confidence: Float) = listOf(OcrWord(text, 0, 0, 200, 50, confidence))

    @Test fun aLiveNameMustBeSureOrReadTwice() {
        var live = LiveFindings().withWords(word("Brouillon", 65f))
        assertNull(live.found.name)
        live = live.withWords(word("Brouillon", 65f))
        assertEquals("Brouillon", live.found.name)
        // Another name, even sure, does not replace it at once; a picture without text erases nothing
        live = live.withWords(word("Doliprane", 95f))
        assertEquals("Brouillon", live.found.name)
        live = live.withWords(emptyList()).withWords(word("DOLIPRANE", 95f))
        assertEquals("DOLIPRANE", live.found.name)
        assertEquals("Doliprane", LiveFindings().withWords(word("Doliprane", 95f)).found.name)
    }

    @Test fun liveIconsPileUpInTheOrderSeen() {
        var live = LiveFindings().withIcons(listOf(IconGuess("dog", 0.3f))).withIcons(emptyList())
        listOf("cat", "cow", "pig").forEach { live = live.withIcons(listOf(IconGuess(it, 0.5f), IconGuess("dog", 0.2f))) }
        assertEquals(listOf("dog", "cat", "cow", "pig"), live.found.offeredIcons)
        assertEquals(0.3f, live.found.icons.first().score, 0.001f)
        // The photo adds to what the preview saw
        val photo = Recognition(icons = listOf(IconGuess("car", 0.9f))).completedBy(live.found)
        assertEquals(listOf("dog", "cat", "cow", "pig", "car"), photo.offeredIcons)
        assertEquals("car", photo.chosenIcon)
    }

    @Test fun theBoxContentsAreChosenOverTheImage() {
        val r = Recognition(icons = listOf(IconGuess("medication", 0.8f)), quantity = PackQuantity(30, "comprimé", "tablet"))
        assertEquals(listOf("medication", "tablet"), r.offeredIcons)
        assertEquals("tablet", r.chosenIcon)
        assertNull(Recognition(icons = listOf(IconGuess("dog", 0.3f))).chosenIcon)
    }
}
