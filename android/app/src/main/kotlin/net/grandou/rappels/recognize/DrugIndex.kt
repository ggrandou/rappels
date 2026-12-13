package net.grandou.rappels.recognize

import java.text.Normalizer
import net.grandou.rappels.ocr.BoxGuess
import net.grandou.rappels.ocr.OcrWord

/** The drug database extract in memory, to be searched by text. Boxes that look the same are listed once. */
class DrugIndex(lines: Sequence<String>) {
    private class Entry(val product: Product) {
        val name = tokens(product.name)
        val all = (name + tokens(product.form)).toSet()
    }

    private val entries = lines.mapNotNull(DrugEntry::product).distinct().map(::Entry).toList()

    /**
     * The products holding every word of [text], each as the start of a word of their name or form: those whose
     * name starts with the first one come first. Nothing until [text] has a word of three letters.
     */
    fun search(text: String): List<Product> {
        val asked = tokens(text)
        val first = asked.firstOrNull { it.length >= 3 && it[0].isLetter() } ?: return emptyList()
        return entries.filter { e -> asked.all { a -> e.all.any { it.startsWith(a) } } }
            .sortedWith(
                compareBy(
                    { e: Entry -> if (e.name.firstOrNull() == first) 0 else if (e.name.firstOrNull()?.startsWith(first) == true) 1 else 2 },
                    { it.product.name }, { it.product.form }, { it.product.quantity?.amount ?: 0 },
                ),
            )
            .map { it.product }
    }

    /**
     * The products a box may be, from the words read on it: the first word of their name must have been read, and
     * those agreeing with the most other words (and with the contents written) are kept.
     */
    fun match(words: List<OcrWord>): List<Product> {
        val read = words.filter { it.confidence >= READ_CONFIDENCE }.flatMap { tokens(it.text) }.toSet()
        val amount = BoxGuess.quantity(words)?.amount
        val scored = entries.filter { e -> e.name.firstOrNull().let { it != null && it.length >= 4 && it in read } }
            .map { e ->
                val agreeing = e.all.count { it in read && it !in EMPTY_WORDS }
                e to agreeing + if (amount != null && e.product.quantity?.amount == amount) 1 else 0
            }
        val best = scored.maxOfOrNull { it.second } ?: return emptyList()
        return scored.filter { it.second == best }.map { it.first.product }
            .sortedWith(compareBy({ it.name }, { it.form }, { it.quantity?.amount ?: 0 }))
    }

    private companion object {
        const val READ_CONFIDENCE = 60f
        val EMPTY_WORDS = setOf("de", "en", "et", "pour", "a", "mg", "ml", "g")
        val MARKS = Regex("\\p{Mn}+")
        val TOKEN = Regex("[a-z]+|\\d+")

        /** Words and numbers, without case, accents nor plural. */
        fun tokens(text: String): List<String> {
            val folded = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
            return TOKEN.findAll(folded).map { it.value }.map { if (it.length > 3) it.removeSuffix("s") else it }.toList()
        }
    }
}
