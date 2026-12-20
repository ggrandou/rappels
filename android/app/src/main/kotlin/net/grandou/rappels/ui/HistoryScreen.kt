package net.grandou.rappels.ui

import java.time.LocalTime
import net.grandou.rappels.engine.LogicalDay
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import net.grandou.rappels.R
import net.grandou.rappels.data.Occurrence
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val MONTH_FORMAT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.FRANCE)
private val SHORT_DAY_FORMAT = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE)

/** "3 rappels : 2 faits, 1 manqué" (every state present, in a fixed order); empty for a day without reminder. */
fun daySummary(entries: List<TodayEntry>): String {
    if (entries.isEmpty()) return ""
    fun part(state: EntryState, one: String, many: String): String? =
        entries.count { it.state == state }.takeIf { it > 0 }?.let { "$it ${if (it > 1) many else one}" }
    val parts = listOfNotNull(
        part(EntryState.DONE, "fait", "faits"),
        part(EntryState.SKIPPED, "ignoré", "ignorés"),
        part(EntryState.MISSED, "manqué", "manqués"),
        part(EntryState.DUE, "en retard", "en retard"),
        part(EntryState.SNOOZED, "reporté", "reportés"),
        part(EntryState.UPCOMING, "à venir", "à venir"),
    )
    return "${entries.size} ${if (entries.size > 1) "rappels" else "rappel"} : ${parts.joinToString(", ")}"
}

/**
 * Whether the stock will not cover this occurrence: still to come (or late), consuming something, on or after
 * the day its item's stock runs out ([runOut]: item id to first uncovered day, from the coverage simulation).
 */
fun lacksStock(e: TodayEntry, runOut: Map<Long, LocalDate>, dayStart: LocalTime = LocalTime.MIDNIGHT): Boolean {
    val pending = e.state == EntryState.UPCOMING || e.state == EntryState.DUE || e.state == EntryState.SNOOZED
    val from = runOut[e.item.id] ?: return false
    return pending && (e.planned.quantity ?: 0.0) > 0 && LogicalDay.of(e.planned.dateTime, dayStart) >= from
}

/**
 * "Historique" tab: a month calendar where each day is a ring with one slice per reminder, colored by its state;
 * the selected day is detailed below and can be edited (same cards as "Aujourd'hui").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: AppState?,
    rowsBetween: (LocalDate, LocalDate) -> Flow<List<Occurrence>>,
    oneOffsBetween: (LocalDate, LocalDate) -> Flow<List<Occurrence>>,
    actions: EntryActions,
) {
    val dayStart = LocalDayStart.current
    val today = LogicalDay.of(LocalDateTime.now(), dayStart)
    // Empty = no day selected (the default, also after a change of month).
    var selectedText by rememberSaveable { mutableStateOf("") }
    var showLegend by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState(initialPage = monthPage(YearMonth.from(today))) { MONTH_PAGES }
    val scope = rememberCoroutineScope()
    // The title and buttons follow the page under the eyes; the day below follows the page at rest.
    val month = pageMonth(pager.currentPage)
    val settled = pageMonth(pager.settledPage)
    val selected: LocalDate? = selectedText.takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
        ?.takeIf { YearMonth.from(it) == settled }
    // A change of month drops the selection (a saved one is kept when the screen is restored).
    LaunchedEffect(settled) {
        if (selectedText.isNotEmpty() && YearMonth.from(LocalDate.parse(selectedText)) != settled) selectedText = ""
    }

    val data = rememberMonthData(settled, state, rowsBetween, oneOffsBetween)
    val extras = selected?.let { data?.extras?.get(it) }.orEmpty()
    val entries = selected?.let { data?.days?.get(it) }.orEmpty()

    val runOut = remember(state) {
        state?.lines?.mapNotNull { l -> l.coverage?.runOutDate?.let { l.item.id to it } }?.toMap().orEmpty()
    }

    fun showMonth(m: YearMonth) {
        selectedText = ""
        scope.launch { pager.animateScrollToPage(monthPage(m)) }
    }

    // From the page being scrolled to, so that quick repeated taps add up.
    fun step(months: Long) = showMonth(pageMonth(pager.targetPage).plusMonths(months))

    BackHandler(enabled = editing) { editing = false }
    if (editing && selected != null) {
        DayEditor(selected, entries, extras, state?.lines.orEmpty(), today, actions) { editing = false }
        return
    }

    if (showLegend) {
        AlertDialog(
            onDismissRequest = { showLegend = false },
            title = { Text("Légende") },
            text = { Legend() },
            confirmButton = { TextButton({ showLegend = false }) { Text("Fermer") } },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { TopAppBar(title = { Text("Historique") }) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding)
                // Swipe left = next month, right = previous month. The calendar follows the finger by itself
                // (pager); this covers the rest of the screen.
                .pointerInput(pager) {
                    var total = 0f
                    val threshold = 64.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            if (total <= -threshold) step(1)
                            else if (total >= threshold) step(-1)
                        },
                        onHorizontalDrag = { _, delta -> total += delta },
                    )
                },
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "calendar") {
                // Framed: the header and the grid read as one block.
                Card(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonthHeader(
                            month,
                            onPrevious = { step(-1) },
                            onNext = { step(1) },
                        )
                        // Neighbouring months are composed ahead, with their data, before they slide in.
                        HorizontalPager(pager, beyondViewportPageCount = 1, verticalAlignment = Alignment.Top) { page ->
                            val shown = pageMonth(page)
                            val d = rememberMonthData(shown, state, rowsBetween, oneOffsBetween)
                            MonthGrid(shown, today, selected, d?.days.orEmpty(), d?.extras.orEmpty(), runOut) { selectedText = it.toString() }
                        }
                        // Fixed-height row: the calendar never changes size.
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            HelpButton { showLegend = true }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { showMonth(YearMonth.from(today)) },
                                enabled = month != YearMonth.from(today),
                            ) {
                                Icon(painterResource(R.drawable.ic_event), contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                Text("Aujourd'hui")
                            }
                        }
                    }
                }
            }
            item(key = "day") {
                if (selected == null) {
                    Text(
                        "Touchez un jour pour voir son détail.", Modifier.fillMaxWidth().padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                } else DayDetail(selected, today, entries, extras, runOut, onEdit = { editing = true })
            }
        }
    }
}

/** Pages of the calendar: one per month from January 1970, far beyond any use. */
private val FIRST_MONTH: YearMonth = YearMonth.of(1970, 1)
private const val MONTH_PAGES = 12 * 200

