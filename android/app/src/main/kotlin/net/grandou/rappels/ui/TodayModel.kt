package net.grandou.rappels.ui

import java.time.LocalTime
import net.grandou.rappels.engine.LogicalDay
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.Occurrence
import net.grandou.rappels.data.ScheduleWithTimes
import net.grandou.rappels.data.Status
import net.grandou.rappels.engine.PlannedOccurrence
import net.grandou.rappels.engine.RecurrenceEngine
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** "Postpone" delays the reminder by this much. */

/** Where a planned occurrence of today stands. */
enum class EntryState {
    /** Planned later today. */
    UPCOMING,
    /** Time has come (or a postponement has ended): waiting for an answer. Stays so, shown as late, until the end of the day. */
    DUE,
    /** Postponed, the new reminder is still ahead. */
    SNOOZED,
    DONE,
    SKIPPED,
    /** Left without answer past its day: a row written by the engine, never derived for today. */
    MISSED,
}

/** One line of the "Aujourd'hui" screen: a planned occurrence, its item and the journal row if the user acted. */
data class TodayEntry(
    val planned: PlannedOccurrence,
    val item: Item,
    val row: Occurrence?,
    val state: EntryState,
    /** Read from the journal only: the rhythm that planned it no longer exists. */
    val journalOnly: Boolean = false,
) {
    val key: String get() = "${planned.scheduleTimeId}-${planned.date}"

    /** An answer can be given or changed: not for a deleted item, nor once the rhythm is gone. */
    val editable: Boolean get() = !item.archived && !journalOnly

    /** Can still be answered "done" or "skipped". */
    val actionable: Boolean get() = state != EntryState.DONE && state != EntryState.SKIPPED
}

/**
 * Today's planned occurrences of the given items, in time order, with their state at [now].
 * Pure function, tested on the JVM. [rows] are the journal rows of today's planned occurrences.
 */
fun buildToday(
    items: List<Item>,
    schedules: List<ScheduleWithTimes>,
    rows: List<Occurrence>,
    now: LocalDateTime,
    zone: ZoneId = ZoneId.systemDefault(),
    dayStart: LocalTime = LocalTime.MIDNIGHT,
): List<TodayEntry> = buildDay(items, schedules, rows, LogicalDay.of(now, dayStart), now, zone, dayStart)

/**
 * Planned occurrences of any [date], with their state at [now]. Same rules as today for the current day;
 * on a past day, whatever was not answered counts as missed (the alarm engine writes the row later, or never
 * for old days); on a future day, nothing is late. A day starts at [dayStart] (see [LogicalDay]); [rows] are the
 * journal rows of its planned occurrences (others are ignored).
 */
fun buildDay(
    items: List<Item>,
    schedules: List<ScheduleWithTimes>,
    rows: List<Occurrence>,
    date: LocalDate,
    now: LocalDateTime,
    zone: ZoneId = ZoneId.systemDefault(),
    dayStart: LocalTime = LocalTime.MIDNIGHT,
): List<TodayEntry> {
    val byId = items.associateBy { it.id }
    val rowByKey = rows.filter { it.scheduleTimeId != null && it.scheduledDate != null }
        .associateBy { it.scheduleTimeId!! to it.scheduledDate!! }
    val nowMillis = now.atZone(zone).toInstant().toEpochMilli()
    val past = date < LogicalDay.of(now, dayStart)
    return LogicalDay.occurrences(schedules, date, date, dayStart).mapNotNull { planned ->
        val item = byId[planned.itemId] ?: return@mapNotNull null
        val row = rowByKey[planned.scheduleTimeId to planned.date]
        val state = when (row?.status) {
            Status.DONE -> EntryState.DONE
            Status.SKIPPED -> EntryState.SKIPPED
            Status.MISSED -> EntryState.MISSED
            Status.SNOOZED -> when {
                past -> EntryState.MISSED
                (row.snoozedUntil ?: 0L) <= nowMillis -> EntryState.DUE
                else -> EntryState.SNOOZED
            }
            null -> when {
                past -> EntryState.MISSED
                planned.dateTime > now -> EntryState.UPCOMING
                else -> EntryState.DUE
            }
        }
        TodayEntry(planned, item, row, state)
    }
}

/**
 * A day as it is shown: what the rhythms of the [items] plan, plus what the journal alone tells. Past a deletion,
 * of a rhythm (rows detached from it) or of an item ([archived]), only the answered intakes are left: a deleted
 * item plans nothing, so nothing of it is ever missed afterwards.
 */
