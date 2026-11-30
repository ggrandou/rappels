package net.grandou.rappels.engine

import net.grandou.rappels.data.Item
import net.grandou.rappels.data.Occurrence
import net.grandou.rappels.data.Recurrence
import net.grandou.rappels.data.Schedule
import net.grandou.rappels.data.ScheduleTime
import net.grandou.rappels.data.ScheduleWithTimes
import net.grandou.rappels.data.Status
import net.grandou.rappels.ui.EntryState
import net.grandou.rappels.ui.OneOffEntry
import net.grandou.rappels.ui.buildDay
import net.grandou.rappels.ui.buildTimeline
import net.grandou.rappels.ui.buildToday
import net.grandou.rappels.ui.dayBounds
import net.grandou.rappels.ui.dayStartExample
import net.grandou.rappels.ui.lacksStock
import net.grandou.rappels.ui.nextDayLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** A day starting at 05:00: a 02:00 reminder belongs to the evening before. */
class LogicalDayTest {
    private val zone = ZoneOffset.UTC
    private val five = LocalTime.of(5, 0)
    private val sunday = LocalDate.parse("2026-03-08")
    private val monday = sunday.plusDays(1)
    private val item = Item(id = 1, name = "Test")
    private fun time(id: Long, hour: Int) = ScheduleTime(id = id, scheduleId = 1, time = LocalTime.of(hour, 0), quantity = 1.0)
    private val daily = ScheduleWithTimes(
        Schedule(id = 1, itemId = 1, recurrence = Recurrence.PERIODIC, startDate = LocalDate.parse("2026-03-01")),
        listOf(time(2, 2), time(8, 8), time(22, 22)),
    )

    private fun at(d: LocalDate, t: String) = LocalDateTime.of(d, LocalTime.parse(t))
    private fun ms(d: LocalDate, t: String) = at(d, t).toInstant(zone).toEpochMilli()
    private fun row(timeId: Long, status: Status, date: LocalDate, hour: Int, snoozedUntil: Long? = null) = Occurrence(
        id = timeId * 100 + date.dayOfMonth, itemId = 1, scheduleTimeId = timeId, scheduledDate = date,
        scheduledTime = LocalTime.of(hour, 0), status = status, timestamp = 0, snoozedUntil = snoozedUntil,
    )

    private fun today(now: LocalDateTime, vararg rows: Occurrence) =
        buildToday(listOf(item), listOf(daily), rows.toList(), now, zone, five)

    @Test fun theDayChangesAtItsStart() {
        assertEquals(sunday, LogicalDay.of(at(monday, "04:59"), five))
        assertEquals(monday, LogicalDay.of(at(monday, "05:00"), five))
        assertEquals(monday, LogicalDay.of(at(monday, "00:00"), LocalTime.MIDNIGHT))
        assertEquals(monday, LogicalDay.realDate(sunday, LocalTime.of(2, 0), five))
        assertEquals(sunday, LogicalDay.realDate(sunday, five, five))
    }

    @Test fun theDayStartIsPreciseToTheMinute() {
        val halfPastFive = LocalTime.of(5, 30)
        assertEquals(sunday, LogicalDay.of(at(monday, "05:29"), halfPastFive))
        assertEquals(monday, LogicalDay.of(at(monday, "05:30"), halfPastFive))
        assertEquals(ms(sunday, "05:30") to ms(monday, "05:30"), dayBounds(sunday, zone, halfPastFive))
        assertEquals("La journée du dimanche va du dimanche à 05:30 au lundi à 05:30.", dayStartExample(halfPastFive))
    }

    @Test fun theNightComesLastWithItsRealDate() {
        val list = today(at(sunday, "09:00"))
        assertEquals(listOf(at(sunday, "08:00"), at(sunday, "22:00"), at(monday, "02:00")), list.map { it.planned.dateTime })
        assertEquals(listOf(EntryState.DUE, EntryState.UPCOMING, EntryState.UPCOMING), list.map { it.state })
    }

    @Test fun theEveningStaysAnswerableAfterMidnight() {
        // Rows of the real dates of both nights: only the one of Sunday's evening counts
        val lastNight = row(2, Status.DONE, sunday, 2)
        val list = today(at(monday, "02:30"), lastNight)
        assertEquals(listOf(EntryState.DUE, EntryState.DUE, EntryState.DUE), list.map { it.state })
        val after = buildDay(listOf(item), listOf(daily), emptyList(), sunday, at(monday, "05:00"), zone, five)
        assertEquals(listOf(EntryState.MISSED, EntryState.MISSED, EntryState.MISSED), after.map { it.state })
    }

