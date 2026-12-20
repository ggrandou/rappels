package net.grandou.rappels.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import net.grandou.rappels.R
import androidx.compose.material3.OutlinedTextField
import java.text.Normalizer

/** Form row showing the current icon; opens the library. */
@Composable
internal fun IconField(name: String, icon: String?, onChange: (String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClickLabel = "Choisir une icône") { open = true },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Avatar(name, icon)
        Column(Modifier.weight(1f)) {
            Text("Icône", style = MaterialTheme.typography.bodyLarge)
            Text(findItemIcon(icon)?.label ?: "Initiale du nom", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = c.onSurfaceVariant)
    }
    if (open) IconPicker(name, icon, onPick = { onChange(it); open = false }, onDismiss = { open = false })
}

/** Full-screen grid of the library, by category. Every drawing is captioned. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IconPicker(name: String, selected: String?, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val wanted = plain(query)
    val found = if (wanted.isEmpty()) emptyList() else ICON_LIBRARY.flatMap { it.icons.toList() }.filter { wanted in plain(it.label) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        MatchSystemBars()
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Choisir une icône") },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Fermer") } },
                )
            },
        ) { padding ->
            LazyVerticalGrid(
                GridCells.Adaptive(88.dp), Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val chosen = findItemIcon(selected) == null
                    Row(
                        Modifier.fillMaxWidth().choice(chosen) { onPick(null) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Avatar(name, null)
                        Text("Initiale du nom", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth().padding(top = 4.dp), singleLine = true,
                        label = { Text("Rechercher une icône") },
                    )
                }
                if (wanted.isNotEmpty()) {
                    if (found.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("Aucune icône ne correspond.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                    items(found, key = { it.key }) { IconCell(it, name, selected, onPick) }
                } else {
                    ICON_LIBRARY.sortedBy { categoryRank(it.title) }.forEach { category ->
                        item(key = category.title, span = { GridItemSpan(maxLineSpan) }) {
                            SectionTitle(category.title, Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() })
                        }
                        items(category.icons.toList(), key = { it.key }) { IconCell(it, name, selected, onPick) }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconCell(i: ItemIcon, name: String, selected: String?, onPick: (String?) -> Unit) {
    Column(
        Modifier.choice(i.key == selected) { onPick(i.key) }.padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Avatar(name, i.key)
        Text(i.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, minLines = 2)
    }
}

/** Everyday objects first: the library is not a medication one. Unknown titles go last. */
private val CATEGORY_ORDER = listOf(
    "Appareils et maison", "Animaux", "Aliments et boissons", "Plantes et extérieur", "Véhicules",
    "Santé et soins", "Médicaments", "Divers",
)

private fun categoryRank(title: String) = CATEGORY_ORDER.indexOf(title).let { if (it < 0) CATEGORY_ORDER.size else it }

/** Lower case without accents, to search by what is typed. */
private fun plain(s: String) = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** A dialog has its own window: without this, light system bar icons stay on the light background. */
@Composable
internal fun MatchSystemBars() {
    val view = LocalView.current
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

/** A selectable cell: the current choice is framed (and announced as selected). */
@Composable
internal fun Modifier.choice(selected: Boolean, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(16.dp)
    return clip(shape)
        .border(BorderStroke(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent), shape)
        .selectable(selected, role = Role.RadioButton, onClick = onClick)
}
