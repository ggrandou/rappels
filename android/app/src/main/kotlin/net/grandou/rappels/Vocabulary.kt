package net.grandou.rappels

/**
 * The words the app knows for what an item is made of: the single place to add one. Used by the item form (suggestions)
 * and by the photo reader (`ocr/BoxGuess`). The drug database extract has its own, wider lists in
 * `scripts/build_bdpm.py` (`DISCRETE`, `MEASURES`, `COUNTED_BY_CONTAINER`, `SINGLE_USE`): keep the words in step.
 */
object Vocabulary {
    /** A countable content read on a package. [pattern] matches text without accents, in lower case. */
    class Content(val label: String, val pattern: String, val iconKey: String? = null)

    /** A content measured by volume or weight; below [min] the number is far more often a strength ("1 g") than a package. */
    class Measure(val label: String, val min: Int)

    /** Countable contents the photo reader recognizes. */
    val COUNTED = listOf(
        Content("comprimé", "comprimes?", "tablet"), Content("gélule", "gelules?", "capsule"),
        Content("capsule", "capsules?"), Content("sachet", "sachets?", "sachet"), Content("ampoule", "ampoules?"),
        Content("suppositoire", "suppositoires?", "suppository"), Content("lentille", "lentilles?", "eye"),
        Content("pastille", "pastilles?"), Content("dose", "doses?"), Content("dosette", "dosettes?"),
        Content("filtre", "filtres?"), Content("pile", "piles?", "battery"), Content("couche", "couches?", "baby"),
        Content("lingette", "lingettes?"), Content("patch", "patchs?|patches", "patch"),
        Content("pansement", "pansements?", "patch"),
    )

    /** Measured contents the photo reader recognizes, tried in this order. */
    val MEASURED = listOf(Measure("ml", 20), Measure("kg", 1), Measure("g", 20))

    /** Proposed for the content (the unit counted, when counting by the unit); the first one is the default. */
    val CONTENT_SUGGESTIONS = listOf("unité", "comprimé", "gélule", "dose", "sachet", "ampoule", "pièce", "paire", "ml", "g")

    /** Proposed for the name of a lot (what holds the content, when counting by the unit). */
    val PACKAGING_SUGGESTIONS = listOf("boîte", "plaquette", "sachet", "paquet", "sac")

    /** Proposed when counting whole containers (the container is the unit); the first one is the default. */
    val CONTAINER_SUGGESTIONS = listOf("tube", "flacon", "pot", "boîte", "sachet", "bouteille")

    /** The lot name given to what a product or photo says is counted per box. */
    const val DEFAULT_PACKAGING = "boîte"
    const val DEFAULT_UNIT = "unité"
    /** Alert threshold proposed for containers: "1" warns when only one is left. */
    const val CONTAINER_THRESHOLD = "1"
}
