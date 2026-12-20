package net.grandou.rappels.recognize

import net.grandou.rappels.ocr.BoxGuess
import net.grandou.rappels.ocr.OcrWord

/** The drug database extract in memory, to be searched by text. Boxes that look the same are listed once. */
class DrugIndex(lines: Sequence<String>) {
    private class Entry(val product: Product) {
        val name = searchWords(product.name)
        val all = (name + searchWords(product.form)).toSet()
    }

    private val entries = lines.mapNotNull(DrugEntry::product).distinct().map(::Entry).toList()

    /**
     * The products holding every word of [text], each as the start of a word of their name or form, the first
     * word being one of the name (a form alone, such as "crème", is not what the user is naming): those whose
     * name starts with it come first. Nothing until [text] has a word of three letters.
     */
    fun search(text: String): List<Product> {
        val asked = searchWords(text)
        val first = asked.firstOrNull { it.length >= 3 && it[0].isLetter() } ?: return emptyList()
        return entries.filter { e -> e.name.any { it.startsWith(first) } && asked.all { a -> e.all.any { it.startsWith(a) } } }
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
        val read = words.filter { it.confidence >= READ_CONFIDENCE }.flatMap { searchWords(it.text) }.toSet()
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
        val EMPTY_WORDS = setOf("de", "en", "et", "pour", "cent", "a", "mg", "ml", "g")
    }
}
