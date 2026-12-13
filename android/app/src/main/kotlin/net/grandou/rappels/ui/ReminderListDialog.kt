package net.grandou.rappels.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import net.grandou.rappels.data.IntervalUnit
import net.grandou.rappels.lists.DEFAULT_REMINDER_TIME
import net.grandou.rappels.lists.NewReminder
import net.grandou.rappels.lists.ReminderList
import net.grandou.rappels.lists.ReminderTemplate
import net.grandou.rappels.lists.StockUse
import net.grandou.rappels.lists.create
import net.grandou.rappels.lists.firstDate

private val PERIODS = listOf(IntervalUnit.DAY to "jours", IntervalUnit.WEEK to "semaines", IntervalUnit.MONTH to "mois", IntervalUnit.YEAR to "ans")

/** What the user says of one proposal, saved as text to survive rotation. [first] is empty until chosen. */
private data class Choice(val checked: Boolean, val every: String, val period: IntervalUnit, val first: String, val stock: String) {
    fun encode() = "$checked|$every|$period|$first|$stock"

    companion object {
        fun decode(s: String): Choice {
            val (checked, every, period, first, stock) = s.split("|", limit = 5)
            return Choice(checked.toBoolean(), every, IntervalUnit.valueOf(period), first, stock)
        }
    }
}

private class Proposal(val template: ReminderTemplate, val choice: Choice) {
    val every = template.every?.let { choice.every.toIntOrNull()?.takeIf { n -> n in 1..999 } }
    val first: LocalDate = choice.first.takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
        ?: firstDate(LocalDate.now(), every ?: 1, choice.period)
    val stock = parseDecimal(choice.stock)
    val problem: String? = when {
        template.every != null && every == null -> "Indiquez un nombre supérieur à 0."
        choice.stock.isNotBlank() && stock == null -> "Le stock n'est pas un nombre."
        template.stock == StockUse.ALWAYS && stock == null -> "Indiquez ce qu'il vous en reste."
        else -> null
    }
}

/**
 * The reminders proposed for an object: the user checks the ones wanted, adjusts them, and they are created
 * together. None is checked in advance.
 */
@Composable
fun ReminderListDialog(list: ReminderList, existingNames: Set<String>, onCreate: (List<NewReminder>) -> Unit, onDismiss: () -> Unit) {
    var saved by rememberSaveable(list.key) {
        mutableStateOf(list.reminders.map { Choice(false, it.every?.toString() ?: "", it.period, "", "").encode() })
    }
    val proposals = list.reminders.zip(saved.map(Choice::decode)).map { (t, c) -> Proposal(t, c) }
    val chosen = proposals.filter { it.choice.checked }
    var creating by rememberSaveable { mutableStateOf(false) } // once: a second touch would create twice

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            FormScaffold(
                title = "Rappels proposés", onBack = onDismiss,
                saveLabel = if (chosen.isEmpty()) "Créer" else "Créer (${chosen.size})",
                saveEnabled = !creating && chosen.isNotEmpty() && chosen.all { it.problem == null },
                onSave = {
                    creating = true
                    onCreate(chosen.map { it.template.create(it.every, it.choice.period, it.first, it.stock) })
                },
            ) {
                Text(
                    "Pour : ${list.label}. Cochez ceux qui vous servent. Les rythmes sont indicatifs : la notice de " +
                        "l'objet prime.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                proposals.forEachIndexed { i, p ->
                    ProposalCard(p, existing = p.template.name in existingNames) { c ->
                        saved = saved.toMutableList().also { it[i] = c.encode() }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ProposalCard(p: Proposal, existing: Boolean, onChange: (Choice) -> Unit) {
    val t = p.template
    val c = p.choice
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(c.checked, role = Role.Checkbox) { onChange(c.copy(checked = it)) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(c.checked, null)
                Avatar(t.name, t.icon)
                Column(Modifier.weight(1f)) {
                    Text(t.name, style = MaterialTheme.typography.bodyLarge)
                    val rhythm = if (t.every == null) "Sans rythme : alerte quand il en reste peu" else rhythm(c)
                    Text(
                        listOfNotNull(rhythm, "Déjà dans vos rappels".takeIf { existing }).joinToString("\n"),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!c.checked) return@Column
            if (t.every != null) {
                OutlinedTextField(
                    c.every, { onChange(c.copy(every = it.filter(Char::isDigit))) }, Modifier.fillMaxWidth(),
                    label = { Text("Tous les") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PERIODS.forEach { (u, label) ->
                        FilterChip(selected = c.period == u, onClick = { onChange(c.copy(period = u)) }, label = { Text(label) })
                    }
                }
                TextButton(onClick = { pickingDate = true }) {
                    Text("Premier rappel le ${p.first.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))} à ${formatTime(DEFAULT_REMINDER_TIME)}")
                }
            }
            if (t.stock != StockUse.NONE) {
                NumberField(
                    if (t.stock == StockUse.ALWAYS) "Stock actuel" else "Stock actuel (facultatif)", c.stock,
                    { onChange(c.copy(stock = it)) }, suffix = t.unit,
                )
            }
            p.problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    if (pickingDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = p.first.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        onChange(c.copy(first = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()))
                    }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Annuler") } },
        ) { DatePicker(state) }
    }
}

private fun rhythm(c: Choice): String {
    val n = c.every.toIntOrNull() ?: return "Rythme à préciser"
    val one = mapOf(IntervalUnit.DAY to "Tous les jours", IntervalUnit.WEEK to "Toutes les semaines", IntervalUnit.MONTH to "Tous les mois", IntervalUnit.YEAR to "Tous les ans")
    val many = PERIODS.first { it.first == c.period }.second
    return if (n == 1) one.getValue(c.period) else "${if (c.period == IntervalUnit.WEEK) "Toutes" else "Tous"} les $n $many"
}

/** A button per list matching the object, to open its proposals. */
@Composable
fun ReminderListButtons(lists: List<ReminderList>, onOpen: (ReminderList) -> Unit) {
    lists.forEach { list ->
        OutlinedButton(onClick = { onOpen(list) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Rappels proposés : ${list.label}")
        }
    }
}
