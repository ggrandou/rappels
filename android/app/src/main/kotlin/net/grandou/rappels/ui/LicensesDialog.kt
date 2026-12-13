package net.grandou.rappels.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import net.grandou.rappels.R

private const val FOLDER = "licenses"

/**
 * The licence and copyright texts embedded in this build (assets/licenses, each starting with its title): those
 * of an engine are only there when it is built in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesDialog(onDismiss: () -> Unit) {
    val assets = LocalContext.current.assets
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val titles = remember {
        assets.list(FOLDER).orEmpty().associateWith { file ->
            assets.open("$FOLDER/$file").bufferedReader().use { it.readLine().orEmpty() }
        }.toList().sortedBy { it.second.lowercase() }
    }
    val back = { if (open == null) onDismiss() else open = null }

    Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Licences") },
                        navigationIcon = { IconButton(onClick = back) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Retour") } },
                    )
                },
            ) { padding ->
                val file = open
                if (file == null) {
                    LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                        items(titles) { (name, title) ->
                            Text(
                                title,
                                Modifier.fillMaxWidth().clickable(role = Role.Button) { open = name }
                                    .heightIn(min = 56.dp).wrapContentHeight().padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            HorizontalDivider()
                        }
                    }
                } else {
                    // Line by line: some of these texts are very long
                    val lines = remember(file) { assets.open("$FOLDER/$file").bufferedReader().use { it.readLines() } }
                    LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                        items(lines) { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
