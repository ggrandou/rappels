package net.grandou.rappels.recognize

import net.grandou.rappels.ocr.OcrWord
import org.junit.Assert.assertEquals
import org.junit.Test

class DrugIndexTest {
    private val index = DrugIndex(
        sequenceOf(
            "1\tCOEXEMPLE 500 mg, comprimé\tcomprimé\t16\tcomprimé\t1",
            "2\tEXEMPLE 1000 mg, comprimé\tcomprimé\t8\tcomprimé\t1",
            "3\tEXEMPLE 1000 mg, comprimé\tcomprimé\t8\tcomprimé\t1",
            "4\tEXEMPLE 500 mg, gélule\tgélule\t16\tgélule\t1",
            "5\tEXEMPLE 500 mg, comprimé\tcomprimé\t16\tcomprimé\t1",
            "6\tAUTRE 20 mg, comprimé\tcomprimé\t28\tcomprimé\t1",
            "7\tCREMEX 1 %, crème\tcrème\t30\tg\t0\ttube",
            "8\tCREMEX 1 POUR CENT, solution\tsolution\t30\tg\t0\tflacon",
        ),
    )

    private fun names(found: List<Product>) = found.map { "${it.name} ${it.form} ${it.quantity?.amount}" }

    private fun words(vararg text: String) = text.mapIndexed { i, t -> OcrWord(t, i * 100, 0, i * 100 + 90, 30, 90f) }

    @Test fun typedWordsStartTheWordsOfTheProduct() {
        assertEquals(
            listOf("EXEMPLE 1000 mg comprimé 8", "EXEMPLE 500 mg comprimé 16", "EXEMPLE 500 mg gélule 16"),
            names(index.search("exem")),
        )
        assertEquals(listOf("EXEMPLE 500 mg gélule 16"), names(index.search("Exemple 500 gelules")))
        assertEquals(listOf("COEXEMPLE 500 mg comprimé 16"), names(index.search("coex")))
        assertEquals(emptyList<Product>(), index.search("ex"))
        assertEquals(emptyList<Product>(), index.search("500"))
    }

    @Test fun theFirstWordIsOneOfTheName() {
        // "comprimé" is only a form: naming a kind of product is not naming one
        assertEquals(emptyList<Product>(), index.search("comprime"))
        assertEquals(listOf("EXEMPLE 500 mg gélule 16"), names(index.search("exemple gelule")))
    }

    @Test fun percentAndPourCentAreTheSame() {
        val both = listOf("CREMEX 1 % crème 1", "CREMEX 1 POUR CENT solution 1")
        assertEquals(both, names(index.search("cremex 1 pour cent")))
        assertEquals(both, names(index.search("cremex 1 %")))
        assertEquals(both, names(index.search("cremex 1 pourcent")))
        assertEquals(both, names(index.search("cremex 1 pour ce")))
    }

    @Test fun wordsReadOnABoxNarrowTheChoice() {
        assertEquals(3, index.match(words("EXEMPLE")).size)
        assertEquals(listOf("EXEMPLE 500 mg gélule 16"), names(index.match(words("EXEMPLE", "500", "mg", "gélules"))))
        assertEquals(listOf("EXEMPLE 1000 mg comprimé 8"), names(index.match(words("Exemple", "8", "comprimés"))))
        // The first word of the name is needed: a form or a strength alone names nothing
        assertEquals(emptyList<Product>(), index.match(words("500", "mg", "comprimé")))
    }
}
