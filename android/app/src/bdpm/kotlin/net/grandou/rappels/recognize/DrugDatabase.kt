package net.grandou.rappels.recognize

import android.content.Context
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.json.JSONObject

private const val DATA = "bdpm/presentations.tsv"

/** The drug database engine of this build: the French public drug database (BDPM), embedded in assets. */
fun newProductEngine(context: Context): ProductEngine? {
    val assets = context.applicationContext.assets
    // One small file sorted by CIP13, read up to the box looked for: a code is rarely looked up
    return ProductEngine { code ->
        DrugEntry.cip13(code.value)?.let { cip ->
            assets.open(DATA).bufferedReader().useLines { lines ->
                lines.firstOrNull { it.startsWith(cip) }?.let(DrugEntry::product)
            }
        }
    }
}

/** Date and source of the embedded extract; the licence asks for both. */
fun productEngineVersion(context: Context): String? = runCatching {
    val version = JSONObject(context.assets.open("bdpm/version.json").bufferedReader().use { it.readText() })
    val date = LocalDate.parse(version.getString("date")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    "Données du $date (${version.getInt("presentations")} boîtes)\nSource : ANSM, HAS, Assurance Maladie (Licence Ouverte)"
}.getOrNull()
