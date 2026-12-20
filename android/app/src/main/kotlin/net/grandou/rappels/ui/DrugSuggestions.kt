package net.grandou.rappels.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import net.grandou.rappels.recognize.Product
import net.grandou.rappels.recognize.newProductEngine

private const val SHOWN = 5

/** The products of the database matching what is being typed; none when [text] is null. */
@Composable
fun searchProducts(text: String?): List<Product> {
    val context = LocalContext.current
    val engine = remember { newProductEngine(context) }
    val found by produceState(emptyList<Product>(), text) {
        value = if (text == null || engine == null) emptyList() else {
            delay(250) // not at every letter
            withContext(Dispatchers.Default) { runCatching { engine.search(text) }.getOrDefault(emptyList()) }
        }
    }
    return if (text == null) emptyList() else found
}

/** The first [products], to touch to choose one. */
@Composable
fun ProductChoices(products: List<Product>, onPick: (Product) -> Unit) {
    if (products.isEmpty()) return
    Column {
        Text("Dans la base des médicaments", style = MaterialTheme.typography.titleSmall)
        products.take(SHOWN).forEach { p ->
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(p) }.heightIn(min = 48.dp).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(readableName(p.name), style = MaterialTheme.typography.bodyLarge)
                val detail = listOfNotNull(p.form.ifEmpty { null }, p.quantity?.takeIf { !it.container }?.let { "${formatWithUnit(it.amount.toDouble(), it.unit)} par boîte" })
                if (detail.isNotEmpty()) {
                    Text(
                        detail.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider()
        }
        val more = products.size - SHOWN
        if (more > 0) {
            Text(
                "$more autres : précisez le nom (par exemple « 500 » ou « gélule »).",
                Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "ACICLOVIR ARROW 5 %" read as "Aciclovir Arrow 5 %": long words in capitals only; short ones (LP, EG) are initials. */
internal fun readableName(name: String): String = name.split(" ").joinToString(" ") { w ->
    if (w.length > 3 && w.all { it.isLetter() && it.isUpperCase() }) w.lowercase().replaceFirstChar { it.uppercase() } else w
}
