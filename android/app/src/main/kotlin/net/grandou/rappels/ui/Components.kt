package net.grandou.rappels.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.grandou.rappels.R

/** Circle with the item's icon, or its initial when none is chosen. Decorative: the name is always next to it. */
@Composable
fun Avatar(name: String, icon: String?, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        val drawing = findItemIcon(icon)
        if (drawing != null) {
            Icon(painterResource(drawing.res), contentDescription = null, Modifier.size(size * 0.58f), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        } else Text(
            name.trim().firstOrNull()?.uppercase() ?: "•",
            style = if (size >= 64.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/** Small rounded label with an optional icon. The meaning is always in the text, never in the color alone. */
@Composable
fun Pill(text: String, container: Color, content: Color, @DrawableRes icon: Int? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(container).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(16.dp), tint = content)
        Text(text, style = MaterialTheme.typography.labelMedium, color = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

/**
 * Full form screen: title bar with back button, scrolling content and a sticky save button.
 * With [dirty] (something was changed), leaving by the back button or gesture asks before dropping the changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormScaffold(
    title: String,
    onBack: () -> Unit,
    saveLabel: String,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    scrollKey: Any? = null,
    hint: String? = null,
    dirty: Boolean = false,
    content: @Composable () -> Unit,
) {
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = dirty) { confirmLeave = true }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Abandonner les modifications ?") },
            text = { Text("Ce que vous avez saisi ne sera pas enregistré.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; onBack() }) { Text("Abandonner") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Continuer à modifier") } },
        )
    }
    // A new step of a wizard starts at its top, not where the previous one was scrolled
    val scroll = rememberScrollState()
    var shownKey by remember { mutableStateOf(scrollKey) }
    LaunchedEffect(scrollKey) { if (scrollKey != shownKey) { shownKey = scrollKey; scroll.scrollTo(0) } }
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = { if (dirty) confirmLeave = true else onBack() }) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Retour") } },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
              Column {
                // Why the button is greyed, always in view above it
                if (hint != null) Text(
                    hint, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onSave, enabled = saveEnabled,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).heightIn(min = 48.dp),
                ) { Text(saveLabel) }
              }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(PaddingValues(16.dp)),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) { content() }
    }
}


/**
 * A number field with "−" and "+" buttons. [value] is the text typed (blank allowed: "+" then starts from [min]).
 * [integer]: digits only; otherwise a French decimal, moved by [step] (half a unit when it already has a fraction).
 * "−" stops at [min].
 */
@Composable
fun Stepper(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
    integer: Boolean = false, min: Double = 0.0, suffix: String = "", support: String? = null,
) {
    val q = parseDecimal(value)
    val step = if (!integer && q != null && q % 1.0 != 0.0) 0.5 else 1.0
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        FilledTonalIconButton(
            { onChange(formatQuantity(maxOf(min, (q ?: min) - step))) }, Modifier.padding(top = 4.dp).size(48.dp).semantics { contentDescription = "Moins, $label" },
            enabled = q == null || q > min,
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        OutlinedTextField(
            value, { onChange(if (integer) it.filter(Char::isDigit) else it) }, Modifier.weight(1f), label = { Text(label) }, singleLine = true,
            suffix = if (suffix.isNotEmpty()) ({ Text(suffix) }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal),
            supportingText = support?.let { { Text(it) } },
            isError = value.isNotBlank() && q == null,
        )
        FilledTonalIconButton(
            { onChange(formatQuantity(if (q == null) maxOf(min, 1.0) else q + step)) }, Modifier.padding(top = 4.dp).size(48.dp).semantics { contentDescription = "Plus, $label" },
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}
