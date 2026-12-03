package net.grandou.rappels.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import net.grandou.rappels.Settings
import net.grandou.rappels.recognize.Engine
import net.grandou.rappels.recognize.codeEngineVersion
import net.grandou.rappels.recognize.productEngineVersion
import net.grandou.rappels.recognize.textEngineVersion
import net.grandou.rappels.recognize.visionEngineVersion

/** "Avancé": the recognition engines used when adding from a photo, each of which can be turned off. */
@Composable
fun AdvancedScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { Settings(context) }
    var disabled by remember { mutableStateOf(settings.disabledEngines) }
    val versions = remember {
        mapOf(Engine.BARCODE to codeEngineVersion(), Engine.DRUGS to productEngineVersion(context), Engine.VISION to visionEngineVersion(context), Engine.OCR to textEngineVersion())
    }

    SubScreen("Avancé", onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Ajout par photo")
            Text("Chaque moteur travaille sur le téléphone, sans réseau.", style = MaterialTheme.typography.bodyMedium)
            Engine.entries.forEach { e ->
                if (e.built) {
                    val blocked = "Sans effet tant que les codes-barres sont coupés".takeIf { e == Engine.DRUGS && Engine.BARCODE.key in disabled }
                    SwitchRow(e.label, listOfNotNull(e.detail, blocked, versions[e]).joinToString("\n"), e.key !in disabled) { on ->
                        disabled = if (on) disabled - e.key else disabled + e.key
                        settings.disabledEngines = disabled
                    }
                } else {
                    Column {
                        Text(e.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Absent de cette version de l'application.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (Engine.active(disabled).isEmpty()) {
                Text("Sans aucun moteur, « Ajouter avec une photo » n'est plus proposé.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
