package net.grandou.rappels.ui

import net.grandou.rappels.data.Item
import net.grandou.rappels.data.Occurrence
import net.grandou.rappels.data.Recurrence
import net.grandou.rappels.data.Schedule
import net.grandou.rappels.data.ScheduleTime
import net.grandou.rappels.data.ScheduleWithTimes
import net.grandou.rappels.data.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

class TodayModelTest {
    private val date = LocalDate.parse("2026-03-10")
    private fun at(t: String) = LocalDateTime.of(date, LocalTime.parse(t))
    private val item = Item(id = 1, name = "Test")
    private val schedule = ScheduleWithTimes(
        Schedule(id = 1, itemId = 1, recurrence = Recurrence.PERIODIC, startDate = LocalDate.parse("2026-03-01")),
        listOf(
            ScheduleTime(id = 10, scheduleId = 1, time = LocalTime.of(8, 0), quantity = 1.0),
            ScheduleTime(id = 11, scheduleId = 1, time = LocalTime.of(20, 0), quantity = 1.0),
        ),
    )

    private fun row(timeId: Long, status: Status, snoozedUntil: Long? = null) = Occurrence(
        itemId = 1, scheduleTimeId = timeId, scheduledDate = date, scheduledTime = LocalTime.of(8, 0),
        status = status, timestamp = 0, snoozedUntil = snoozedUntil,
    )

    private fun states(now: String, vararg rows: Occurrence) =
        buildToday(listOf(item), listOf(schedule), rows.toList(), at(now), ZoneOffset.UTC).map { it.state }

    @Test fun upcomingThenDueAllDay() {
        assertEquals(listOf(EntryState.UPCOMING, EntryState.UPCOMING), states("07:00"))
        assertEquals(listOf(EntryState.DUE, EntryState.UPCOMING), states("08:00"))
        // A late occurrence stays due until the end of the day: it is not "missed" before the next day.
        assertEquals(listOf(EntryState.DUE, EntryState.UPCOMING), states("19:59"))
        assertEquals(listOf(EntryState.DUE, EntryState.DUE), states("23:59"))
    }

    @Test fun answersFromTheJournal() {
        assertEquals(listOf(EntryState.DONE, EntryState.UPCOMING), states("07:00", row(10, Status.DONE)))
        assertEquals(listOf(EntryState.SKIPPED, EntryState.DUE), states("20:30", row(10, Status.SKIPPED)))
        assertEquals(listOf(EntryState.MISSED, EntryState.UPCOMING), states("09:00", row(10, Status.MISSED)))
    }

    @Test fun snoozeEndsAtItsInstant() {
        val until = at("08:30").toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals(EntryState.SNOOZED, states("08:10", row(10, Status.SNOOZED, until))[0])
        assertEquals(EntryState.DUE, states("08:30", row(10, Status.SNOOZED, until))[0])
    }

