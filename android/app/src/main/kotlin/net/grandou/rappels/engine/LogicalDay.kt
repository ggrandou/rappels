package net.grandou.rappels.engine

import net.grandou.rappels.data.ScheduleWithTimes
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The day as the user lives it: it starts at a chosen time ("day start") instead of midnight, so that a 02:00
 * reminder can belong to the previous evening. The day named D runs from D at the day start (included) to D+1 at
 * the same time (excluded).
 *
 * Only a matter of grouping and of when a day is over: stored dates and times, schedules and ringing times stay
 * the real ones. Everything keyed by a date in the database (journal rows) uses the real date.
 */
object LogicalDay {
    /** The day that [moment] belongs to. */
    fun of(moment: LocalDateTime, dayStart: LocalTime): LocalDate =
        if (moment.toLocalTime() < dayStart) moment.toLocalDate().minusDays(1) else moment.toLocalDate()

    /** Real date of the wall-clock [time] within the day named [day]. */
    fun realDate(day: LocalDate, time: LocalTime, dayStart: LocalTime): LocalDate =
        if (time < dayStart) day.plusDays(1) else day

    /**
     * Planned occurrences of the days [from] to [to], both included, in chronological order. Their real dates
     * go from [from] to the day after [to].
     */
    fun occurrences(schedules: List<ScheduleWithTimes>, from: LocalDate, to: LocalDate, dayStart: LocalTime): List<PlannedOccurrence> {
        if (from > to) return emptyList()
        return RecurrenceEngine.occurrencesBetween(schedules, from, to.plusDays(1))
            .filter { of(it.dateTime, dayStart) in from..to }
    }
}
