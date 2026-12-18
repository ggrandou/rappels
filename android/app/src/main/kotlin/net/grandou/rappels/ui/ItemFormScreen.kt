package net.grandou.rappels.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.grandou.rappels.R
import net.grandou.rappels.Settings
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.StockMode
import net.grandou.rappels.lists.NewReminder
import net.grandou.rappels.lists.ReminderMatch
import net.grandou.rappels.lists.reminderLists
import net.grandou.rappels.ocr.PackQuantity
import net.grandou.rappels.recognize.Engine

private val UNIT_SUGGESTIONS = listOf("unité", "dose", "pièce", "paire", "ml", "g")
private val PACKAGING_SUGGESTIONS = listOf("boîte", "plaquette", "sachet", "paquet", "sac")
private val CONTAINER_SUGGESTIONS = listOf("tube", "flacon", "pot", "boîte", "sachet", "bouteille")
/** Alert threshold proposed for containers: "2" warns when only one is left. */
private const val CONTAINER_THRESHOLD = "2"

/** Steps of the creation wizard, in order. Stock-related steps are skipped when stock is not tracked. */
private enum class ItemStep(val title: String, val question: String) {
    NAME("Nom", "Que voulez-vous ne pas oublier ?"),
    UNIT("Unité", "Comment compter ?"),
    STOCK("Stock", "Voulez-vous suivre le stock ?"),
    PACKAGING("Lots", "Comment est-ce conditionné ?"),
    ALERT("Alerte", "Quand faut-il vous prévenir ?"),
}

/**
 * Creation or edition of an item. Generic: a name, a unit, and optionally stock tracking.
 * Creation is a step-by-step wizard (one question per screen); edition shows every field at once.
 * On creation, the current stock is entered here; afterwards it is managed from the detail screen.
 */
