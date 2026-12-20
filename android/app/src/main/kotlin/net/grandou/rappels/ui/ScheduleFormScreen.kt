package net.grandou.rappels.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.grandou.rappels.R
import net.grandou.rappels.data.IntervalUnit
import net.grandou.rappels.data.StockMode
import androidx.compose.foundation.layout.Spacer
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.Recurrence
import net.grandou.rappels.data.Schedule
import net.grandou.rappels.data.ScheduleTime
import net.grandou.rappels.data.ScheduleWithTimes
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** The four ways to describe a rhythm, as the user sees them. */
private enum class Mode(val label: String, val description: String) {
    EVERY("Tous les…", "Tous les jours, toutes les 2 semaines, tous les mois (le 15 par exemple)…"),
    WEEKDAYS("Jours fixes", "Certains jours de la semaine, par exemple le lundi et le jeudi."),
    RANK("Dans le mois", "Un jour de la semaine dans le mois, par exemple le 1er lundi ou le dernier vendredi."),
    CYCLE("Cycle", "Une période active puis une pause, par exemple 21 jours sur 28."),
}

/** Steps of the creation wizard. */
private enum class ScheduleStep { KIND, DETAILS, TIMES, PERIOD }

/** A time of the schedule being edited; [id] is kept so that its history stays linked. Saved as text. */
private data class TimeRow(val id: Long, val time: LocalTime, val quantity: String) {
    fun encode() = "$id|$time|$quantity"

    companion object {
        fun decode(s: String): TimeRow {
            val (id, time, qty) = s.split("|", limit = 3)
            return TimeRow(id.toLong(), LocalTime.parse(time), qty)
        }
    }
}

private fun encodeRows(rows: List<TimeRow>) = rows.sortedBy { it.time }.joinToString("\n") { it.encode() }
private fun decodeRows(s: String) = if (s.isEmpty()) emptyList() else s.split("\n").map(TimeRow::decode)

