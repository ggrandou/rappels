package net.grandou.rappels.engine

import net.grandou.rappels.data.Occurrence
import net.grandou.rappels.data.ScheduleWithTimes
import net.grandou.rappels.data.Status
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * What the alarm engine has to decide, as pure functions (no Android dependency, tested on the JVM).
 * The Android side (`reminders/ReminderEngine`) only reads the database, calls these and acts.
 */
object AlarmPlanner {
    /** Rarer reminders are looked for again at each day change. */
    private const val NEXT_REMINDER_HORIZON_DAYS = 400

    /**
     * Planned occurrences of the days from [from] to the day before [today] that never got a final answer
     * (no journal row, or still postponed): they become "missed" the day after. [schedules] are the active ones.
     */
    fun toMarkMissed(
        schedules: List<ScheduleWithTimes>,
        rows: List<Occurrence>,
        from: LocalDate,
        today: LocalDate,
        dayStart: LocalTime = LocalTime.MIDNIGHT,
    ): List<PlannedOccurrence> {
        if (from >= today) return emptyList()
        val status = rows.filter { it.scheduleTimeId != null && it.scheduledDate != null }
            .associate { (it.scheduleTimeId!! to it.scheduledDate!!) to it.status }
        return LogicalDay.occurrences(schedules, from, today.minusDays(1), dayStart).filter {
            val s = status[it.scheduleTimeId to it.date]
            s == null || s == Status.SNOOZED
        }
    }

    /** Among the journal [rows] of planned occurrences, those of the day [today] or later. */
    fun notOver(rows: List<Occurrence>, today: LocalDate, dayStart: LocalTime): List<Occurrence> =
        rows.filter { r ->
            val date = r.scheduledDate ?: return@filter false
            // Without a time (not written by this app), the row counts on its real date
            val time = r.scheduledTime ?: dayStart
            LogicalDay.of(date.atTime(time), dayStart) >= today
        }

    /**
     * Instant (epoch ms) of the next time the engine has to run after [now]: the earliest of the next reminder of
     * today and the day change, at [dayStart] (unanswered occurrences become missed). [todayRows] are the journal
     * rows of today's planned occurrences.
     */
    fun nextWake(
        schedules: List<ScheduleWithTimes>,
        todayRows: List<Occurrence>,
        now: LocalDateTime,
        zone: ZoneId,
        dayStart: LocalTime = LocalTime.MIDNIGHT,
    ): Long {
        val dayChange = endOfDay(now, dayStart).atZone(zone).toInstant().toEpochMilli()
        return remindersLeftToday(schedules, todayRows, now, zone, dayStart).minOrNull()?.coerceAtMost(dayChange) ?: dayChange
    }

    /** Instant (epoch ms) of the next reminder to show after [now], today or later; null if none is planned. */
    fun nextReminder(
        schedules: List<ScheduleWithTimes>,
        todayRows: List<Occurrence>,
        now: LocalDateTime,
        zone: ZoneId,
        dayStart: LocalTime = LocalTime.MIDNIGHT,
    ): Long? =
        remindersLeftToday(schedules, todayRows, now, zone, dayStart).minOrNull()
            // From just before the next day: one planned exactly at its start belongs to it
            ?: RecurrenceEngine.next(schedules, endOfDay(now, dayStart).minusNanos(1), NEXT_REMINDER_HORIZON_DAYS)
                ?.dateTime?.atZone(zone)?.toInstant()?.toEpochMilli()

    /** When the day of [now] ends and the next one starts. */
    private fun endOfDay(now: LocalDateTime, dayStart: LocalTime): LocalDateTime =
        LogicalDay.of(now, dayStart).plusDays(1).atTime(dayStart)

    /** Unanswered occurrences still ahead today, and ends of postponements before the day change. */
    private fun remindersLeftToday(
        schedules: List<ScheduleWithTimes>,
        todayRows: List<Occurrence>,
        now: LocalDateTime,
        zone: ZoneId,
        dayStart: LocalTime,
    ): List<Long> {
        val today = LogicalDay.of(now, dayStart)
        val nowMs = now.atZone(zone).toInstant().toEpochMilli()
        val dayChange = endOfDay(now, dayStart).atZone(zone).toInstant().toEpochMilli()
        val rowByKey = todayRows.filter { it.scheduleTimeId != null && it.scheduledDate != null }
            .associateBy { it.scheduleTimeId!! to it.scheduledDate!! }
        val planned = LogicalDay.occurrences(schedules, today, today, dayStart)
            .filter { it.dateTime > now && (it.scheduleTimeId to it.date) !in rowByKey }
            .map { it.dateTime.atZone(zone).toInstant().toEpochMilli() }
        val postponed = todayRows.filter { it.status == Status.SNOOZED }
            .mapNotNull { it.snoozedUntil }
            .filter { it > nowMs && it < dayChange }
        return planned + postponed
    }
}