@Composable
fun ItemFormScreen(
    existing: Item?, onBack: () -> Unit, onSave: (Item, Double?) -> Unit,
    existingNames: Set<String> = emptySet(), onCreateList: (List<NewReminder>) -> Unit = {},
) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var icon by rememberSaveable { mutableStateOf(existing?.icon) }
    var containers by rememberSaveable { mutableStateOf(existing?.stockMode == StockMode.CONTAINERS) }
    var unit by rememberSaveable { mutableStateOf(existing?.unit ?: "unité") }
    var trackStock by rememberSaveable { mutableStateOf(existing?.trackStock ?: true) }
    var stock by rememberSaveable { mutableStateOf("") }
    var packaging by rememberSaveable { mutableStateOf(existing?.packaging ?: "") }
    var perPackage by rememberSaveable { mutableStateOf(existing?.unitsPerPackage?.let(::formatQuantity) ?: "") }
    var thresholdDays by rememberSaveable { mutableStateOf((existing?.thresholdDays ?: 7).toString()) }
    var thresholdUnits by rememberSaveable { mutableStateOf(existing?.thresholdUnits?.let(::formatQuantity) ?: "") }
    var reference by rememberSaveable { mutableStateOf(existing?.reference) }
    var stepIndex by rememberSaveable { mutableStateOf(0) }
    var typing by rememberSaveable { mutableStateOf(false) } // the name is being typed: the database may complete it
    val context = LocalContext.current
    // Read when the form opens: "Plus" > "Avancé" cannot be reached from it
    val engines = remember { Engine.active(Settings(context).disabledEngines) }
    val searchable = existing == null && Engine.DRUGS in engines
    val lists = remember { if (existing == null && Engine.LISTS in engines) reminderLists() else emptyList() }
    var openList by rememberSaveable { mutableStateOf<String?>(null) }
    // What the last photo or database product put in the fields
    var filledName by rememberSaveable { mutableStateOf<String?>(null) }
    var filledIcon by rememberSaveable { mutableStateOf<String?>(null) }
    var filledUnit by rememberSaveable { mutableStateOf<String?>(null) }
    var filledPerPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var filledPackaging by rememberSaveable { mutableStateOf<String?>(null) }

    /** Switching how the stock is counted moves the unit and the alert threshold to what suits the new way, if untouched. */
    fun chooseMode(toContainers: Boolean) {
        if (toContainers == containers) return
        containers = toContainers
        if (toContainers) {
            if (unit.trim() in UNIT_SUGGESTIONS) unit = CONTAINER_SUGGESTIONS.first()
            if (thresholdUnits.isBlank()) thresholdUnits = CONTAINER_THRESHOLD
        } else {
            if (unit.trim() in CONTAINER_SUGGESTIONS) unit = UNIT_SUGGESTIONS.first()
            if (thresholdUnits == CONTAINER_THRESHOLD) thresholdUnits = ""
        }
    }

    fun fillFields(newName: String?, newIcon: String?, quantity: PackQuantity?) {
        val amount = quantity?.amount?.toString()
        // A cream or drops are counted by container; a quantity of another kind brings the detail back
        if (quantity != null) chooseMode(quantity.container)
        name = refill(name, filledName, newName, "")
        icon = refill<String?>(icon, filledIcon, newIcon, null)
        unit = refill(unit, filledUnit, quantity?.unit, "unité")
        perPackage = refill(perPackage, filledPerPackage, amount, "")
        // What a product gives is counted per box: say so, instead of leaving the name of the lot empty
        val newPackaging = if (quantity != null && !quantity.container) "boîte" else null
        packaging = refill(packaging, filledPackaging, newPackaging, "")
        filledPackaging = newPackaging
        filledName = newName
        filledIcon = newIcon
        filledUnit = quantity?.unit
        filledPerPackage = amount
    }

    val stockValue = parseDecimal(stock)
    val perPackageValue = parseDecimal(perPackage)
    val daysValue = thresholdDays.trim().toIntOrNull()
    val thresholdUnitsValue = parseDecimal(thresholdUnits)
    val stockOk = stock.isBlank() || stockValue != null
    val packagingOk = containers || perPackage.isBlank() || perPackageValue != null
    val alertOk = (thresholdUnits.isBlank() || thresholdUnitsValue != null) && daysValue != null && daysValue >= 0

    fun build(): Item {
        val base = existing ?: Item(name = "")
        return base.copy(
            name = name.trim(),
            icon = icon,
            unit = unit.trim(),
            trackStock = trackStock,
            stockMode = if (containers) StockMode.CONTAINERS else StockMode.UNITS,
            // A container is the unit itself: no lot inside it
            packaging = packaging.trim().ifEmpty { null }.takeIf { !containers },
            unitsPerPackage = perPackageValue?.takeIf { it > 0 && !containers },
            thresholdDays = daysValue ?: base.thresholdDays,
            thresholdUnits = thresholdUnitsValue?.takeIf { it > 0 },
            reference = reference,
        )
    }

    val nameField = @Composable {
        if (existing == null) PhotoFillButton(onList = { openList = it.key }) { fill ->
            typing = false
            fillFields(fill.name, fill.icon, fill.quantity)
            // Not a visible field: it only ever comes from the last photo used, never from an earlier one
            reference = fill.code?.value
        }
        if (existing == null) SectionTitle("Ajouter manuellement")
        if (existing == null) reference?.let { code ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Code gardé : ${code.take(80)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { reference = null }) { Text("Retirer") }
            }
        }
        NameField(name) { name = it; typing = true }
        ProductChoices(searchProducts(name.takeIf { searchable && typing })) { p ->
            typing = false
            fillFields(p.name, p.iconKey, p.quantity)
            reference = null // the code of an earlier photo may be of another box
        }
        IconField(name, icon) { icon = it }
        ReminderListButtons(ReminderMatch.find(lists, name, listOfNotNull(icon))) { openList = it.key }
        lists.firstOrNull { it.key == openList }?.let { list ->
            ReminderListDialog(list, existingNames, onCreateList) { openList = null }
        }
    }
    val unitField = @Composable {
        ModeField(containers, ::chooseMode)
        UnitField(unit, if (containers) CONTAINER_SUGGESTIONS else UNIT_SUGGESTIONS) { unit = it }
    }
    val stockFields = @Composable {
        SwitchRow("Suivre le stock", "Être prévenu avant d'en manquer", trackStock) { trackStock = it }
        if (trackStock && existing == null) NumberField("Stock actuel", stock, { stock = it }, suffix = unit.trim())
    }
    val packagingFields = @Composable {
        OutlinedTextField(
            packaging, { packaging = it }, Modifier.fillMaxWidth(), label = { Text("Nom d'un lot") }, singleLine = true,
            placeholder = { Text("boîte, sac, paquet…") },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PACKAGING_SUGGESTIONS.forEach { s ->
                FilterChip(selected = packaging.trim() == s, onClick = { packaging = s }, label = { Text(s) })
            }
        }
        NumberField("Quantité par ${packaging.trim().ifEmpty { "lot" }}", perPackage, { perPackage = it }, suffix = unit.trim(),
            support = "Pour ajouter au stock d'un seul geste.")
    }
    val alertFields = @Composable {
        if (containers) NumberField("Prévenir quand il en reste moins de", thresholdUnits, { thresholdUnits = it }, suffix = unit.trim(),
            support = "Avec 2, l'alerte arrive quand il n'en reste qu'un.")
        else OutlinedTextField(
            thresholdDays, { thresholdDays = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(),
            label = { Text("Prévenir quand il reste moins de") }, singleLine = true, suffix = { Text("jours") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            supportingText = { Text("Calculé d'après les rythmes définis.") },
        )
        if (!containers) NumberField("Ou, sans rythme, moins de", thresholdUnits, { thresholdUnits = it }, suffix = unit.trim(),
            support = "Facultatif.")
    }

    if (existing != null) {
        val valid = name.isNotBlank() && unit.isNotBlank() && (!trackStock || (stockOk && packagingOk && alertOk))
        FormScaffold(
            title = "Modifier", onBack = onBack, saveLabel = "Enregistrer", saveEnabled = valid,
            onSave = { onSave(build(), stockValue) },
        ) {
            nameField()
            unitField()
            SwitchRow("Suivre le stock", "Être prévenu avant d'en manquer", trackStock) { trackStock = it }
            if (trackStock) {
                if (!containers) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Conditionnement (facultatif)")
                    packagingFields()
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Alerte")
                    alertFields()
                }
            }
        }
        return
    }

    // Wizard: the steps actually shown depend on whether the stock is tracked.
    val steps = when {
        !trackStock -> listOf(ItemStep.NAME, ItemStep.UNIT, ItemStep.STOCK)
        containers -> ItemStep.entries - ItemStep.PACKAGING
        else -> ItemStep.entries
    }
    val index = stepIndex.coerceIn(0, steps.lastIndex)
    val step = steps[index]
    val last = index == steps.lastIndex
    val stepValid = when (step) {
        ItemStep.NAME -> name.isNotBlank()
        ItemStep.UNIT -> unit.isNotBlank()
        ItemStep.STOCK -> !trackStock || stockOk
        ItemStep.PACKAGING -> packagingOk
        ItemStep.ALERT -> alertOk
    }
    val goBack = { if (index > 0) stepIndex = index - 1 else onBack() }
    BackHandler(onBack = goBack)

    FormScaffold(
        title = "Nouveau rappel", onBack = goBack,
        saveLabel = if (last) "Créer" else "Suivant", saveEnabled = stepValid,
        onSave = { if (last) onSave(build(), stockValue) else stepIndex = index + 1 },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Étape ${index + 1} sur ${steps.size}", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(progress = { (index + 1f) / steps.size }, Modifier.fillMaxWidth())
        }
        Text(step.question, style = MaterialTheme.typography.headlineSmall)
        when (step) {
            ItemStep.NAME -> nameField()
            ItemStep.UNIT -> unitField()
            ItemStep.STOCK -> stockFields()
            ItemStep.PACKAGING -> packagingFields()
            ItemStep.ALERT -> alertFields()
        }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        name, onChange, Modifier.fillMaxWidth(), label = { Text("Nom") }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

/** How the stock is counted: by the unit (tablets, ml…), or by container (tubes, bottles…) for what a reminder cannot measure. */
@Composable
private fun ModeField(containers: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.selectableGroup()) {
        listOf(
            false to ("Au détail" to "Comprimés, doses, ml… Les rappels le retirent du stock."),
            true to ("Par contenant" to "Tubes, flacons, pots… Crèmes, gouttes : un bouton indique qu'un contenant est terminé."),
        ).forEach { (value, text) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(containers == value, role = Role.RadioButton) { onChange(value) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioButton(containers == value, onClick = null, Modifier.padding(12.dp))
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(text.first, style = MaterialTheme.typography.bodyLarge)
                    Text(text.second, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitField(unit: String, suggestions: List<String>, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            unit, onChange, Modifier.fillMaxWidth(), label = { Text("Unité") }, singleLine = true,
            supportingText = { Text(if (suggestions === CONTAINER_SUGGESTIONS) "Ce qu'on compte : un tube, un flacon, un pot…" else "Ce qu'on compte : une dose, un ml, une paire…") },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.forEach { s ->
                FilterChip(selected = unit.trim() == s, onClick = { onChange(s) }, label = { Text(s) })
            }
        }
    }
}

@Composable
internal fun NumberField(label: String, value: String, onChange: (String) -> Unit, suffix: String = "", support: String? = null) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        suffix = if (suffix.isNotEmpty()) ({ Text(suffix) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        supportingText = support?.let { { Text(it) } },
        isError = value.isNotBlank() && parseDecimal(value) == null,
    )
}

@Composable
internal fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, null)
    }
}