    @Test fun aWeekdayRhythmKeepsItsRealDay() {
        // "Mondays at 02:00": rings in the night from Sunday to Monday, listed on Sunday
        val mondays = ScheduleWithTimes(daily.schedule.copy(recurrence = Recurrence.WEEKDAYS, weekdays = 1), listOf(time(2, 2)))
        val found = LogicalDay.occurrences(listOf(mondays), sunday, monday, five)
        assertEquals(listOf(at(monday, "02:00")), found.map { it.dateTime })
        assertEquals(sunday, LogicalDay.of(found[0].dateTime, five))
    }

    @Test fun missedWaitsForTheEndOfTheDay() {
        // Closing Sunday: its evening and the night that followed, not the night before it
        val missed = AlarmPlanner.toMarkMissed(listOf(daily), emptyList(), sunday, monday, five)
        assertEquals(listOf(at(sunday, "08:00"), at(sunday, "22:00"), at(monday, "02:00")), missed.map { it.dateTime })
    }

    @Test fun wakesAtTheDayStartAndFollowsPostponementsPastMidnight() {
        val schedules = listOf(daily)
        assertEquals(ms(monday, "02:00"), AlarmPlanner.nextWake(schedules, emptyList(), at(sunday, "23:00"), zone, five))
        val night = row(2, Status.DONE, monday, 2)
        assertEquals(ms(monday, "05:00"), AlarmPlanner.nextWake(schedules, listOf(night), at(monday, "02:10"), zone, five))
        val snoozed = row(22, Status.SNOOZED, sunday, 22, ms(monday, "00:15"))
        assertEquals(ms(monday, "00:15"), AlarmPlanner.nextWake(schedules, listOf(snoozed, night), at(sunday, "23:45"), zone, five))
        assertEquals(ms(monday, "08:00"), AlarmPlanner.nextReminder(schedules, listOf(night), at(monday, "02:10"), zone, five))
    }

    @Test fun aReminderExactlyAtTheDayStartBelongsToTheNewDay() {
        val atFive = ScheduleWithTimes(daily.schedule, listOf(time(5, 5)))
        assertEquals(ms(monday, "05:00"), AlarmPlanner.nextReminder(listOf(atFive), emptyList(), at(monday, "04:00"), zone, five))
    }

    @Test fun clockCleanUpKeepsTheNightOfTheDayBefore() {
        val lastNight = row(2, Status.MISSED, monday, 2) // Sunday's night: over once it is Monday
        val morning = row(8, Status.MISSED, monday, 8)
        val nextNight = row(2, Status.MISSED, monday.plusDays(1), 2)
        assertEquals(listOf(morning, nextNight), AlarmPlanner.notOver(listOf(lastNight, morning, nextNight), monday, five))
        assertEquals(3, AlarmPlanner.notOver(listOf(lastNight, morning, nextNight), monday, LocalTime.MIDNIGHT).size)
    }

    @Test fun oneOffsAreSortedAfterTheEvening() {
        val planned = today(at(sunday, "09:00"))
        val extra = OneOffEntry(Occurrence(id = 1, itemId = 1, status = Status.DONE, timestamp = ms(monday, "01:00")), item)
        assertEquals(
            listOf(planned[0].key, planned[1].key, extra.key, planned[2].key),
            buildTimeline(planned, listOf(extra), zone).map { it.key },
        )
        assertEquals(ms(sunday, "05:00") to ms(monday, "05:00"), dayBounds(sunday, zone, five))
    }

    @Test fun stockCountsByDay() {
        // At 01:00 on Monday, Sunday's 22:00 (still unanswered) and the coming 02:00 are the two doses covered
        val from = LogicalDay.of(at(monday, "01:00"), five).atTime(five)
        val pending = StockCalculator.coverage(2.0, listOf(daily), from, exclude = { it.date == sunday && it.time.hour == 8 }, dayStart = five)!!
        assertEquals(monday, pending.runOutDate)
        assertEquals(1, pending.days)
        // Missing the 02:00 dose means running out on the evening's day
        val night = StockCalculator.coverage(2.0, listOf(daily), at(sunday, "05:00"), dayStart = five)!!
        assertEquals(sunday, night.runOutDate)
        assertEquals(0, night.days)
        val entries = today(at(sunday, "09:00"))
        assertEquals(true, lacksStock(entries[2], mapOf(1L to sunday), five))
    }

    @Test fun nextDayLabelSaysWhenItReallyIs() {
        assertEquals("Nuit de dimanche à lundi", nextDayLabel(at(monday, "02:00"), five))
        assertNull(nextDayLabel(at(sunday, "22:00"), five))
        assertNull(nextDayLabel(at(monday, "02:00"), LocalTime.MIDNIGHT))
        // Night worker: the day starts at 14:00, the morning is no longer "the night"
        assertEquals("Le lendemain (lundi)", nextDayLabel(at(monday, "10:00"), LocalTime.of(14, 0)))
        assertEquals("Nuit de samedi à dimanche", nextDayLabel(at(sunday, "00:00"), LocalTime.of(14, 0)))
    }
}
