package net.grandou.rappels.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.grandou.rappels.R
import net.grandou.rappels.data.Item

/** "Plus" > "Rappels supprimés": bring one back, or erase it for good with its history. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeletedScreen(
    deleted: List<Item>, stats: Map<Long, IntakeStats>, withHistory: Set<Long>,
    onRecover: (Item) -> Unit, onDelete: (Item) -> Unit, onBack: () -> Unit,
) {
    var chosenId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val chosen = deleted.firstOrNull { it.id == chosenId }
    if (chosen != null && !confirmDelete) {
        val hasHistory = chosen.id in withHistory
        AlertDialog(
            onDismissRequest = { chosenId = null },
            title = { Text(chosen.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(intakeText(stats[chosen.id]))
                    ChoiceButton(R.drawable.ic_restore_from_trash, "Récupérer", "Revient sans rythme : à ajouter ensuite.", ChoiceStyle.NORMAL) {
                        chosenId = null
                        onRecover(chosen)
                    }
                    ChoiceButton(
                        R.drawable.ic_delete_forever, "Supprimer définitivement",
                        if (hasHistory) "Efface aussi l'historique et le stock. Irréversible." else "Efface tout. Irréversible.",
                        ChoiceStyle.ERASE,
                    ) { confirmDelete = true }
                }
            },
            confirmButton = { CancelButton { chosenId = null } },
        )
    }
    if (chosen != null && confirmDelete) {
        ConfirmDeleteDialog(
            chosen.name, erase = true, hasHistory = chosen.id in withHistory,
            onConfirm = { confirmDelete = false; chosenId = null; onDelete(chosen) },
            onCancel = { confirmDelete = false },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rappels supprimés") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Retour") } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (deleted.isEmpty()) {
                item { Text("Aucun rappel supprimé.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(deleted, key = { it.id }) { DeletedRow(it, stats[it.id]) { chosenId = it.id } }
        }
    }
}

/** "Fait 12 fois, du 03/11/2026 au 29/11/2026". */
private fun intakeText(s: IntakeStats?): String = when {
    s == null -> "Aucune prise enregistrée"
    s.count == 1 -> "Fait 1 fois, le ${formatDate(s.first)}"
    s.first == s.last -> "Fait ${s.count} fois, le ${formatDate(s.first)}"
    else -> "Fait ${s.count} fois, du ${formatDate(s.first)} au ${formatDate(s.last)}"
}

@Composable
private fun DeletedRow(item: Item, stats: IntakeStats?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(item.name, item.icon)
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(intakeText(stats), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
