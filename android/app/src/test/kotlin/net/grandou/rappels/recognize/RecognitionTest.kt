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

    @Test fun theDrugDatabaseStandsAloneButReadsNoPicture() {
        val built = setOf(Engine.BARCODE, Engine.DRUGS)
        val active = Engine.active(setOf("barcode"), built)
        assertEquals(setOf(Engine.DRUGS), active)
        assertEquals(emptySet<Engine>(), Engine.readingPictures(active))
    }

    @Test fun wordsOnlyProposeUntilTheUserChooses() {
        val product = Product("DOLIPRANE 1000 mg", null, "tablet")
        val code = ScannedCode("https://example.org", true)
        var live = LiveFindings().withCode(code).withWords(word("Doliprane", 95f), listOf(product))
        assertNull(live.found.product)
        // A picture naming nothing keeps the proposals
        live = live.withWords(emptyList())
        assertEquals(listOf(product), live.suggestions)
        live = live.picked(product)
        assertEquals(Recognition(code, product = product), live.found)
        assertEquals(emptyList<Product>(), live.suggestions)
    }

    @Test fun aProductReplacesWhatThePicturesSuggested() {
        val product = Product("DOLIPRANE 1000 mg", null, "tablet", byCode = true)
        val earlier = Recognition(icons = listOf(IconGuess("printer", 0.8f)), name = "Doli", quantity = PackQuantity(30, "ml"))
        val read = LiveFindings(earlier).withCode(ScannedCode("3400935955838", false), product)
            .withIcons(listOf(IconGuess("liquid", 0.9f))).withCode(ScannedCode("https://example.org", true))
        assertEquals("DOLIPRANE 1000 mg", read.found.bestName)
        assertEquals(listOf("tablet"), read.found.offeredIcons)
        assertEquals(null, read.found.bestQuantity)
        assertEquals("3400935955838", read.found.code?.value)
        // Removing the code does not bring the earlier guesses back
        assertEquals(Recognition(), read.withoutCode().found)
    }

    @Test fun aPhotoThatFindsAProductDropsWhatThePreviewSuggested() {
        val product = Product("DOLIPRANE 1000 mg", PackQuantity(8, "comprimé"), "tablet")
        val photo = Recognition(code = ScannedCode("3400935955838", false), product = product)
        assertEquals(photo, photo.completedBy(Recognition(icons = listOf(IconGuess("printer", 0.8f)), name = "Doli")))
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

    @Test fun removingACodeKeepsTheProductChosenByName() {
        val product = Product("DOLIPRANE 1000 mg", PackQuantity(8, "comprimé"), "tablet")
        val live = LiveFindings().withCode(ScannedCode("https://example.org", true)).picked(product).withoutCode()
        assertEquals(Recognition(product = product), live.found)
    }

    @Test fun aBarcodeOfAPhotoIsReadTwiceInIt() {
        val line = ScannedCode("3400935955838", false)
        assertEquals(line, CodeConfirmation().confirmStill(line) { line })
        assertNull(CodeConfirmation().confirmStill(line) { null })
        assertNull(CodeConfirmation().confirmStill(line) { ScannedCode("12345670", false) })
        assertNull(CodeConfirmation().confirmStill(null) { line })
    }

    @Test fun aRemovedCodeIsNotTakenAgain() {
        val code = ScannedCode("3400935955838", false)
        val product = Product("DOLIPRANE 1000 mg", null, "tablet", byCode = true)
        val live = LiveFindings().withCode(code, product).withoutCode()
        assertEquals(Recognition(), live.withCode(code, product).found)
        // Neither after other findings, while another code is taken
        val later = live.withWords(word("Doliprane", 95f)).picked(product.copy(byCode = false))
        assertNull(later.withCode(code, product).found.code)
        assertEquals("other", live.withCode(ScannedCode("other", true)).found.code?.value)
    }
}
