package net.grandou.rappels.ui

import kotlin.math.ceil
import kotlin.math.floor
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.StockMode

// How the stock of an item reads: pure, French, tested on the JVM. The stock itself is one number (sum of the
// movements, in the item's unit); boxes are derived from it, so nothing can disagree.

/**
 * The stock as shown to the user. [main] is the headline ("3 boîtes"), [detail] what is under it, if anything
 * ("dont 1 entamée (14 comprimés) · 74 comprimés en tout"), [line] the short form for lists.
 */
data class StockText(val main: String, val detail: String?, val line: String)

private const val EPSILON = 1e-9
private val FEMININE_EXCEPTIONS = setOf("sachet", "flacon", "tube", "pot", "paquet", "sac", "lot")

private fun isFeminine(name: String): Boolean {
    val n = name.trim().lowercase()
    return n.endsWith("e") && n !in FEMININE_EXCEPTIONS
}

private fun agree(name: String, participle: String) = if (isFeminine(name)) participle + "e" else participle

private fun opened(packaging: String) = agree(packaging, "entamé")

private fun article(unit: String) = if (isFeminine(unit)) "une" else "un"

/** Label of the button on the stock card: "Retirer un tube du stock". It does not say the container is finished. */
fun removeLabel(unit: String): String {
    val u = unit.trim().ifEmpty { "contenant" }
    return "Retirer ${article(u)} $u du stock"
}

/** What the bar says once it is done: "Un tube retiré du stock". */
fun removedText(unit: String): String {
    val u = unit.trim().ifEmpty { "contenant" }
    return "${article(u).replaceFirstChar { it.uppercase() }} $u ${agree(u, "retiré")} du stock"
}

/** What "finished" talks about: the unit itself when counting containers, else the box ("flacon", "boîte"). */
fun containerName(item: Item): String =
    if (item.stockMode == StockMode.CONTAINERS) item.unit else item.packaging?.trim().orEmpty().ifEmpty { "boîte" }

/** Label of the tick on a card: "Tube terminé", "Boîte terminée". */
fun finishedTag(unit: String): String {
    val u = unit.trim().ifEmpty { "contenant" }
    return "${u.replaceFirstChar { it.uppercase() }} ${agree(u, "terminé")}"
}

fun stockText(item: Item, stock: Double): StockText {
    val total = formatWithUnit(stock, item.unit)
    val lot = item.unitsPerPackage
    if (item.stockMode == StockMode.CONTAINERS || lot == null || lot <= 1.0 || stock <= EPSILON) {
        return StockText(total, null, total)
    }
    val name = item.packaging?.trim().orEmpty().ifEmpty { "lot" }
    val full = floor(stock / lot + EPSILON)
    val rest = stock - full * lot
    val hasOpened = rest > EPSILON
    val boxes = ceil(stock / lot - EPSILON)
    val boxesText = formatWithUnit(boxes, name)
    val inTotal = "$total en tout"
    if (!hasOpened) return StockText(boxesText, inTotal, "$boxesText · $total")
    val restText = formatWithUnit(rest, item.unit)
    // Only the open one is left: say it directly, no "dont 1 entamée" about the whole stock
    if (boxes <= 1.0) {
        val head = "${formatWithUnit(1.0, name)} ${opened(name)}"
        return StockText(head, restText, "$head · $restText")
    }
    return StockText(boxesText, "dont 1 ${opened(name)} ($restText) · $inTotal", "$boxesText · $total")
}
