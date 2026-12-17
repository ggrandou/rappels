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

/** "entamé" or "entamée", following the lot's name: names ending in "e" are taken as feminine ("boîte", "plaquette"). */
private fun opened(packaging: String): String {
    val p = packaging.trim().lowercase()
    return if (p.endsWith("e") && p !in FEMININE_EXCEPTIONS) "entamée" else "entamé"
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
