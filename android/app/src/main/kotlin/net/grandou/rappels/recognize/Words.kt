package net.grandou.rappels.recognize

import java.text.Normalizer

private val MARKS = Regex("\\p{Mn}+")
private val WORD = Regex("[a-z]+|\\d+")

/** "%" is written "pour cent" in other names of the database: both give the same two words. */
private val PERCENT = Regex("%|\\bpourcent\\b")

/** The words and numbers of [text], without case, accents nor plural: what searches compare. */
fun searchWords(text: String): List<String> {
    val folded = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(MARKS, "").replace(PERCENT, " pour cent ")
    return WORD.findAll(folded).map { it.value }.map { if (it.length > 3) it.removeSuffix("s") else it }.toList()
}