private fun monthPage(m: YearMonth): Int = FIRST_MONTH.until(m, ChronoUnit.MONTHS).toInt()

private fun pageMonth(page: Int): YearMonth = FIRST_MONTH.plusMonths(page.toLong())

/** Planned occurrences and one-off intakes of a month, by day. */
private class MonthData(val days: Map<LocalDate, List<TodayEntry>>, val extras: Map<LocalDate, List<OneOffEntry>>)

/** Null until the journal has been read: states derived without it would flash wrong colors. */
@Composable
private fun rememberMonthData(
    month: YearMonth,
    state: AppState?,
    rowsBetween: (LocalDate, LocalDate) -> Flow<List<Occurrence>>,
    oneOffsBetween: (LocalDate, LocalDate) -> Flow<List<Occurrence>>,
): MonthData? {
    val dayStart = LocalDayStart.current
    // Keyed by month, so that rows of another month are never shown while the new ones are read.
    return key(month, dayStart) {
        val rows by remember { rowsBetween(month.atDay(1), month.atEndOfMonth()) }
            .collectAsStateWithLifecycle(null)
        val extraRows by remember { oneOffsBetween(month.atDay(1), month.atEndOfMonth()) }
            .collectAsStateWithLifecycle(null)
        remember(state, rows, extraRows) {
            val journal = rows
            val oneOffs = extraRows
            if (state == null || journal == null || oneOffs == null) return@remember null
            val items = state.lines.map { it.item }
            val schedules = state.lines.flatMap { it.schedules } + state.archivedSchedules
            val now = LocalDateTime.now()
            val zone = ZoneId.systemDefault()
            MonthData(
                days = (1..month.lengthOfMonth()).associate { d ->
                    val date = month.atDay(d)
                    date to buildHistoryDay(items, state.archived, schedules, journal, date, now, dayStart)
                },
                extras = buildOneOffs(items + state.archived, oneOffs)
                    .groupBy { LogicalDay.of(Instant.ofEpochMilli(it.row.timestamp).atZone(zone).toLocalDateTime(), dayStart) },
            )
        }
    }
}