fun buildHistoryDay(
    items: List<Item>,
    archived: List<Item>,
    schedules: List<ScheduleWithTimes>,
    rows: List<Occurrence>,
    date: LocalDate,
    now: LocalDateTime,
    zone: ZoneId = ZoneId.systemDefault(),
    dayStart: LocalTime = LocalTime.MIDNIGHT,
): List<TodayEntry> {
    val planned = buildDay(items, schedules, rows, date, now, zone, dayStart)
    val today = LogicalDay.of(now, dayStart)
    if (date > today) return planned
    val active = items.associateBy { it.id }
    val deleted = archived.associateBy { it.id }
    val journal = rows.mapNotNull { r ->
        val day = r.scheduledDate ?: return@mapNotNull null // one-off intakes are listed apart
        val time = r.scheduledTime ?: LocalTime.NOON
        if (LogicalDay.of(day.atTime(time), dayStart) != date) return@mapNotNull null
        val item = deleted[r.itemId] ?: active[r.itemId]?.takeIf { r.scheduleTimeId == null } ?: return@mapNotNull null
        val state = when (r.status) {
            Status.DONE -> EntryState.DONE
            Status.SKIPPED -> EntryState.SKIPPED
            Status.MISSED -> EntryState.MISSED
            // Postponed and never answered: missed once its day is over, nothing to show before
            Status.SNOOZED -> if (date < today) EntryState.MISSED else return@mapNotNull null
        }
        // A negative time id: no rhythm, and a key of its own
        TodayEntry(PlannedOccurrence(r.itemId, 0, -r.id, day, time, r.quantity), item, r, state, journalOnly = true)
    }
    return if (journal.isEmpty()) planned else (planned + journal).sortedBy { it.planned.dateTime }
}

/** What an item took: number of intakes and first / last (user's) day. */
data class IntakeStats(val count: Int, val first: LocalDate, val last: LocalDate)

/** Intakes answered "done" by item. Planned ones count on their scheduled day, one-offs on the day they were taken. */
fun intakeStats(rows: List<Occurrence>, zone: ZoneId = ZoneId.systemDefault(), dayStart: LocalTime = LocalTime.MIDNIGHT): Map<Long, IntakeStats> =
    rows.filter { it.status == Status.DONE }.groupBy { it.itemId }.mapValues { (_, list) ->
        val days = list.map { r ->
            val moment = r.scheduledDate?.atTime(r.scheduledTime ?: LocalTime.NOON)
                ?: Instant.ofEpochMilli(r.timestamp).atZone(zone).toLocalDateTime()
            LogicalDay.of(moment, dayStart)
        }
        IntakeStats(list.size, days.min(), days.max())
    }

/** A one-off ("extra") intake: outside any schedule, always done. */
data class OneOffEntry(val row: Occurrence, val item: Item) {
    val key: String get() = "extra-${row.id}"
}

/** Pairs one-off rows with their items (rows of unknown items are dropped), in time order. */
fun buildOneOffs(items: List<Item>, rows: List<Occurrence>): List<OneOffEntry> {
    val byId = items.associateBy { it.id }
    return rows.sortedBy { it.timestamp }.mapNotNull { r -> byId[r.itemId]?.let { OneOffEntry(r, it) } }
}

/** One card of a day's list: a planned occurrence or a one-off entry. */
sealed interface TimelineLine {
    val key: String

    data class Planned(val entry: TodayEntry) : TimelineLine {
        override val key: String get() = entry.key
    }

    data class OneOff(val entry: OneOffEntry) : TimelineLine {
        override val key: String get() = entry.key
    }
}

/**
 * A day's list in time order, whatever the state: planned occurrences at their scheduled time, one-off entries
 * at the time they were taken. At the same time, planned ones come first.
 */
fun buildTimeline(entries: List<TodayEntry>, extras: List<OneOffEntry>, zone: ZoneId = ZoneId.systemDefault()): List<TimelineLine> =
    (entries.map { it.planned.dateTime to TimelineLine.Planned(it) } +
        extras.map { Instant.ofEpochMilli(it.row.timestamp).atZone(zone).toLocalDateTime() to TimelineLine.OneOff(it) })
        .sortedBy { it.first }
        .map { it.second }

/** Epoch-ms bounds [start, end) of the day named [date], which starts at [dayStart]. */
fun dayBounds(date: LocalDate, zone: ZoneId = ZoneId.systemDefault(), dayStart: LocalTime = LocalTime.MIDNIGHT): Pair<Long, Long> {
    fun startOf(d: LocalDate) = d.atTime(dayStart).atZone(zone).toInstant().toEpochMilli()
    return startOf(date) to startOf(date.plusDays(1))
}
