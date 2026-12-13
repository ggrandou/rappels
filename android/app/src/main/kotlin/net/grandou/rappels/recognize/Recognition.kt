package net.grandou.rappels.recognize

import net.grandou.rappels.ocr.BoxGuess
import net.grandou.rappels.ocr.OcrWord
import net.grandou.rappels.ocr.PackQuantity

/** What was found on one picture by the readers, and in a database from its code ([product]). */
data class Recognition(
    val code: ScannedCode? = null,
    val icons: List<IconGuess> = emptyList(),
    val name: String? = null,
    val quantity: PackQuantity? = null,
    val product: Product? = null,
) {
    /** The database knows better than the text read on the picture. */
    val bestName: String? get() = product?.name ?: name
    val bestQuantity: PackQuantity? get() = product?.quantity ?: quantity
    val isEmpty get() = code == null && icons.isEmpty() && name == null && quantity == null

    /** Once a database has identified the item, what the pictures only suggested is dropped. */
    fun settled() = if (product == null) this else Recognition(code, product = product)

    /** This recognition (of the photo), completed with what only [earlier] (the preview) had seen. */
    fun completedBy(earlier: Recognition) = Recognition(
        code ?: earlier.code, IconScores.gather(earlier.icons, icons), name ?: earlier.name, quantity ?: earlier.quantity,
        product ?: earlier.product,
    ).settled()

    /** Icons to offer: what the pictures looked like, in the order seen, and what the box says it holds. */
    val offeredIcons: List<String>
        get() = (listOfNotNull(product?.iconKey) + icons.map { it.key } + listOfNotNull(quantity?.iconKey)).distinct()

    /** The icon chosen in advance, if one is reliable enough. */
    val chosenIcon: String?
        get() = product?.iconKey ?: quantity?.iconKey ?: icons.maxByOrNull { it.score }?.takeIf { it.score >= IconScores.LIKELY }?.key
}

/**
 * What the live camera has found so far, built up from one picture after the other without flickering: a
 * picture where a reader finds nothing erases nothing, a name must be sure or read twice in a row, and every icon
 * seen is kept. All of that gives way to a product found in a database, which nothing suggested later joins.
 */
data class LiveFindings(
    val found: Recognition = Recognition(), private val lastName: String? = null,
    /** Products of the database that the words read may name, for the user to choose from. */
    val suggestions: List<Product> = emptyList(),
    /** Values of the codes the user removed: not taken again during this try. */
    val refused: Set<String> = emptySet(),
) {
    /** The user says which product it is: that identifies the item as a code would. */
    fun picked(product: Product) = LiveFindings(Recognition(found.code, product = product), refused = refused)

    /** A box carries several codes: one unknown to the database does not erase a product already found. */
    fun withCode(code: ScannedCode, product: Product? = null) = when {
        code.value in refused -> this
        product != null -> LiveFindings(Recognition(code, product = product), refused = refused)
        found.product != null -> this
        else -> copy(found = found.copy(code = code))
    }

    /** Drops the code, and the product it had found; one the user chose by its name stays. */
    fun withoutCode() = copy(
        found = found.copy(code = null, product = found.product?.takeIf { !it.byCode }),
        refused = refused + listOfNotNull(found.code?.value),
    )

    /** Icons pile up for as long as the camera reads. */
    fun withIcons(seen: List<IconGuess>) =
        if (found.product != null) this else copy(found = found.copy(icons = IconScores.gather(found.icons, seen)))

    fun withWords(words: List<OcrWord>, matches: List<Product> = emptyList()): LiveFindings {
        if (found.product != null) return this
        val read = BoxGuess.name(words)
        val sure = BoxGuess.name(words, BoxGuess.SURE_NAME_CONFIDENCE)
        val name = when {
            read != null && read.equals(lastName, ignoreCase = true) -> read
            found.name == null -> sure
            else -> found.name
        }
        return copy(
            found = found.copy(name = name, quantity = BoxGuess.quantity(words) ?: found.quantity),
            lastName = read ?: lastName, suggestions = matches.ifEmpty { suggestions },
        )
    }
}
