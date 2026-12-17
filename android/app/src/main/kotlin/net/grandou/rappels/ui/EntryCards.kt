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
import net.grandou.rappels.engine.StockCalculator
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
    /** Cancels a one-off entry; the flag: its container ticked as finished stays used up (otherwise it goes back to the stock). */
    val onCancelOneOff: (OneOffEntry, keepFinished: Boolean) -> Unit,
    val onAddOneOff: (itemId: Long, quantity: Double?, at: Long) -> Unit,
    /** Ticks or unticks "container finished" on a card. */
    val onSetFinished: (FinishTarget, Boolean) -> Unit,
    /** Whether a card (by its key) has its container ticked as finished. */
    val isFinished: (cardKey: String) -> Boolean,
    /** Current stock of an item, to offer "finished" only while there is one left. */
    val stockOf: (itemId: Long) -> Double,
)

/** The card a container is ticked as finished on: a one-off entry ([occurrenceId]) or a planned occurrence (time and date). */
data class FinishTarget(
    val itemId: Long, val key: String, val occurrenceId: Long? = null, val scheduleTimeId: Long? = null, val date: LocalDate? = null,
)

/** A day's cards, planned and one-off together, in time order. */
fun androidx.compose.foundation.lazy.LazyListScope.timeline(
    entries: List<TodayEntry>,
    actions: EntryActions,
    allowPostpone: Boolean = true,
    extras: List<OneOffEntry> = emptyList(),
) {
    items(buildTimeline(entries, extras), key = { it.key }) { line ->
        when (line) {
            is TimelineLine.Planned -> EntryCard(line.entry, Modifier.animateItem(), actions, allowPostpone)
            is TimelineLine.OneOff -> OneOffCard(line.entry, Modifier.animateItem(), actions, allowFinish = allowPostpone)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryCard(e: TodayEntry, modifier: Modifier, a: EntryActions, allowPostpone: Boolean = true) {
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
                    if (a.isFinished(e.key)) StatusLine(finishedTag(containerName(e.item)), R.drawable.ic_inventory, tone.content, Modifier.padding(top = 2.dp))
                }
                if (e.item.icon != null) Avatar(name, e.item.icon, size = 40.dp)
            }
            // Same style for every action: a filled "Done" would read as an already validated state.
            // An archived item's history is read-only (no answer to give again): restore it to change what was taken.
            if (!e.item.archived) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (e.actionable) {
                    ActionButton("Fait", R.drawable.ic_check, "Fait : $what") { a.onDone(e) }
                    if (allowPostpone && (e.state == EntryState.DUE || e.state == EntryState.MISSED)) {
                        ActionButton("Reporter", R.drawable.ic_schedule, "Reporter : $what") { a.onPostpone(e) }
                    }
                    ActionButton("Ignorer", R.drawable.ic_skip, "Ignorer : $what") { a.onSkip(e) }
                } else {
                    ActionButton("Modifier", R.drawable.ic_edit, "Modifier la réponse : $what") { a.onUndo(e) }
                }
                // Counted in containers, a reminder takes nothing from the stock: this is how one is used up.
                // Only today (allowPostpone), as it moves the stock now, whatever the card's day.
                if (allowPostpone) FinishContainerChip(e.item, FinishTarget(e.item.id, e.key, scheduleTimeId = e.planned.scheduleTimeId, date = e.planned.date), a)
            }
        }
    }
}

/**
 * "Tube terminé" tick, for an item counted in containers or with a known lot size: ticking takes one off the stock (by unit,
 * what is left of the opened box, see [StockCalculator.finishDelta]), unticking gives it back, so
 * there is nothing to confirm. Offered while one is left, or while ticked (to be able to take it back). Shared by the
 * cards of planned and one-off entries; the caller only offers it for today, as it moves the stock now.
 */
@Composable
fun FinishContainerChip(item: Item, target: FinishTarget, a: EntryActions) {
    val finished = a.isFinished(target.key)
    if (!finished && StockCalculator.finishDelta(item, a.stockOf(item.id)) == null) return
    val label = finishedTag(containerName(item))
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
    val onClick = { a.onSetFinished(target, !finished) }
    if (finished) Button(onClick, semantics, contentPadding = ButtonDefaults.ButtonWithIconContentPadding, content = content)
    else FilledTonalButton(onClick, semantics, contentPadding = ButtonDefaults.ButtonWithIconContentPadding, content = content)
}

/** Icon + verb, tonal. Never wraps: a button narrower than its text would clip it, so the row wraps instead. */
@Composable
fun ActionButton(label: String, @DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    FilledTonalButton(onClick, Modifier.semantics { contentDescription = description }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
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
