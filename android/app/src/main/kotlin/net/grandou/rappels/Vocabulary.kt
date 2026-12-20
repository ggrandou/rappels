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
     * when counting whole containers (the container is the unit); [singleUse] : used whole, one per intake;
     * [followContent] : the content is what gets used up (tablets in a box); false when it cannot be followed
     * (a tube of cream, a bottle of drops): the container is counted instead; [holds] : the contents proposed for it
     * (empty: any).
     */
    class Container(
        val label: String, val lot: Boolean = false, val whole: Boolean = false, val singleUse: Boolean = false,
        val followContent: Boolean = true, val holds: List<String> = emptyList(),
    )

    /** What a drawing tells about the item: the containers and the contents that go with it. */
    class Hint(val containers: List<String>, val contents: List<String>)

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
        Container("tube", whole = true, followContent = false, holds = listOf("g", "ml", "dose", "unité")),
        Container("flacon", whole = true, followContent = false, holds = listOf("ml", "dose", "g", "unité")),
        Container("pot", whole = true, followContent = false, holds = listOf("g", "ml", "unité")),
        Container("bouteille", whole = true, followContent = false, holds = listOf("ml", "unité")),
        Container("boîte", lot = true, whole = true),
        Container("sachet", lot = true, whole = true, singleUse = true, holds = listOf("dose", "unité", "g")),
        Container("plaquette", lot = true, holds = listOf("comprimé", "gélule", "capsule", "pastille")),
        Container("paquet", lot = true, holds = listOf("unité", "pièce", "g", "kg")),
        Container("sac", lot = true, holds = listOf("unité", "pièce", "kg")),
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

    /** The drawings that say what the item is (keys of `ui/ItemIcons`); the first container and content are the likeliest. */
    val HINTS = mapOf(
        "tablet" to Hint(listOf("boîte", "plaquette"), listOf("comprimé")),
        "capsule" to Hint(listOf("boîte", "plaquette"), listOf("gélule", "capsule")),
        "sachet" to Hint(listOf("boîte"), listOf("sachet")),
        "suppository" to Hint(listOf("boîte"), listOf("suppositoire")),
        "patch" to Hint(listOf("boîte"), listOf("patch")),
        "syringe" to Hint(listOf("boîte"), listOf("seringue")),
        "eyedropper" to Hint(listOf("flacon"), listOf("ml", "dose")),
        "drops" to Hint(listOf("flacon"), listOf("ml")),
        "spray" to Hint(listOf("flacon"), listOf("dose", "ml")),
        "inhaler" to Hint(listOf("flacon", "boîte"), listOf("dose")),
        "liquid" to Hint(listOf("flacon", "bouteille"), listOf("ml")),
        "tube" to Hint(listOf("tube"), listOf("g")),
    )

    /** Every container proposed in the form. */
    val CONTAINER_CHOICES = (CONTAINER_SUGGESTIONS + PACKAGING_SUGGESTIONS).distinct()

    /** The containers worth proposing for the drawing [iconKey]: all of them when it says nothing. */
    fun containerChoices(iconKey: String?): List<String> = HINTS[iconKey]?.containers ?: CONTAINER_CHOICES

    /** The contents worth proposing for the container [container] and the drawing [iconKey]: all when neither says anything. */
    fun contentChoices(container: String, iconKey: String?): List<String> =
        CONTAINERS.firstOrNull { it.label == container.trim() }?.holds?.takeIf { it.isNotEmpty() }
            ?: HINTS[iconKey]?.contents ?: CONTENT_SUGGESTIONS

    /** The lot name given to what a product or photo says is counted per box. */
    const val DEFAULT_PACKAGING = "boîte"
    const val DEFAULT_UNIT = "unité"
    /** Alert threshold proposed for containers: "1" warns when only one is left. */
    const val CONTAINER_THRESHOLD = "1"
}
