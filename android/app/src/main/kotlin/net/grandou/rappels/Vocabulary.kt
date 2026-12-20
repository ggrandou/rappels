package net.grandou.rappels

/**
 * The words the app knows for what an item is made of: the single place to add one. Two lists, [CONTAINERS] and
 * [CONTENTS]; the form's suggestions and the photo reader (`ocr/BoxGuess`) are derived from them. A word may be in both
 * (an ampoule holds a dose and is itself counted). The drug database extract (`scripts/build_bdpm.py`: `DISCRETE`,
 * `MEASURES`, `CONTAINER`, `COUNTED_BY_CONTAINER`, `SINGLE_USE`) is written in Python and mirrors these lists:
 * keep the words in step.
 */
object Vocabulary {
    /**
     * Something that holds a content. [lot] : proposed as the name of a lot (counting by the unit); [whole] : proposed
     * when counting whole containers (the container is the unit); [singleUse] : used whole, one per intake.
     */
    class Container(val label: String, val lot: Boolean = false, val whole: Boolean = false, val singleUse: Boolean = false)

    /**
     * What is counted or measured. [trackable] : the stock can follow it intake by intake (tablets, doses…); false for
     * a measure (ml, g…), where a reminder cannot tell how much was taken, so the container is counted instead.
     * [pattern] : how the photo reader finds it, on text without accents in lower case (empty: not read on a photo);
     * [minAmount] : below it a number read before the word is ignored (a strength "1 g" is not a package);
     * [iconKey] : the drawing it stands for; [suggested] : proposed in the form.
     */
    class Content(
        val label: String, val pattern: String = "", val iconKey: String? = null, val trackable: Boolean = true,
        val minAmount: Int = 2, val suggested: Boolean = false,
    ) {
        val readable get() = pattern.isNotEmpty()
    }

    val CONTAINERS = listOf(
        Container("tube", whole = true),
        Container("flacon", whole = true),
        Container("pot", whole = true),
        Container("bouteille", whole = true),
        Container("boîte", lot = true, whole = true),
        Container("sachet", lot = true, whole = true, singleUse = true),
        Container("plaquette", lot = true),
        Container("paquet", lot = true),
        Container("sac", lot = true),
        Container("ampoule", singleUse = true),
        Container("seringue", singleUse = true),
        Container("stylo", singleUse = true),
        Container("cartouche", singleUse = true),
        Container("poche", singleUse = true),
        Container("récipient", singleUse = true),
        Container("applicateur", singleUse = true),
        Container("pilulier"),
        Container("étui"),
        Container("dispositif"),
    )

    /** The order matters for the photo reader: measures are tried in this order, after the countable ones. */
    val CONTENTS = listOf(
        Content("unité", suggested = true),
        Content("comprimé", "comprimes?", "tablet", suggested = true),
        Content("gélule", "gelules?", "capsule", suggested = true),
        Content("capsule", "capsules?"),
        Content("sachet", "sachets?", "sachet", suggested = true),
        Content("ampoule", "ampoules?", suggested = true),
        Content("suppositoire", "suppositoires?", "suppository"),
        Content("lentille", "lentilles?", "eye"),
        Content("pastille", "pastilles?"),
        Content("dose", "doses?", suggested = true),
        Content("dosette", "dosettes?"),
        Content("filtre", "filtres?"),
        Content("pile", "piles?", "battery"),
        Content("couche", "couches?", "baby"),
        Content("lingette", "lingettes?"),
        Content("patch", "patchs?|patches", "patch"),
        Content("pansement", "pansements?", "patch"),
        Content("pièce", suggested = true),
        Content("paire", suggested = true),
        // Only in the drug database
        Content("ovule"),
        Content("gomme"),
        Content("lyophilisat"),
        Content("dispositif"),
        Content("stylo"),
        Content("seringue"),
        Content("implant"),
        Content("film"),
        Content("tablette"),
        Content("bâton"),
        Content("bandelette"),
        Content("carpule"),
        Content("cartouche"),
        Content("inhalation"),
        Content("pilule"),
        // Measures: not followed by intake. A strength in mg is often read by mistake, so never read on a photo
        Content("ml", "ml", trackable = false, minAmount = 20, suggested = true),
        Content("kg", "kg", trackable = false, minAmount = 1),
        Content("g", "g", trackable = false, minAmount = 20, suggested = true),
        Content("l", trackable = false),
        Content("mg", trackable = false),
    )

    /** Countable contents the photo reader recognizes. */
    val COUNTED = CONTENTS.filter { it.readable && it.trackable }

    /** Measured contents the photo reader recognizes. */
    val MEASURED = CONTENTS.filter { it.readable && !it.trackable }

    /** Proposed for the content (the unit counted, when counting by the unit); the first one is the default. */
    val CONTENT_SUGGESTIONS = CONTENTS.filter { it.suggested }.map { it.label }

    /** Proposed for the name of a lot (what holds the content, when counting by the unit). */
    val PACKAGING_SUGGESTIONS = CONTAINERS.filter { it.lot }.map { it.label }

    /** Proposed when counting whole containers (the container is the unit); the first one is the default. */
    val CONTAINER_SUGGESTIONS = CONTAINERS.filter { it.whole }.map { it.label }

    /** The lot name given to what a product or photo says is counted per box. */
    const val DEFAULT_PACKAGING = "boîte"
    const val DEFAULT_UNIT = "unité"
    /** Alert threshold proposed for containers: "1" warns when only one is left. */
    const val CONTAINER_THRESHOLD = "1"
}
