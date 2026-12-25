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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import net.grandou.rappels.Vocabulary
import net.grandou.rappels.Vocabulary.CONTAINER_SUGGESTIONS
import net.grandou.rappels.Vocabulary.CONTAINER_THRESHOLD
import net.grandou.rappels.Vocabulary.CONTENT_SUGGESTIONS
import net.grandou.rappels.Vocabulary.PACKAGING_SUGGESTIONS
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.StockMode
import net.grandou.rappels.lists.NewReminder
import net.grandou.rappels.lists.ReminderMatch
import net.grandou.rappels.lists.reminderLists
import net.grandou.rappels.ocr.PackQuantity
import net.grandou.rappels.recognize.Engine

/** Steps of the creation wizard: what is tracked and how it is packaged, then the stock and its alert. */
private enum class ItemStep(val question: String) {
    NAME("Que voulez-vous ne pas oublier ?"),
    STOCK("Voulez-vous suivre le stock ?"),
}

/**
 * Creation or edition of an item. Generic: a name, a unit, and optionally stock tracking.
 * Creation is a two-step wizard (name, icon and packaging, then the stock); edition shows every field at once.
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
    var unit by rememberSaveable { mutableStateOf(existing?.unit?.takeIf { existing.stockMode != StockMode.CONTAINERS } ?: Vocabulary.DEFAULT_UNIT) }
    var trackStock by rememberSaveable { mutableStateOf(existing?.trackStock ?: true) }
    var alertStock by rememberSaveable { mutableStateOf(existing?.alertStock ?: true) }
    var stock by rememberSaveable { mutableStateOf("") }
    // The name of what holds the content; when whole containers are counted, it is the unit itself
    var packaging by rememberSaveable {
        mutableStateOf(existing?.let { if (it.stockMode == StockMode.CONTAINERS) it.unit else it.packaging } ?: "")
    }
    // The drug database identified the item: the first step then only shows what was kept, until "Modifier"
    var fromBase by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var modeTouched by rememberSaveable { mutableStateOf(false) } // the user chose whether to follow the content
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
    // The reminders ticked in a proposed list: created with the item, when the form ends
    var pendingList by remember { mutableStateOf<List<NewReminder>>(emptyList()) }
    // What the last photo or database product put in the fields
    var filledName by rememberSaveable { mutableStateOf<String?>(null) }
    var filledIcon by rememberSaveable { mutableStateOf<String?>(null) }
    var filledUnit by rememberSaveable { mutableStateOf<String?>(null) }
    var filledPerPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var filledPackaging by rememberSaveable { mutableStateOf<String?>(null) }

    /** Switching how the stock is counted moves the alert threshold to what suits the new way, if untouched. */
    fun chooseMode(toContainers: Boolean, byUser: Boolean = false) {
        if (byUser) modeTouched = true
        if (toContainers == containers) return
        containers = toContainers
        if (toContainers) {
            if (thresholdUnits.isBlank()) thresholdUnits = CONTAINER_THRESHOLD
        } else {
            if (thresholdUnits == CONTAINER_THRESHOLD) thresholdUnits = ""
        }
    }

    /** The kind of container decides, until the user says otherwise, whether its content is followed. */
    fun chooseContainer(label: String) {
        packaging = label
        if (existing != null || modeTouched) return
        Vocabulary.CONTAINERS.firstOrNull { it.label == label.trim() }?.let { chooseMode(!it.followContent) }
    }

    fun fillFields(newName: String?, newIcon: String?, quantity: PackQuantity?) {
        // A container counted whole still knows what it holds, for when its content is followed
        val content = quantity?.let { if (it.container) it.content else it }
        val amount = content?.amount?.toString()
        // A cream or drops are counted by container; a quantity of another kind brings the detail back
        if (quantity != null) chooseMode(quantity.container)
        name = refill(name, filledName, newName, "")
        icon = refill<String?>(icon, filledIcon, newIcon, null)
        val newUnit = content?.unit
        unit = refill(unit, filledUnit, newUnit, Vocabulary.DEFAULT_UNIT)
        perPackage = refill(perPackage, filledPerPackage, amount, "")
        // What a product gives is counted per box: say so, instead of leaving the name of the lot empty
        val newPackaging = quantity?.let { if (it.container) it.unit else Vocabulary.DEFAULT_PACKAGING }
        packaging = refill(packaging, filledPackaging, newPackaging, "")
        filledPackaging = newPackaging
        filledName = newName
        filledIcon = newIcon
        filledUnit = newUnit
        filledPerPackage = amount
    }

    // What a stock is counted in: the content, or the container itself
    val unitLabel = if (containers) packaging.trim() else unit.trim()
    val unitOk = unitLabel.isNotEmpty()
    // 1, 2, 3 containers: how much of the content that makes is worked out from the quantity per container
    val containerLabel = packaging.trim().ifEmpty { "contenant" }
    val stockValue = parseDecimal(stock)
    val perPackageValue = parseDecimal(perPackage)
    val perContainer = if (containers) 1.0 else perPackageValue?.takeIf { it > 0 }
    val daysValue = thresholdDays.trim().toIntOrNull()
    val thresholdUnitsValue = parseDecimal(thresholdUnits)
    // At creation the stock must be given (an empty one would show "out of stock"); editing never asks for it
    val stockOk = if (existing != null) stock.isBlank() || stockValue != null else stockValue != null
    val packagingOk = containers || perPackage.isBlank() || perPackageValue != null
    val alertOk = (thresholdUnits.isBlank() || thresholdUnitsValue != null) && daysValue != null && daysValue >= 0

    fun build(): Item {
        val base = existing ?: Item(name = "")
        return base.copy(
            name = name.trim(),
            icon = icon,
            unit = unitLabel,
            trackStock = trackStock,
            alertStock = alertStock,
            stockMode = if (containers) StockMode.CONTAINERS else StockMode.UNITS,
            // A container is the unit itself: no lot inside it
            packaging = packaging.trim().ifEmpty { null }.takeIf { !containers },
            unitsPerPackage = perPackageValue?.takeIf { it > 0 && !containers },
            thresholdDays = daysValue ?: base.thresholdDays,
            thresholdUnits = thresholdUnitsValue?.takeIf { it > 0 },
            reference = reference,
        )
    }

    // To tell, when leaving, whether anything was changed
    val initialItem = remember { build() }
    val changed = build() != initialItem || pendingList.isNotEmpty()

    val contentFields = @Composable {
        UnitField("Contenant", packaging, Vocabulary.containerChoices(icon), Vocabulary.CONTAINER_CHOICES,
            "Ce qui contient : une boîte, un tube, un flacon, un sac…", ::chooseContainer)
        SwitchRow("Compter ce qu'il y a dedans", "Comprimés, doses, ml… Sinon on compte les contenants entiers (boîtes, tubes…), avec un bouton pour dire qu'un est terminé.",
            !containers) { chooseMode(!it, byUser = true) }
        if (!containers) {
            // A measure (ml, g…) cannot be followed intake by intake: counting the containers suits it better
            val measured = Vocabulary.CONTENTS.any { it.label == unit.trim() && !it.trackable }
            UnitField("Contenu", unit, Vocabulary.contentChoices(packaging, icon), CONTENT_SUGGESTIONS,
                if (measured) "Une mesure ne se suit pas prise par prise : désactivez « Compter ce qu'il y a dedans » pour compter les contenants."
                else "Ce qu'on compte : un comprimé, une dose, une paire…") { unit = it }
            NumberField("Quantité par ${packaging.trim().ifEmpty { "contenant" }}", perPackage, { perPackage = it }, suffix = unitFor(perPackage, unit.trim()),
                support = "Facultatif. Pour ajouter au stock d'un seul geste.")
        }
    }
    val nameField = @Composable {
        if (existing == null) PhotoFillButton(onList = { openList = it.key }) { fill ->
            typing = false
            fillFields(fill.name, fill.icon, fill.quantity)
            // Not a visible field: it only ever comes from the last photo used, never from an earlier one
            reference = fill.code?.value
            fromBase = fill.fromDatabase
        }
        // A title to set it apart from the camera button: none without that button
        if (existing == null && photoOffered(context, engines)) SectionTitle("Ajouter manuellement")
        if (existing == null) reference?.let { code ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Code gardé : ${code.take(80)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { reference = null }) { Text("Retirer") }
            }
        }
        val sameName = name.isNotBlank() && existingNames.any { it.trim().equals(name.trim(), ignoreCase = true) } &&
            !name.trim().equals(existing?.name?.trim(), ignoreCase = true)
        NameField(name, support = if (sameName) "Un rappel porte déjà ce nom." else null) { name = it; typing = true }
        ProductChoices(searchProducts(name.takeIf { searchable && typing })) { p ->
            typing = false
            fillFields(p.name, p.iconKey, p.quantity)
            reference = null // the code of an earlier photo may be of another box
            fromBase = true
            editing = false
        }
        IconField(name, icon) { icon = it }
        ReminderListButtons(ReminderMatch.find(lists, name, listOfNotNull(icon))) { openList = it.key }
        if (pendingList.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (pendingList.size == 1) "1 rappel proposé sera créé avec l'élément."
                    else "${pendingList.size} rappels proposés seront créés avec l'élément.",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = { pendingList = emptyList() }) { Text("Retirer") }
            }
        }
        lists.firstOrNull { it.key == openList }?.let { list ->
            ReminderListDialog(list, existingNames, { pendingList = it; openList = null }) { openList = null }
        }
        contentFields()
    }
    val trackSwitch = @Composable {
        SwitchRow("Suivre ce qu'il vous reste", "Le stock baisse à chaque prise, ou quand un contenant est terminé.", trackStock) { trackStock = it }
    }
    val alertSwitch = @Composable {
        SwitchRow("Alerter quand le stock est bas", "Être prévenu avant d'en manquer, en jours ou en quantité", alertStock) { alertStock = it }
    }
    val stockFields = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Stock actuel", stock, { stock = it }, suffix = unitFor(stock, unitLabel),
                support = if (stock.isBlank()) "Indiquez ce qu'il vous reste, ou désactivez le suivi du stock." else null)
            CountChips(stock, perContainer, containerLabel) { stock = it }
        }
    }
    val alertFields = @Composable {
        if (containers) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Prévenir quand il reste", thresholdUnits, { thresholdUnits = it }, suffix = unitFor(thresholdUnits, unitLabel),
                    support = "Avec 1, l'alerte arrive quand il n'en reste plus qu'un.")
                CountChips(thresholdUnits, perContainer, containerLabel) { thresholdUnits = it }
            }
        }
        else Stepper(
            "Prévenir quand il reste", thresholdDays, { thresholdDays = it }, integer = true, suffix = "jours",
            support = "Calculé d'après les rythmes définis.",
        )
        if (!containers) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Ou, sans rythme, quand il reste", thresholdUnits, { thresholdUnits = it }, suffix = unitFor(thresholdUnits, unitLabel),
                support = "Facultatif.")
            CountChips(thresholdUnits, perContainer, containerLabel) { thresholdUnits = it }
        }
    }

    if (existing != null) {
        val valid = name.isNotBlank() && unitOk && packagingOk && (!trackStock || (stockOk && (!alertStock || alertOk)))
        FormScaffold(
            title = "Modifier", onBack = onBack, saveLabel = "Enregistrer", saveEnabled = valid,
            onSave = { onSave(build(), stockValue) }, dirty = changed,
        ) {
            nameField()
            trackSwitch()
            if (trackStock) alertSwitch()
            if (trackStock && alertStock) alertFields()
        }
        return
    }

    val steps = ItemStep.entries
    val index = stepIndex.coerceIn(0, steps.lastIndex)
    val step = steps[index]
    val last = index == steps.lastIndex
    val stepValid = when (step) {
        ItemStep.NAME -> name.isNotBlank() && unitOk && packagingOk
        ItemStep.STOCK -> !trackStock || (stockOk && (!alertStock || alertOk))
    }
    val goBack = { if (index > 0) stepIndex = index - 1 else onBack() }
    BackHandler(onBack = goBack)
    // Why "Suivant" is greyed, said plainly (not an error: nothing was typed wrong)
    val missing = when {
        step != ItemStep.NAME || stepValid -> null
        name.isBlank() -> "Donnez un nom pour continuer."
        !unitOk -> "Indiquez le contenant (boîte, tube, flacon…) pour continuer."
        else -> "La quantité par contenant n'est pas un nombre."
    }

    FormScaffold(
        title = "Nouveau rappel", onBack = goBack, hint = missing,
        saveLabel = if (last) "Créer" else "Suivant", saveEnabled = stepValid, dirty = changed && index == 0, scrollKey = index,
        onSave = {
            if (last) {
                if (pendingList.isNotEmpty()) onCreateList(pendingList)
                onSave(build(), stockValue)
            } else stepIndex = index + 1
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Étape ${index + 1} sur ${steps.size}", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(progress = { (index + 1f) / steps.size }, Modifier.fillMaxWidth(), drawStopIndicator = {})
        }
        Text(step.question, style = MaterialTheme.typography.headlineSmall)
        when (step) {
            ItemStep.NAME ->
                if (fromBase && !editing) KeptSummary(
                    name, icon, containers, packaging.trim(), unit.trim(), perPackage.trim(),
                ) { editing = true }
                else nameField()
            ItemStep.STOCK -> {
                trackSwitch()
                if (trackStock) {
                    stockFields()
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    alertSwitch()
                    if (alertStock) alertFields()
                }
            }
        }
    }
}

