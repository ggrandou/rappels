package net.grandou.rappels.recognize

import net.grandou.rappels.ocr.PackQuantity

/** A product found in a database from the code read on it: exact, so preferred to what the pictures suggest. */
data class Product(val name: String, val quantity: PackQuantity?, val iconKey: String)

/** Looks a code up in a database. Stateless: usable from any thread. */
fun interface ProductEngine {
    fun find(code: ScannedCode): Product?
}

/**
 * The lines of the drug database extract (scripts/build_bdpm.py): CIP13, name, form, amount per box, unit,
 * 1 if the amount is reliable. The CIP13 is the number of the box's barcode, and of the GTIN in its Datamatrix.
 */
object DrugEntry {
    fun cip13(code: String): String? = code.takeIf { c -> c.length == 13 && c.all { it in '0'..'9' } }

    fun product(line: String): Product? {
        val fields = line.split('\t')
        if (fields.size != 6) return null
        val (_, fullName, form, amount, unit) = fields
        // "DOLIPRANE 1000 mg, comprimé": the form goes to the unit and the drawing
        val name = fullName.substringBefore(", ").trim().ifEmpty { return null }
        val count = amount.toIntOrNull()?.takeIf { it >= 2 && unit.isNotEmpty() }
        return Product(name, count?.let { PackQuantity(it, unit, approximate = fields[5] != "1") }, icon(form))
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
