package net.grandou.rappels.recognize

import java.text.Normalizer

private val MARKS = Regex("\\p{Mn}+")
private val WORD = Regex("[a-z]+|\\d+")

/** The words and numbers of [text], without case, accents nor plural: what searches compare. */
fun searchWords(text: String): List<String> {
    val folded = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
    return WORD.findAll(folded).map { it.value }.map { if (it.length > 3) it.removeSuffix("s") else it }.toList()
}