    @Test fun orderedByTimeAndLinkedToItem() {
        val list = buildToday(listOf(item), listOf(schedule), emptyList(), at("07:00"), ZoneOffset.UTC)
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), list.map { it.planned.time })
        assertTrue(list.all { it.item == item && it.row == null })
    }

    @Test fun unknownOrArchivedItemIsIgnored() {
        assertTrue(buildToday(emptyList(), listOf(schedule), emptyList(), at("07:00"), ZoneOffset.UTC).isEmpty())
    }

    private fun dayStates(day: String, now: String, vararg rows: Occurrence) =
        buildDay(listOf(item), listOf(schedule), rows.toList(), LocalDate.parse(day), at(now), ZoneOffset.UTC).map { it.state }

    @Test fun pastDayUnansweredIsMissed() {
        val past = row(10, Status.DONE).copy(scheduledDate = LocalDate.parse("2026-03-09"))
        assertEquals(listOf(EntryState.DONE, EntryState.MISSED), dayStates("2026-03-09", "07:00", past))
        val snoozed = row(11, Status.SNOOZED, 0).copy(scheduledDate = LocalDate.parse("2026-03-09"))
        assertEquals(listOf(EntryState.MISSED, EntryState.MISSED), dayStates("2026-03-09", "07:00", snoozed))
    }

    private fun history(day: String, items: List<Item>, deleted: List<Item>, vararg rows: Occurrence) =
        buildHistoryDay(items, deleted, listOf(schedule), rows.toList(), LocalDate.parse(day), at("21:00"), ZoneOffset.UTC)

    @Test fun deletedItemKeepsItsIntakesAndPlansNothing() {
        val gone = item.copy(archived = true)
        val list = history("2026-03-10", emptyList(), listOf(gone), row(10, Status.DONE).copy(id = 5))
        assertEquals(listOf(EntryState.DONE), list.map { it.state })
        assertTrue(!list[0].editable)
        assertTrue(history("2026-03-09", emptyList(), listOf(gone)).isEmpty())
    }

    @Test fun intakeOfADeletedRhythmStaysInTheHistory() {
        val detached = row(10, Status.DONE).copy(id = 5, scheduleTimeId = null)
        val list = history("2026-03-10", listOf(item), emptyList(), detached)
        assertEquals(listOf(EntryState.DUE, EntryState.DONE, EntryState.DUE), list.map { it.state })
        assertEquals(listOf(false, true, false), list.map { it.journalOnly })
        assertEquals(3, list.map { it.key }.toSet().size)
    }

    @Test fun journalAloneShowsNothingToComeNorPostponedToday() {
        val future = row(10, Status.SKIPPED).copy(id = 5, scheduleTimeId = null, scheduledDate = LocalDate.parse("2026-03-11"))
        assertEquals(2, history("2026-03-11", listOf(item), emptyList(), future).size)
        val snoozed = row(10, Status.SNOOZED, 0).copy(id = 6, scheduleTimeId = null)
        assertEquals(2, history("2026-03-10", listOf(item), emptyList(), snoozed).size)
    }

    @Test fun futureDayIsUpcoming() {
        assertEquals(listOf(EntryState.UPCOMING, EntryState.UPCOMING), dayStates("2026-03-11", "23:00"))
    }

    @Test fun daySummaryCountsStates() {
        val list = buildDay(listOf(item), listOf(schedule), listOf(row(10, Status.DONE)), date, at("21:00"), ZoneOffset.UTC)
        assertEquals("2 rappels : 1 fait, 1 en retard", daySummary(list))
        assertEquals("", daySummary(emptyList()))
    }

    @Test fun lacksStockFromTheRunOutDayOn() {
        val e = buildDay(listOf(item), listOf(schedule), emptyList(), LocalDate.parse("2026-03-12"), at("07:00"), ZoneOffset.UTC)
        assertTrue(lacksStock(e[0], mapOf(1L to LocalDate.parse("2026-03-12"))))
        assertTrue(!lacksStock(e[0], mapOf(1L to LocalDate.parse("2026-03-13"))))
        assertTrue(!lacksStock(e[0], emptyMap()))
        val past = buildDay(listOf(item), listOf(schedule), emptyList(), LocalDate.parse("2026-03-09"), at("07:00"), ZoneOffset.UTC)
        assertTrue(!lacksStock(past[0], mapOf(1L to LocalDate.parse("2026-03-01"))))
    }

    @Test fun oneOffsAreOrderedAndLinkedToTheirItem() {
        fun extra(id: Long, itemId: Long, ts: Long) = Occurrence(id = id, itemId = itemId, status = Status.DONE, timestamp = ts)
        val list = buildOneOffs(listOf(item), listOf(extra(2, 1, 200), extra(1, 1, 100), extra(3, 99, 150)))
        assertEquals(listOf(1L, 2L), list.map { it.row.id })
    }

    @Test fun timelineMixesPlannedAndOneOffsByTimeWhateverTheState() {
        val planned = buildDay(listOf(item), listOf(schedule), listOf(row(11, Status.DONE)), date, at("21:00"), ZoneOffset.UTC)
        fun extra(id: Long, time: String) = Occurrence(
            id = id, itemId = 1, status = Status.DONE, timestamp = at(time).toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        val extras = buildOneOffs(listOf(item), listOf(extra(1, "07:00"), extra(2, "08:00"), extra(3, "12:00")))
        assertEquals(
            listOf("extra-1", planned[0].key, "extra-2", "extra-3", planned[1].key),
            buildTimeline(planned, extras, ZoneOffset.UTC).map { it.key },
        )
    }

    @Test fun intakeStatsCountsDoneOnly() {
        val plannedA = row(10, Status.DONE).copy(scheduledDate = LocalDate.parse("2026-03-02"))
        val plannedB = row(10, Status.DONE).copy(scheduledDate = LocalDate.parse("2026-03-09"))
        val skipped = row(11, Status.SKIPPED)
        val missed = row(11, Status.MISSED)
        // One-off taken on 2026-03-05 at noon (UTC)
        val oneOff = Occurrence(
            itemId = 1, status = Status.DONE, quantity = 1.0,
            timestamp = LocalDateTime.parse("2026-03-05T12:00:00").toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        val stats = intakeStats(listOf(plannedB, skipped, plannedA, missed, oneOff), ZoneOffset.UTC)[1L]!!
        assertEquals(3, stats.count)
        assertEquals(LocalDate.parse("2026-03-02"), stats.first)
        assertEquals(LocalDate.parse("2026-03-09"), stats.last)
        assertTrue(intakeStats(listOf(skipped, missed), ZoneOffset.UTC).isEmpty())
    }
}
