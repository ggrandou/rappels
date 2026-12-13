package net.grandou.rappels.ui

import net.grandou.rappels.recognize.productEngineVersion
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalUriHandler

private const val SOURCE_URL = "https://github.com/ggrandou/rappels"
private const val PRIVACY_URL = "https://ggrandou.github.io/rappels/confidentialite"
private const val CONTACT = "gilles.apps@grandou.net"

/** "À propos" (About) screen: presentation, data, license. Provisional texts, to be reviewed with the Play listing. */
@Composable
fun AboutScreen(appVersion: String, onBack: () -> Unit) {
    SubScreen("À propos", onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("T'as pensé à ?", style = MaterialTheme.typography.titleLarge)
            Text("Version $appVersion", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Des rappels qui demandent si c'est fait, et qui surveillent ce qui s'épuise.")

            SectionTitle("Avertissement")
            Text(
                "Si l'application est utilisée pour des rappels de médicaments, gardez à l'esprit qu'elle n'est pas un dispositif médical. " +
                    "Elle ne donne aucun conseil : elle ne vérifie ni les doses, " +
                    "ni les interactions, ni les contre-indications, et ne remplace ni votre médecin ni votre pharmacien. " +
                    "Elle vous rappelle ce que vous avez vous-même programmé.",
            )

            SectionTitle("Vos données")
            Text("Tout reste sur ce téléphone : pas d'accès à internet, pas de compte, pas d'analytique.")
            // The browser opens the pages: the app itself has no network access. Nothing happens without a browser.
            val uriHandler = LocalUriHandler.current
            OutlinedButton(onClick = { runCatching { uriHandler.openUri(PRIVACY_URL) } }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Politique de confidentialité")
            }
            SectionTitle("Licence")
            Text("© 2026 Gilles Grandou")
            Text("Logiciel libre, gratuit et sans publicité, sous licence GNU GPL version 3 ou ultérieure, sans aucune garantie.")
            Text("Contact : $CONTACT")
            OutlinedButton(onClick = { runCatching { uriHandler.openUri(SOURCE_URL) } }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Code source")
            }
            Text(SOURCE_URL.removePrefix("https://"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Icônes : Material Design Icons (Pictogrammers), licence Apache 2.0.")
            Text(
                "Reconnaissance des photos, entièrement sur le téléphone : Tesseract (Apache 2.0), ZXing (Apache 2.0), " +
                    "ONNX Runtime (MIT, Microsoft) et le modèle TinyCLIP (MIT, Microsoft).",
            )
            var licenses by rememberSaveable { mutableStateOf(false) }
            OutlinedButton(onClick = { licenses = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Textes des licences")
            }
            if (licenses) LicensesDialog { licenses = false }
            val context = LocalContext.current
            remember { productEngineVersion(context) }?.let { Text("Base de données publique des médicaments. $it") }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}
