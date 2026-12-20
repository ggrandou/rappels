package net.grandou.rappels.ui

import net.grandou.rappels.data.StockMode
import net.grandou.rappels.engine.LogicalDay
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import net.grandou.rappels.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Quantity proposed for an item: its first planned dose, otherwise 1. */
fun defaultQuantity(line: ItemLine): Double =
    line.schedules.flatMap { it.times }.firstNotNullOfOrNull { it.quantity?.takeIf { q -> q > 0 } } ?: 1.0

/** Card of a one-off entry ("Hors planning"), shared by "Aujourd'hui" and the day editor. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OneOffCard(e: OneOffEntry, modifier: Modifier, a: EntryActions, allowFinish: Boolean = true) {
    val tone = successTone()
    val moment = Instant.ofEpochMilli(e.row.timestamp).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val time = formatTime(moment.toLocalTime())
    Card(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.content),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(time, Modifier.width(56.dp), style = MaterialTheme.typography.titleMedium, color = tone.content)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(e.item.name, style = MaterialTheme.typography.titleMedium, color = tone.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    e.row.quantity?.let { Text(formatWithUnit(it, e.item.unit), style = MaterialTheme.typography.bodyMedium, color = tone.content) }
                    NextDayLine(moment, tone.content, Modifier.padding(top = 2.dp))
                    StatusLine("Entrée hors planning", R.drawable.ic_check, tone.content, Modifier.padding(top = 2.dp))
                    if (a.isFinished(e.row.id)) StatusLine(finishedTag(e.item.unit), R.drawable.ic_inventory, tone.content, Modifier.padding(top = 2.dp))
                }
                if (e.item.icon != null) Avatar(e.item.name, e.item.icon, size = 40.dp)
            }
            // An archived item's history is read-only: restore it to change what was taken.
            if (!e.item.archived) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ActionButton("Annuler", R.drawable.ic_undo, "Annuler l'entrée hors planning : ${e.item.name}, $time") { a.onCancelOneOff(e) }
                // Cancelling the entry takes a finished container back with it
                if (allowFinish) FinishContainerChip(e.item, e.row.id, a)
            }
        }
    }
}

/**
 * Full-screen entry of an intake outside the schedule, in two steps: which item (one button each), then how much
 * (one intake by default) and at what time of the day [date] (now by default; today or a past day, a time before the
 * day start is on the next real date), picked on a clock.
 * [onConfirm] receives the item id, the quantity and the instant (epoch ms).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneOffScreen(
    lines: List<ItemLine>,
    date: LocalDate,
    onConfirm: (itemId: Long, quantity: Double?, at: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    // 0 = no item chosen yet: the first step
    var itemId by rememberSaveable { mutableStateOf(0L) }
    val line = lines.firstOrNull { it.item.id == itemId }
    BackHandler { if (line != null) itemId = 0L else onDismiss() }

    if (line == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Entrée hors planning") },
                    navigationIcon = { IconButton(onDismiss) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Retour") } },
                )
            },
        ) { padding ->
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        "Qu'avez-vous pris, fait ou utilisé le ${formatLongDay(date, capital = false)} ?",
                        Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge,
                    )
                }
                items(lines, key = { it.item.id }) { l ->
                    FilledTonalButton(
                        { itemId = l.item.id }, Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(l.item.name, l.item.icon, size = 40.dp)
                            Text(l.item.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        return
    }
    OneOffDetails(line, date, onBack = { itemId = 0L }, onConfirm)
}

/** Second step of [OneOffScreen]: quantity and time of the day for the chosen item. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OneOffDetails(line: ItemLine, date: LocalDate, onBack: () -> Unit, onConfirm: (itemId: Long, quantity: Double?, at: Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val now = java.time.LocalDateTime.now()
    val dayStart = LocalDayStart.current
    val initial = if (date == LogicalDay.of(now, dayStart)) now.toLocalTime().withSecond(0).withNano(0) else maxOf(LocalTime.NOON, dayStart)
    var quantity by rememberSaveable(line.item.id) { mutableStateOf(formatQuantity(defaultQuantity(line))) }
    val clock = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    // Counted in containers, an intake has no quantity: nothing is taken from the stock
    val containers = line.item.stockMode == StockMode.CONTAINERS
    val q = parseDecimal(quantity)?.takeIf { it > 0 }
    val t = LocalTime.of(clock.hour, clock.minute)
    val moment = LogicalDay.realDate(date, t, dayStart).atTime(t)
    val at = moment.atZone(zone).toInstant().toEpochMilli()
    val error = when {
        q == null && !containers -> "Quantité invalide"
        at > System.currentTimeMillis() + 60_000 -> "Cette heure n'est pas encore passée"
        else -> null
    }
    // Whole numbers step by 1, fractions (half a tablet) by 0.5
    val step = if (q != null && q % 1.0 != 0.0) 0.5 else 1.0

    FormScaffold("Entrée hors planning", onBack = onBack, saveLabel = "Enregistrer", saveEnabled = error == null,
        onSave = { onConfirm(line.item.id, if (containers) null else q, at) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(line.item.name, line.item.icon, size = 48.dp)
            Column(Modifier.weight(1f)) {
                Text(line.item.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatLongDay(date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!containers) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Quantité" + (line.item.unit?.let { " ($it)" } ?: ""))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton({ q?.let { if (it - step > 0) quantity = formatQuantity(it - step) } }, Modifier.size(48.dp)) {
                    Text("−", style = MaterialTheme.typography.titleLarge)
                }
                OutlinedTextField(
                    quantity, { quantity = it }, Modifier.weight(1f), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                FilledTonalIconButton({ quantity = formatQuantity((q ?: 0.0) + step) }, Modifier.size(48.dp)) {
                    Text("+", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TimePicker(clock)
            NextDayLine(moment, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
