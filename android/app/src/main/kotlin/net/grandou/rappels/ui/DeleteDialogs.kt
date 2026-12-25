package net.grandou.rappels.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import net.grandou.rappels.R

// The pieces of the dialogs that delete (or recover) a reminder, from its page and from "Rappels supprimés".

/** How much a [ChoiceButton] stands out: the usual action, a deletion that can be taken back, one that cannot. */
enum class ChoiceStyle { NORMAL, DANGER, ERASE }

/** A wide button with its icon, and what it does written in it. */
@Composable
fun ChoiceButton(icon: Int, title: String, detail: String, style: ChoiceStyle, enabled: Boolean = true, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val content: @Composable RowScope.() -> Unit = {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
    val modifier = Modifier.fillMaxWidth()
    val shape = RoundedCornerShape(16.dp)
    val padding = PaddingValues(16.dp, 12.dp)
    if (style == ChoiceStyle.DANGER) {
        OutlinedButton(
            onClick, modifier, enabled, shape, ButtonDefaults.outlinedButtonColors(contentColor = c.error),
            border = BorderStroke(1.dp, if (enabled) c.error else c.outlineVariant), contentPadding = padding, content = content,
        )
    } else {
        val colors = if (style == ChoiceStyle.ERASE) ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onError)
            else ButtonDefaults.buttonColors()
        Button(onClick, modifier, enabled, shape, colors, contentPadding = padding, content = content)
    }
}

/** "Annuler" of these dialogs: as wide and as visible as the choices it backs out of. */
@Composable
fun CancelButton(onClick: () -> Unit) {
    FilledTonalButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(painterResource(R.drawable.ic_close), contentDescription = null, Modifier.size(20.dp))
        Text("Annuler", Modifier.padding(start = 8.dp))
    }
}

/** The last word before a deletion: [erase] for good, or keeping the history. */
@Composable
fun ConfirmDeleteDialog(name: String, erase: Boolean, hasHistory: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val c = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (erase) "Tout effacer ?" else "Confirmer la suppression ?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    when {
                        !erase -> "« $name » quittera la liste. Son historique sera gardé."
                        hasHistory -> "« $name », son historique et son stock seront effacés. Cette action est irréversible."
                        else -> "« $name » sera effacé. Cette action est irréversible."
                    },
                )
                Button(
                    onConfirm, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onError),
                ) {
                    Icon(painterResource(if (erase) R.drawable.ic_delete_forever else R.drawable.ic_delete), contentDescription = null, Modifier.size(20.dp))
                    Text(if (erase) "Oui, tout effacer" else "Oui, supprimer", Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = { CancelButton(onCancel) },
    )
}