@Composable
private fun MonthHeader(month: YearMonth, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onPrevious) {
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = "Mois précédent", Modifier.rotate(180f))
        }
        Text(
            month.format(MONTH_FORMAT).replaceFirstChar { it.uppercase() },
            Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
        )
        IconButton(onNext) { Icon(painterResource(R.drawable.ic_chevron), contentDescription = "Mois suivant") }
    }
}

/** Small round "?" that opens the legend (48 dp touch target, 28 dp drawing). */
@Composable
private fun HelpButton(onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Légende du calendrier" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(28.dp).border(1.5.dp, c.onSurfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
            Text("?", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate?,
    days: Map<LocalDate, List<TodayEntry>>,
    extrasByDate: Map<LocalDate, List<OneOffEntry>>,
    runOut: Map<Long, LocalDate>,
    onSelect: (LocalDate) -> Unit,
) {
    val dayStart = LocalDayStart.current
    val offset = month.atDay(1).dayOfWeek.value - 1 // Monday first
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach {
                Text(
                    dayShort(it).first().uppercase(), Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Always six weeks of the same height: nothing moves from a month to the next.
        for (week in 0 until 6) {
            Row(Modifier.fillMaxWidth().height(48.dp)) {
                for (col in 0 until 7) {
                    val n = week * 7 + col - offset + 1
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (n in 1..month.lengthOfMonth()) {
                            val date = month.atDay(n)
                            val entries = days[date].orEmpty()
                            DayCell(date, today, date == selected, entries, extrasByDate[date].orEmpty().size, entries.any { lacksStock(it, runOut, dayStart) }) { onSelect(date) }
                        }
                    }
                }
            }
        }
    }
}

/** A ring split in equal slices (one per reminder of the day), the day number inside. */
@Composable
private fun DayCell(date: LocalDate, today: LocalDate, selected: Boolean, entries: List<TodayEntry>, extraCount: Int, lacking: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    // One slice per planned reminder, then one per one-off intake (blue, the structure color).
    val tones = entries.map { sliceColor(it.state) } + List(extraCount) { c.primary }
    val label = "${date.format(SHORT_DAY_FORMAT)}" + (if (date == today) ", aujourd'hui" else "") +
        (daySummary(entries).takeIf { it.isNotEmpty() }?.let { ", $it" } ?: ", aucun rappel") +
        (if (extraCount > 0) ", $extraCount ajout${if (extraCount > 1) "s" else ""} ponctuel${if (extraCount > 1) "s" else ""}" else "") +
        (if (lacking) ", stock insuffisant" else "")
    // Outer ring = today; filled disc = selected day; the slices sit inside. Each is readable alone and together.
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .then(if (date == today) Modifier.border(2.5.dp, c.primary, CircleShape) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label; role = Role.Button; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            if (tones.isNotEmpty()) {
                Canvas(Modifier.size(40.dp)) {
                    val w = 4.dp.toPx()
                    val box = Size(size.width - w, size.height - w)
                    val topLeft = Offset(w / 2, w / 2)
                    val gap = if (tones.size > 1) 6f else 0f
                    val sweep = 360f / tones.size
                    // Dashed ring = the stock will not cover this day.
                    val dash = if (lacking) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())) else null
                    tones.forEachIndexed { i, color ->
                        drawArc(color, -90f + i * sweep + gap / 2, sweep - gap, false, topLeft, box, style = Stroke(w, pathEffect = dash))
                    }
                }
            }
            // Selected disc sits inside the ring, so the slices keep their own colors (even blue ones).
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(if (selected) c.primary else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (date == today || selected) FontWeight.ExtraBold else FontWeight.Normal,
                    color = if (selected) c.onPrimary else if (date == today) c.primary else c.onSurface,
                )
            }
        }
    }
}

