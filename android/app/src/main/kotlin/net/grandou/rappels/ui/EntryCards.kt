package net.grandou.rappels.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.annotation.DrawableRes
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.grandou.rappels.R
import java.time.Instant
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.StockMode
import java.time.LocalDate
import java.time.ZoneId

/** Answers to an occurrence, shared by "Aujourd'hui" and the day editor of "Historique". */
class EntryActions(
    val onDone: (TodayEntry) -> Unit,
    val onSkip: (TodayEntry) -> Unit,
    val onPostpone: (TodayEntry) -> Unit,
    val onUndo: (TodayEntry) -> Unit,
    val onCancelOneOff: (OneOffEntry) -> Unit,
    val onAddOneOff: (itemId: Long, quantity: Double?, at: Long) -> Unit,
    /** Ticks or unticks "container finished" on a done intake (an item id, an occurrence id). */
    val onSetFinished: (itemId: Long, occurrenceId: Long, finished: Boolean) -> Unit,
    /** Whether the container of an intake (by its occurrence id) is ticked as finished. */
    val isFinished: (occurrenceId: Long) -> Boolean,
    /** Current stock of an item, to offer "finished" only while there is one left. */
    val stockOf: (itemId: Long) -> Double,
)

/** A day's cards, planned and one-off together, in time order. */
fun androidx.compose.foundation.lazy.LazyListScope.timeline(
    entries: List<TodayEntry>,
    actions: EntryActions,
    allowPostpone: Boolean = true,
    extras: List<OneOffEntry> = emptyList(),
    allowDone: Boolean = true,
) {
    items(buildTimeline(entries, extras), key = { it.key }) { line ->
        when (line) {
            is TimelineLine.Planned -> EntryCard(line.entry, Modifier.animateItem(), actions, allowPostpone, allowDone)
            is TimelineLine.OneOff -> OneOffCard(line.entry, Modifier.animateItem(), actions, allowFinish = allowPostpone)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryCard(e: TodayEntry, modifier: Modifier, a: EntryActions, allowPostpone: Boolean = true, allowDone: Boolean = true) {
    val c = MaterialTheme.colorScheme
    val tone = entryTone(e.state)
    val sub = if (e.state == EntryState.UPCOMING) c.onSurfaceVariant else tone.content
    val name = e.item.name
    val what = "$name, ${formatTime(e.planned.time)}"
    Card(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.content),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Time, name, quantity and status read as one sentence for TalkBack; the buttons stay separate.
            Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(formatTime(e.planned.time), Modifier.width(56.dp), style = MaterialTheme.typography.titleMedium, color = tone.content)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, color = tone.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    e.planned.quantity?.let { Text(formatWithUnit(it, e.item.unit), style = MaterialTheme.typography.bodyMedium, color = sub) }
                    NextDayLine(e.planned.dateTime, tone.content, Modifier.padding(top = 2.dp))
                    StateLine(e, tone.content, Modifier.padding(top = 2.dp))
                    if (e.row?.id?.let(a.isFinished) == true) StatusLine(finishedTag(e.item.unit), R.drawable.ic_inventory, tone.content, Modifier.padding(top = 2.dp))
                }
                if (e.item.icon != null) Avatar(name, e.item.icon, size = 40.dp)
            }
            // Same style for every action: a filled "Done" would read as an already validated state.
            // An archived item's history is read-only (no answer to give again): restore it to change what was taken.
            if (!e.item.archived) {
                if (e.actionable) {
                    // The answers share the width of the card on one line: none is left alone on the next one
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val w = Modifier.weight(1f)
                        val postpone = allowPostpone && (e.state == EntryState.DUE || e.state == EntryState.MISSED)
                        // Three answers side by side leave no room for their icons on a narrow phone
                        val icons = (if (allowDone) 1 else 0) + (if (postpone) 1 else 0) + 1 <= 2
                        // A day to come can be skipped in advance (holidays), not answered as done
                        if (allowDone) ActionButton("Fait", R.drawable.ic_check, "Fait : $what", w, icons) { a.onDone(e) }
                        if (postpone) {
                            ActionButton("Reporter", R.drawable.ic_schedule, "Reporter : $what", w, icons) { a.onPostpone(e) }
                        }
                        ActionButton("Ignorer", R.drawable.ic_skip, "Ignorer : $what", w, icons) { a.onSkip(e) }
                    }
                } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ActionButton("Modifier", R.drawable.ic_edit, "Modifier la réponse : $what") { a.onUndo(e) }
                    // Counted in containers, a reminder takes nothing from the stock: this is how one is used up, once
                    // the intake is done. Only today (allowPostpone), as it moves the stock now, whatever the card's day.
                    if (allowPostpone && e.state == EntryState.DONE) e.row?.let { FinishContainerChip(e.item, it.id, a) }
                }
            }
        }
    }
}

