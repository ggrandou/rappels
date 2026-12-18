package net.grandou.rappels.ocr

import java.text.Normalizer

/** How much a package holds, as written on it: "30 comprimés". [iconKey] is the drawing the unit stands for. */
data class PackQuantity(val amount: Int, val unit: String, val iconKey: String? = null, val approximate: Boolean = false,
    /** The unit is a container (tube, bottle…) counted as such, one per box, not a measure inside it. */
    val container: Boolean = false,
)

/**
 * Guesses from the words of a photographed package. Only what identifies the item and what the package holds:
 * never a dosage nor a posology.
 */
object BoxGuess {
    private const val NAME_CONFIDENCE = 60f
    const val SURE_NAME_CONFIDENCE = 80f

    private class Unit(val label: String, val pattern: String, val iconKey: String? = null)

    // Patterns match text without accents, in lower case
    private val COUNTED = listOf(
        Unit("comprimé", "comprimes?", "tablet"), Unit("gélule", "gelules?", "capsule"),
        Unit("capsule", "capsules?"), Unit("sachet", "sachets?", "sachet"), Unit("ampoule", "ampoules?"),
        Unit("suppositoire", "suppositoires?", "suppository"), Unit("lentille", "lentilles?", "eye"),
        Unit("pastille", "pastilles?"), Unit("dose", "doses?"), Unit("dosette", "dosettes?"),
        Unit("filtre", "filtres?"), Unit("pile", "piles?", "battery"), Unit("couche", "couches?", "baby"),
        Unit("lingette", "lingettes?"), Unit("patch", "patchs?|patches", "patch"),
        Unit("pansement", "pansements?", "patch"),
    )
    // Contents by volume or weight: smaller values are far more often a strength ("1 g") than a package
    private val MEASURED = listOf(Unit("ml", "ml") to 20, Unit("kg", "kg") to 1, Unit("g", "g") to 20)

    private val NOT_NAMES = Regex(
        "(\\d+([.,]\\d+)?)?(mg|g|kg|ml|l|µg|mcg|ui|%)?|comprimes?|gelules?|capsules?|sachets?|boite|voie|orale?|" +
            "pellicules?|secables?|solution|buvable|notice|medicament",
    )

    // What surrounds a number that says how much to take, not what the box holds
    private val TAKEN_AFTER = Regex(
        "^[ .,:]*(?:au )?(?:maximum |max\\.? )?(?:par (?:jour|prise|24|semaine|mois)|\\d+ (?:a \\d+ )?fois|fois par|" +
            "(?:le )?(?:matin|midi|soir)\\b|au coucher|en une (?:seule )?prise|toutes les|maximum\\b)",
    )
    private val TAKEN_BEFORE = Regex("(?:pas plus de|maximum(?: de)?|max\\.?|jusqu.a|prendre|prenez|depasser|\\d a)[ :]*$")

    private fun fold(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /** [words] in reading order. */
    fun quantity(words: List<OcrWord>): PackQuantity? {
        val text = fold(words.joinToString(" ") { it.text })
        // Not preceded by "/", "," or "." : "5 mg/100 ml" and "2,5 g" are not contents
        fun amounts(pattern: String) = Regex("(?<![\\d/.,])(?<!/ )(\\d{1,4}) ?(?:$pattern)(?![a-z/])")
            .findAll(text)
            .filterNot {
                TAKEN_AFTER.containsMatchIn(text.substring(it.range.last + 1)) ||
                    TAKEN_BEFORE.containsMatchIn(text.substring(0, it.range.first))
            }
            .map { it.groupValues[1].toInt() }
        COUNTED.mapNotNull { u -> amounts(u.pattern).filter { it >= 2 }.maxOrNull()?.let { PackQuantity(it, u.label, u.iconKey) } }
            .maxByOrNull { it.amount }?.let { return it }
        return MEASURED.firstNotNullOfOrNull { (u, min) ->
            amounts(u.pattern).filter { it >= min }.maxOrNull()?.let { PackQuantity(it, u.label) }
        }
    }

    /** The name is usually what is written biggest: the tallest word, with its neighbours of the same line. */
    fun name(words: List<OcrWord>, minConfidence: Float = NAME_CONFIDENCE): String? =
        nameWords(words, minConfidence).takeIf { it.isNotEmpty() }?.joinToString(" ") { it.text }

    /** The words [name] is made of, from left to right. */
    fun nameWords(words: List<OcrWord>, minConfidence: Float = NAME_CONFIDENCE): List<OcrWord> {
        val candidates = words.filter { w ->
            w.confidence >= minConfidence && w.text.count(Char::isLetter) >= 3 && !NOT_NAMES.matches(fold(w.text))
        }
        val main = candidates.maxByOrNull { it.height } ?: return emptyList()
        val line = words.filter { w ->
            w === main || (w.confidence >= minConfidence && w.height >= main.height * 0.7f && w.height <= main.height * 1.3f &&
                kotlin.math.abs((w.top + w.bottom) - (main.top + main.bottom)) < main.height)
        }.sortedBy { it.left }
        // Only the words that touch each other, starting from the main one
        var first = line.indexOf(main)
        var last = first
        while (first > 0 && line[first].left - line[first - 1].right < main.height * 1.5f) first--
        while (last < line.lastIndex && line[last + 1].left - line[last].right < main.height * 1.5f) last++
        return line.subList(first, last + 1)
    }
}