/** What a database product filled in, shown plainly: "Suivant" accepts it, "Modifier" opens the whole form. */
@Composable
private fun KeptSummary(
    name: String, icon: String?, containers: Boolean, packaging: String, unit: String, perPackage: String,
    onEdit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(name, icon, size = 56.dp)
            Column {
                Text(name, style = MaterialTheme.typography.titleLarge)
                Text("Trouvé dans la base des médicaments", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val whole = packaging.ifEmpty { "contenant" }
        val amount = parseDecimal(perPackage)
        val sentence = when {
            containers -> "On compte les ${formatWithUnit(2.0, whole).substringAfter(' ')} entiers, sans suivre ce qu'il y a dedans."
            amount != null -> "On suit son contenu : ${formatWithUnit(amount, unit)} par $whole, à vérifier sur la boîte."
            else -> "On suit son contenu, compté en $unit."
        }
        Text(sentence, style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = onEdit, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Modifier") }
    }
}

/** "1 boîte", "2 boîtes", "3 boîtes": chips that set [value] to that many containers, [per] units of content each. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CountChips(value: String, per: Double?, container: String, onSet: (String) -> Unit) {
    if (per == null) return
    val current = parseDecimal(value)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (1..3).forEach { n ->
            FilterChip(
                selected = current == n * per, onClick = { onSet(formatQuantity(n * per)) },
                label = { Text(formatWithUnit(n.toDouble(), container)) },
            )
        }
    }
}

@Composable
private fun NameField(name: String, support: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        name, onChange, Modifier.fillMaxWidth(), label = { Text("Nom") }, singleLine = true,
        supportingText = support?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

/**
 * A text field with chips. The chips are [likely] values, known from what is already filled in; "Autres…" shows [all] of them.
 * The value written is always among the chips shown, and any text can be typed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitField(
    label: String, value: String, likely: List<String>, all: List<String>, support: String, onChange: (String) -> Unit,
) {
    var showAll by rememberSaveable(label) { mutableStateOf(false) }
    val every = (likely + all).distinct()
    val narrowed = every.size > likely.size
    val shown = if (showAll || !narrowed) every else likely.let { l -> if (value.isBlank() || value.trim() in l) l else l + value.trim() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
            supportingText = { Text(support) },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { s ->
                FilterChip(selected = value.trim() == s, onClick = { onChange(s) }, label = { Text(s) })
            }
            if (narrowed) FilterChip(selected = showAll, onClick = { showAll = !showAll }, label = { Text(if (showAll) "Moins" else "Autres…") })
        }
    }
}

@Composable
internal fun NumberField(label: String, value: String, onChange: (String) -> Unit, suffix: String = "", support: String? = null) =
    Stepper(label, value, onChange, suffix = suffix, support = support)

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