private fun LocalDate.toPickerMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.fromPickerMillis() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** Creation or edition of a schedule: rhythm, times with quantities, and period. A live summary stays on top. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScheduleFormScreen(
    item: Item,
    existing: ScheduleWithTimes?,
    onBack: () -> Unit,
    onSave: (Schedule, List<ScheduleTime>) -> Unit,
    onDelete: (Schedule) -> Unit,
) {
    val old = existing?.schedule
    val today = LocalDate.now()
    // Counted in containers, a reminder takes nothing from the stock: no quantity to ask
    val containers = item.stockMode == StockMode.CONTAINERS

    var mode by rememberSaveable { mutableStateOf(modeOf(old).name) }
    var everyN by rememberSaveable { mutableStateOf(if (old?.recurrence == Recurrence.PERIODIC) old.interval.toString() else "1") }
    var everyUnit by rememberSaveable { mutableStateOf(if (old?.recurrence == Recurrence.PERIODIC) old.intervalUnit.name else IntervalUnit.DAY.name) }
    var days by rememberSaveable { mutableStateOf(if (old?.recurrence == Recurrence.WEEKDAYS) old.weekdays else 0) }
    var weekInterval by rememberSaveable { mutableStateOf(if (old?.recurrence == Recurrence.WEEKDAYS) old.interval.toString() else "1") }
    var rank by rememberSaveable { mutableStateOf(old?.rank ?: 1) }
    var rankDay by rememberSaveable { mutableStateOf(if (old?.recurrence == Recurrence.RANK_IN_MONTH) old.weekdays else 1) }
    var monthInterval by rememberSaveable { mutableStateOf(if (old?.recurrence == Recurrence.RANK_IN_MONTH) old.interval.toString() else "1") }
    var activeDays by rememberSaveable { mutableStateOf(old?.activeDays?.toString() ?: "21") }
    var pauseDays by rememberSaveable { mutableStateOf(old?.pauseDays?.toString() ?: "7") }
    var start by rememberSaveable { mutableStateOf((old?.startDate ?: today).toString()) }
    var startTouched by rememberSaveable { mutableStateOf(old != null) } // the user chose the start date themselves
    var end by rememberSaveable { mutableStateOf(old?.endDate?.toString() ?: "") }
    var rowsRaw by rememberSaveable {
        mutableStateOf(
            encodeRows(
                existing?.times?.map { TimeRow(it.id, it.time, it.quantity?.let(::formatQuantity) ?: "") }
                    ?: listOf(TimeRow(0, LocalTime.of(8, 0), "1")),
            ),
        )
    }
    var timeDialog by rememberSaveable { mutableStateOf<String?>(null) } // null, "new" or the row's index
    var dateDialog by rememberSaveable { mutableStateOf<String?>(null) } // null, "start" or "end"
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val rows = decodeRows(rowsRaw)
    val m = Mode.valueOf(mode)
    // A new rhythm whose times of the day have all passed starts tomorrow, not with an instant late reminder.
    // Not for weeks, months and years: there the start date also sets the day the rhythm follows.
    val anchoredByStart = m == Mode.EVERY && IntervalUnit.valueOf(everyUnit) != IntervalUnit.DAY
    val startsTomorrow = !startTouched && !anchoredByStart && rows.isNotEmpty() && rows.all { it.time <= LocalTime.now() }
    val startDate = if (startsTomorrow) today.plusDays(1) else LocalDate.parse(start)
    val endDate = end.takeIf { it.isNotEmpty() }?.let(LocalDate::parse)

    // The schedule as currently described; used for the live summary and for saving.
    val draft = Schedule(
        id = old?.id ?: 0, itemId = item.id, active = old?.active ?: true, startDate = startDate, endDate = endDate,
        recurrence = when (m) { Mode.EVERY -> Recurrence.PERIODIC; Mode.WEEKDAYS -> Recurrence.WEEKDAYS; Mode.RANK -> Recurrence.RANK_IN_MONTH; Mode.CYCLE -> Recurrence.CYCLE },
        interval = when (m) { Mode.EVERY -> everyN; Mode.WEEKDAYS -> weekInterval; Mode.RANK -> monthInterval; Mode.CYCLE -> "1" }.toIntOrNull()?.coerceAtLeast(1) ?: 1,
        intervalUnit = if (m == Mode.EVERY) IntervalUnit.valueOf(everyUnit) else IntervalUnit.DAY,
        weekdays = when (m) { Mode.WEEKDAYS -> days; Mode.RANK -> rankDay; else -> 0 },
        rank = if (m == Mode.RANK) rank else null,
        activeDays = if (m == Mode.CYCLE) activeDays.toIntOrNull() else null,
        pauseDays = if (m == Mode.CYCLE) pauseDays.toIntOrNull() else null,
    )

    // To tell, when leaving, whether anything was changed
    val initialForm = remember { draft to rowsRaw }
    val changed = (draft to rowsRaw) != initialForm

    val quantitiesOk = containers || rows.all { it.quantity.isBlank() || parseDecimal(it.quantity)?.let { q -> q > 0 } == true }
    val detailsProblem: String? = when {
        m == Mode.EVERY && everyN.toIntOrNull()?.let { it >= 1 } != true -> "Indiquez un nombre supérieur à 0."
        m == Mode.WEEKDAYS && days == 0 -> "Choisissez au moins un jour."
        m == Mode.WEEKDAYS && weekInterval.toIntOrNull()?.let { it >= 1 } != true -> "Indiquez un nombre de semaines supérieur à 0."
        m == Mode.RANK && monthInterval.toIntOrNull()?.let { it >= 1 } != true -> "Indiquez un nombre de mois supérieur à 0."
        m == Mode.CYCLE && activeDays.toIntOrNull()?.let { it >= 1 } != true -> "Indiquez la durée de la phase active."
        m == Mode.CYCLE && pauseDays.toIntOrNull()?.let { it >= 0 } != true -> "Indiquez la durée de la pause."
        else -> null
    }
    val timesProblem: String? = when {
        rows.isEmpty() -> "Ajoutez au moins une heure."
        !quantitiesOk -> "Une quantité n'est pas valide."
        else -> null
    }
    val periodProblem: String? =
        if (endDate != null && endDate < startDate) "La date de fin précède la date de début." else null
    val problem = detailsProblem ?: timesProblem ?: periodProblem
    val save = {
        onSave(draft, rows.sortedBy { it.time }.map { ScheduleTime(id = it.id, scheduleId = old?.id ?: 0, time = it.time, quantity = if (containers) null else parseDecimal(it.quantity)) })
    }

    val summaryCard = @Composable {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(rhythmSummary(draft), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (rows.isNotEmpty()) Text(rows.sortedBy { it.time }.joinToString(" · ") { formatTime(it.time) }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
    val modeChips = @Composable {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Mode.entries.forEach { o ->
                FilterChip(
                    selected = o == m, onClick = { mode = o.name }, label = { Text(o.label) },
                    leadingIcon = if (o == m) ({ Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(18.dp)) }) else null,
                )
            }
        }
    }
    val modeDetails = @Composable {
        when (m) {
            Mode.EVERY -> {
                Stepper("Tous les", everyN, { everyN = it }, integer = true, min = 1.0)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(IntervalUnit.DAY to "jours", IntervalUnit.WEEK to "semaines", IntervalUnit.MONTH to "mois", IntervalUnit.YEAR to "ans").forEach { (u, l) ->
                        FilterChip(selected = everyUnit == u.name, onClick = { everyUnit = u.name }, label = { Text(l) })
                    }
                }
            }
            Mode.WEEKDAYS -> {
                DayRow(selected = { days and it != 0 }, onToggle = { days = days xor it })
                Stepper("Une semaine sur", weekInterval, { weekInterval = it }, integer = true, min = 1.0, support = "1 = toutes les semaines")
            }
            Mode.RANK -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "1er", 2 to "2e", 3 to "3e", 4 to "4e", -1 to "Dernier").forEach { (r, l) ->
                        FilterChip(selected = rank == r, onClick = { rank = r }, label = { Text(l) })
                    }
                }
                DayRow(selected = { rankDay == it }, onToggle = { rankDay = it })
                Stepper("Tous les … mois", monthInterval, { monthInterval = it }, integer = true, min = 1.0, support = "1 = chaque mois")
            }
            Mode.CYCLE -> {
                Stepper("Jours actifs", activeDays, { activeDays = it }, integer = true, min = 1.0)
                Stepper("Jours de pause", pauseDays, { pauseDays = it }, integer = true, min = 1.0, support = "Le cycle recommence ensuite, depuis la date de début.")
            }
        }
    }
    val dayStart = LocalDayStart.current
    val timesSection = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Heures")
            rows.forEachIndexed { i, row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { timeDialog = i.toString() }, Modifier.heightIn(min = 56.dp)) {
                        Icon(painterResource(R.drawable.ic_schedule), contentDescription = null, Modifier.size(18.dp))
                        Text(formatTime(row.time), Modifier.padding(start = 8.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { rowsRaw = encodeRows(rows.filterIndexed { j, _ -> j != i }) }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Retirer ${formatTime(row.time)}")
                    }
                }
                if (!containers) Stepper(
                    "Quantité", row.quantity, { q -> rowsRaw = encodeRows(rows.mapIndexed { j, r -> if (j == i) r.copy(quantity = q) else r }) },
                    suffix = unitFor(row.quantity, item.unit),
                )
                if (row.time < dayStart) {
                    StatusLine(
                        "${formatTime(row.time)} : classé avec la journée de la veille",
                        if (isNight(row.time)) R.drawable.ic_night else R.drawable.ic_event, MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(onClick = { timeDialog = "new" }) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, Modifier.size(18.dp))
                Text("Ajouter une heure", Modifier.padding(start = 8.dp))
            }
            if (!containers) Text(
                "La quantité est retirée du stock à chaque rappel confirmé. Laissez-la vide pour ne rien retirer.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val periodSection = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Période")
            DateRow("Début", formatDate(startDate)) { dateDialog = "start" }
            // For weeks, months and years the rhythm follows the day of this date
            if (anchoredByStart) {
                Text(
                    when (IntervalUnit.valueOf(everyUnit)) {
                        IntervalUnit.WEEK -> "Le rythme suit le jour de la semaine de cette date."
                        IntervalUnit.MONTH -> "Le rythme suit le jour du mois de cette date."
                        else -> "Le rythme suit le jour et le mois de cette date."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (endDate == null) {
                TextButton(onClick = { dateDialog = "end" }) { Text("Ajouter une date de fin") }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { DateRow("Fin", formatDate(endDate)) { dateDialog = "end" } }
                    IconButton(onClick = { end = "" }) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Retirer la date de fin") }
                }
            }
        }
    }

    if (existing != null) {
        FormScaffold(
            title = "Modifier le rythme", onBack = onBack, saveLabel = "Enregistrer", saveEnabled = problem == null, onSave = save,
            dirty = changed,
        ) {
            summaryCard()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Rythme")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { modeChips() }
                modeDetails()
            }
            timesSection()
            periodSection()
            if (problem != null) Text(problem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { confirmDelete = true }, Modifier.fillMaxWidth()) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                Text("Supprimer ce rythme", Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.error)
            }
        }
    } else {
        // Wizard: one question per screen.
        var stepIndex by rememberSaveable { mutableStateOf(0) }
        val steps = ScheduleStep.entries
        val index = stepIndex.coerceIn(0, steps.lastIndex)
        val step = steps[index]
        val last = index == steps.lastIndex
        val stepProblem = when (step) {
            ScheduleStep.KIND -> null
            ScheduleStep.DETAILS -> detailsProblem
            ScheduleStep.TIMES -> timesProblem
            ScheduleStep.PERIOD -> periodProblem
        }
        val goBack = { if (index > 0) stepIndex = index - 1 else onBack() }
        BackHandler(onBack = goBack)

        FormScaffold(
            title = "Nouveau rythme", onBack = goBack,
            saveLabel = if (last) "Enregistrer" else "Suivant", saveEnabled = stepProblem == null,
            onSave = { if (last) save() else stepIndex = index + 1 }, dirty = changed && index == 0, scrollKey = index,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Étape ${index + 1} sur ${steps.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(progress = { (index + 1f) / steps.size }, Modifier.fillMaxWidth())
            }
            Text(
                when (step) {
                    ScheduleStep.KIND -> "Quel type de rythme ?"
                    ScheduleStep.DETAILS -> when (m) {
                        Mode.EVERY -> "Tous les combien ?"
                        Mode.WEEKDAYS -> "Quels jours ?"
                        Mode.RANK -> "Quel jour du mois ?"
                        Mode.CYCLE -> "Quel cycle ?"
                    }
                    ScheduleStep.TIMES -> "À quelle heure ?"
                    ScheduleStep.PERIOD -> "Sur quelle période ?"
                },
                style = MaterialTheme.typography.headlineSmall,
            )
            if (step != ScheduleStep.KIND) summaryCard()
            when (step) {
                ScheduleStep.KIND -> Mode.entries.forEach { o -> ModeCard(o, selected = o == m) { mode = o.name } }
                ScheduleStep.DETAILS -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { modeDetails() }
                ScheduleStep.TIMES -> timesSection()
                ScheduleStep.PERIOD -> periodSection()
            }
            if (stepProblem != null && step != ScheduleStep.KIND) Text(stepProblem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
    }

    timeDialog?.let { which ->
        val index = which.toIntOrNull()
        val initial = index?.let { rows.getOrNull(it)?.time } ?: LocalTime.of(12, 0)
        TimeDialog(initial, onDismiss = { timeDialog = null }) { t ->
            rowsRaw = encodeRows(
                if (index != null && index in rows.indices) rows.mapIndexed { j, r -> if (j == index) r.copy(time = t) else r }
                else rows + TimeRow(0, t, rows.lastOrNull()?.quantity ?: "1"),
            )
            timeDialog = null
        }
    }

    dateDialog?.let { which ->
        val initial = if (which == "end") endDate ?: startDate else startDate
        val state = rememberDatePickerState(initialSelectedDateMillis = initial.toPickerMillis())
        DatePickerDialog(
            onDismissRequest = { dateDialog = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.fromPickerMillis()?.let { if (which == "end") end = it.toString() else { start = it.toString(); startTouched = true } }
                    dateDialog = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { dateDialog = null }) { Text("Annuler") } },
        ) { DatePicker(state) }
    }

    if (confirmDelete && old != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer ce rythme ?") },
            text = { Text("L'historique déjà enregistré est conservé.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(old) }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

private fun modeOf(s: Schedule?): Mode = when (s?.recurrence) {
    Recurrence.WEEKDAYS -> Mode.WEEKDAYS
    Recurrence.RANK_IN_MONTH -> Mode.RANK
    Recurrence.CYCLE -> Mode.CYCLE
    else -> Mode.EVERY
}

/** Seven round toggles, Monday first. The state is carried by fill and border, and read aloud by TalkBack. */
@Composable
private fun DayRow(selected: (Int) -> Boolean, onToggle: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { d ->
            val bit = 1 shl (d.value - 1)
            val on = selected(bit)
            val c = MaterialTheme.colorScheme
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(if (on) c.primary else c.surfaceContainerHighest)
                        .then(if (on) Modifier else Modifier.border(1.dp, c.outline, CircleShape))
                        .clickable(role = Role.Checkbox) { onToggle(bit) }
                        .semantics { contentDescription = dayName(d); this.selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(dayName(d).first().uppercase(), style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimary else c.onSurface)
                }
            }
        }
    }
}

/** A selectable card describing one kind of rhythm, with a check mark when chosen. */
@Composable
private fun ModeCard(mode: Mode, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) c.primaryContainer else c.surfaceContainerLow),
        border = if (selected) BorderStroke(2.dp, c.primary) else BorderStroke(1.dp, c.outlineVariant),
    ) {
        Row(Modifier.padding(16.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(mode.label, style = MaterialTheme.typography.titleMedium, color = if (selected) c.onPrimaryContainer else c.onSurface)
                Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant)
            }
            if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = "Choisi", tint = c.primary)
        }
    }
}

@Composable
private fun DateRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(R.drawable.ic_event), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Heure") },
        text = { TimePicker(state) },
        confirmButton = { TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
