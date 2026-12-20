package net.grandou.rappels.recognize

import net.grandou.rappels.ocr.OcrWord
import net.grandou.rappels.ocr.PackQuantity

/**
 * A product of a database: preferred to what the pictures suggest. It is identified for sure when found [byCode];
 * found by name or read words, it is only a proposal until the user chooses it.
 */
data class Product(
    val name: String, val quantity: PackQuantity?, val iconKey: String, val form: String = "", val byCode: Boolean = false,
)

/** Searches a database. Usable from any thread; [search] and [match] may be slow the first time. */
interface ProductEngine {
    fun find(code: ScannedCode): Product?
    /** What the user typed, see [DrugIndex.search]. */
    fun search(text: String): List<Product>
    /** The words read on a picture, see [DrugIndex.match]. */
    fun match(words: List<OcrWord>): List<Product>
}

/**
 * The lines of the drug database extract (scripts/build_bdpm.py): CIP13, name, form, amount per box, unit,
 * 1 if the amount is reliable, and (optional) the container counted instead of the amount: "tube", "flacon", "pot". The CIP13 is the number of the box's barcode, and of the GTIN in its Datamatrix.
 */
object DrugEntry {
    fun cip13(code: String): String? = code.takeIf { c -> c.length == 13 && c.all { it in '0'..'9' } }

    fun product(line: String): Product? {
        val fields = line.split('\t')
        if (fields.size != 6 && fields.size != 7) return null
        val (_, fullName, form, amount, unit) = fields
        val container = fields.getOrNull(6).orEmpty()
        // "DOLIPRANE 1000 mg, comprimé": the form goes to the unit and the drawing
        val name = fullName.substringBefore(", ").trim().ifEmpty { return null }
        val count = amount.toIntOrNull()?.takeIf { it >= 2 && unit.isNotEmpty() }
        // A cream or drops cannot be counted by the gram or the ml: one container per box is what is counted
        val quantity = if (container.isNotEmpty()) {
            PackQuantity(1, container, container = true, content = count?.let { PackQuantity(it, unit, approximate = true) })
        } else count?.let { PackQuantity(it, unit, approximate = fields[5] != "1") }
        return Product(name, quantity, icon(form), form)
    }

    /** The drawing of a pharmaceutical form; the first match wins. */
    private val FORMS = listOf(
        "suppositoire" to "suppository", "collyre" to "eyedropper", "sachet" to "sachet", "gélule" to "capsule",
        "capsule" to "capsule", "comprimé" to "tablet", "inhal" to "inhaler", "pulvérisation" to "spray",
        "transdermique" to "patch", "emplâtre" to "patch", "gouttes" to "drops", "injectable" to "syringe",
        "perfusion" to "syringe", "sirop" to "liquid", "buvable" to "liquid", "crème" to "tube", "pommade" to "tube",
        "gel" to "tube",
    )

    fun icon(form: String): String = form.lowercase().let { f -> FORMS.firstOrNull { it.first in f }?.second ?: "medication" }
}