/**
 * "Tube vide ?" button, for an item counted in containers, on an intake that is done: it asks whether the container is
 * used up. Pressed it reads "Tube terminé", takes one off the stock, and pressing it again gives it back, so there is
 * nothing to confirm. Offered while one is left, or while ticked (to be able to take it back). Shared by the cards of
 * planned and one-off intakes; the caller only offers it for today, as it moves the stock now.
 */
@Composable
fun FinishContainerChip(item: Item, occurrenceId: Long, a: EntryActions) {
    val finished = a.isFinished(occurrenceId)
    if (!item.trackStock || item.stockMode != StockMode.CONTAINERS || (!finished && a.stockOf(item.id) < 1.0)) return
    val label = if (finished) finishedTag(item.unit) else emptyQuestion(item.unit)
    // A real button like its neighbours, with a box that is ticked or not: a chip with a thin outline does not read as one.
    // Ticked, it is filled (a state that is on), unticked it is tonal like Fait, Reporter and Ignorer.
    val semantics = Modifier.semantics {
        contentDescription = "$label : ${item.name}"
        role = Role.Checkbox
        toggleableState = if (finished) ToggleableState.On else ToggleableState.Off
    }
    val content: @Composable RowScope.() -> Unit = {
        Icon(painterResource(if (finished) R.drawable.ic_checkbox_checked else R.drawable.ic_checkbox_blank), contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(label, maxLines = 1, softWrap = false)
    }
    val onClick = { a.onSetFinished(item.id, occurrenceId, !finished) }
    if (finished) Button(onClick, semantics, contentPadding = ButtonDefaults.ButtonWithIconContentPadding, content = content)
    else FilledTonalButton(onClick, semantics, contentPadding = ButtonDefaults.ButtonWithIconContentPadding, content = content)
}

/** Icon + verb, tonal. Never wraps: a button narrower than its text would clip it, so the row wraps instead. */
@Composable
fun ActionButton(label: String, @DrawableRes icon: Int, description: String, modifier: Modifier = Modifier, showIcon: Boolean = true, onClick: () -> Unit) {
    FilledTonalButton(onClick, modifier.semantics { contentDescription = description }, contentPadding = PaddingValues(horizontal = 12.dp)) {
        if (showIcon) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        }
        Text(label, maxLines = 1, softWrap = false)
    }
}

/** What happened, in words and with an icon, in the card's text color. */
@Composable
fun StateLine(e: TodayEntry, color: Color, modifier: Modifier = Modifier) {
    val zone = ZoneId.systemDefault()
    fun at(ms: Long?) = ms?.let { formatTime(Instant.ofEpochMilli(it).atZone(zone).toLocalTime()) }
    when (e.state) {
        EntryState.UPCOMING -> Unit
        EntryState.DUE -> StatusLine("En retard", R.drawable.ic_warning, color, modifier)
        EntryState.SNOOZED -> StatusLine("Reporté à ${at(e.row?.snoozedUntil)}", R.drawable.ic_schedule, color, modifier)
        EntryState.DONE -> StatusLine("Fait" + (at(e.row?.timestamp)?.let { " à $it" } ?: ""), R.drawable.ic_check, color, modifier)
        EntryState.SKIPPED -> StatusLine("Ignoré", R.drawable.ic_skip, color, modifier)
        EntryState.MISSED -> StatusLine("Manqué", R.drawable.ic_warning, color, modifier)
    }
}