/** Slice color of a state: the status tones of the cards, a neutral for what is still ahead. */
@Composable
private fun sliceColor(state: EntryState): Color {
    val tone = entryTone(state).container
    return if (state == EntryState.UPCOMING) MaterialTheme.colorScheme.outlineVariant else tone
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    val c = MaterialTheme.colorScheme
    FlowRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(
            "Fait" to EntryState.DONE, "En retard" to EntryState.DUE, "Reporté" to EntryState.SNOOZED,
            "Ignoré ou manqué" to EntryState.MISSED, "À venir" to EntryState.UPCOMING, "Ajout ponctuel" to null,
        ).forEach { (text, state) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(if (state == null) c.primary else sliceColor(state)).border(1.dp, c.onSurfaceVariant, CircleShape))
                Text(text, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(16.dp)) {
                val w = 3.dp.toPx()
                drawCircle(
                    c.onSurfaceVariant, radius = (size.width - w) / 2,
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 2.dp.toPx()))),
                )
            }
            Text("Stock insuffisant (anneau en pointillés)", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun DayDetail(date: LocalDate, today: LocalDate, entries: List<TodayEntry>, extras: List<OneOffEntry>, runOut: Map<Long, LocalDate>, onEdit: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(formatLongDay(date) + if (date == today) " (aujourd'hui)" else "", Modifier.padding(top = 8.dp))
        val sub = MaterialTheme.colorScheme.onSurfaceVariant
        if (entries.isEmpty()) {
            Illustration(Drawing.FREE_DAY, 110.dp)
            Text("Aucun rappel ce jour-là.", style = MaterialTheme.typography.bodyMedium, color = sub, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        } else {
            Text(daySummary(entries), style = MaterialTheme.typography.bodyMedium, color = sub)
            val dayStart = LocalDayStart.current
            entries.forEach { DayRow(it, lacksStock(it, runOut, dayStart)) }
        }
        if (extras.isNotEmpty()) {
            Text(
                if (extras.size > 1) "${extras.size} ajouts ponctuels" else "1 ajout ponctuel",
                Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = sub,
            )
            extras.forEach { OneOffRow(it) }
        }
        if (entries.isNotEmpty() || extras.isNotEmpty() || date <= today) FilledTonalButton(onEdit, Modifier.padding(top = 4.dp), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(painterResource(R.drawable.ic_edit), contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("Modifier ce jour")
        }
    }
}

/** Compact line of a one-off intake. */
@Composable
private fun OneOffRow(e: OneOffEntry) {
    val tone = successTone()
    val moment = Instant.ofEpochMilli(e.row.timestamp).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val time = formatTime(moment.toLocalTime())
    Card(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.content),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(time, Modifier.width(56.dp), style = MaterialTheme.typography.titleMedium, color = tone.content)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(e.item.name, style = MaterialTheme.typography.titleMedium, color = tone.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                e.row.quantity?.let { Text(formatWithUnit(it, e.item.unit), style = MaterialTheme.typography.bodyMedium, color = tone.content) }
                NextDayLine(moment, tone.content, Modifier.padding(top = 2.dp))
                StatusLine("Ajout ponctuel", R.drawable.ic_check, tone.content, Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** Compact line of the selected day: time, name, quantity and state in words. */
@Composable
private fun DayRow(e: TodayEntry, lacking: Boolean) {
    val tone = entryTone(e.state)
    val sub = if (e.state == EntryState.UPCOMING) MaterialTheme.colorScheme.onSurfaceVariant else tone.content
    Card(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.content),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(e.planned.time), Modifier.width(56.dp), style = MaterialTheme.typography.titleMedium, color = tone.content)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(e.item.name, style = MaterialTheme.typography.titleMedium, color = tone.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                e.planned.quantity?.let { Text(formatWithUnit(it, e.item.unit), style = MaterialTheme.typography.bodyMedium, color = sub) }
                NextDayLine(e.planned.dateTime, tone.content, Modifier.padding(top = 2.dp))
                StateLine(e, tone.content, Modifier.padding(top = 2.dp))
                if (lacking) StatusLine("Stock insuffisant", R.drawable.ic_warning, tone.content, Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** Edits one day: the same cards and answers as "Aujourd'hui"; "Reporter" only makes sense for today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayEditor(
    date: LocalDate, entries: List<TodayEntry>, extras: List<OneOffEntry>, lines: List<ItemLine>,
    today: LocalDate, actions: EntryActions, onBack: () -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    if (adding) {
        OneOffScreen(lines, date, { id, q, at -> actions.onAddOneOff(id, q, at); adding = false }) { adding = false }
        return
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(formatLongDay(date)) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Retour") } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (entries.isEmpty() && extras.isEmpty()) item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Illustration(Drawing.FREE_DAY, 110.dp)
                    Text("Aucun rappel ce jour-là.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            timeline(entries, actions, allowPostpone = date == today, extras = extras, allowDone = date <= today)
            if (date <= today && lines.isNotEmpty()) {
                item(key = "add-one-off") {
                    FilledTonalButton({ adding = true }, Modifier.padding(top = 8.dp), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                        Icon(painterResource(R.drawable.ic_add), contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text("Ajout ponctuel")
                    }
                }
            }
        }
    }
}
