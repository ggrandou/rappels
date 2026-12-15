package net.grandou.rappels.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import net.grandou.rappels.Settings

/** "30 minutes", "1 h", "1 h 30". */
fun formatSnooze(minutes: Int): String = when {
    minutes < 60 -> "$minutes minutes"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${"%02d".format(minutes % 60)}"
}

/** Choice of how long "Reporter" postpones a reminder, opened from "Plus". Applies to the next answer. */
@Composable
fun SnoozeScreen(current: Int, onChoice: (Int) -> Unit, onBack: () -> Unit) {
    // A value outside the list (never written by the app) is still shown as chosen
    val choices = (Settings.SNOOZE_CHOICES + current).distinct().sorted()
    SubScreen("Durée du report", onBack) {
        Text(
            "Le bouton « Reporter » d'un rappel le repousse de cette durée.",
            Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.selectableGroup()) {
            choices.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .selectable(selected = m == current, onClick = { onChoice(m) }, role = Role.RadioButton)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = m == current, onClick = null)
                    Text(formatSnooze(m), Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}
