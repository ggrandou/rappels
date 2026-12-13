package net.grandou.rappels.recognize

import android.content.Context
import android.content.res.AssetManager
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import net.grandou.rappels.ocr.OcrWord
import org.json.JSONObject

private const val DATA = "bdpm/presentations.tsv"

/** The drug database engine of this build: the French public drug database (BDPM), embedded in assets. */
fun newProductEngine(context: Context): ProductEngine? = DrugDatabase(context.applicationContext.assets)

private class DrugDatabase(private val assets: AssetManager) : ProductEngine {
    // One small file sorted by CIP13, read up to the box looked for: a code is rarely looked up
    override fun find(code: ScannedCode): Product? = DrugEntry.cip13(code.value)?.let { cip ->
        assets.open(DATA).bufferedReader().useLines { lines ->
            lines.firstOrNull { it.startsWith(cip) }?.let(DrugEntry::product)?.copy(byCode = true)
        }
    }

    override fun search(text: String): List<Product> = index(assets).search(text)

    override fun match(words: List<OcrWord>): List<Product> = index(assets).match(words)

    private companion object {
        private var loaded: DrugIndex? = null

        /** Searching by text needs the whole file: it is loaded at the first search and kept. */
        @Synchronized
        fun index(assets: AssetManager): DrugIndex =
            loaded ?: DrugIndex(assets.open(DATA).bufferedReader().readLines().asSequence()).also { loaded = it }
    }
}

/** Date and source of the embedded extract; the licence asks for both. */
fun productEngineVersion(context: Context): String? = runCatching {
    val version = JSONObject(context.assets.open("bdpm/version.json").bufferedReader().use { it.readText() })
    val date = LocalDate.parse(version.getString("date")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    "Données du $date (${version.getInt("presentations")} boîtes)\nSource : ANSM, HAS, Assurance Maladie (Licence Ouverte)"
}.getOrNull()
