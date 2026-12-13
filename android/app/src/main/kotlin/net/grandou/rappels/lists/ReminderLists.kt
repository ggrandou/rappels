package net.grandou.rappels.lists

import java.time.LocalDate
import java.time.LocalTime
import net.grandou.rappels.data.IntervalUnit
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.Schedule
import net.grandou.rappels.data.ScheduleTime
import net.grandou.rappels.recognize.searchWords

/** Whether a suggested reminder counts what is left: never, if the user says how much there is, or always. */
enum class StockUse { NONE, OPTIONAL, ALWAYS }

/**
 * A reminder proposed for an object. [every] periods between two times, null when there is no rhythm (something to
 * keep in stock only). Rhythms are suggestions the user checks, never medical ones.
 */
data class ReminderTemplate(
    val name: String,
    val icon: String,
    val every: Int? = null,
    val period: IntervalUnit = IntervalUnit.MONTH,
    val unit: String = "unité",
    val stock: StockUse = StockUse.NONE,
    /** Without a rhythm, warn when this much or less is left. */
    val alert: Int? = null,
)

/** The reminders proposed for one object, known by its drawings ([icons]) and names ([words]). */
data class ReminderList(
    val key: String, val label: String, val icons: List<String>, val words: List<String>,
    val reminders: List<ReminderTemplate>,
)

/** A reminder ready to be created. */
data class NewReminder(val item: Item, val stock: Double?, val schedule: Schedule?, val times: List<ScheduleTime>)

object ReminderMatch {
    private const val MIN_TYPED = 4

    /** The lists for an object named [name] or drawn by one of [icons]. */
    fun find(lists: List<ReminderList>, name: String, icons: Collection<String>): List<ReminderList> {
        val typed = searchWords(name)
        val start = typed.joinToString(" ")
        return lists.filter { list ->
            list.icons.any { it in icons } || list.words.any { alias ->
                val words = searchWords(alias)
                typed.containsAll(words) || start.length >= MIN_TYPED && words.joinToString(" ").startsWith(start)
            }
        }
    }
}

val DEFAULT_REMINDER_TIME: LocalTime = LocalTime.of(9, 0)

/** The first time proposed: one period from [today], as if the thing had just been done. */
fun firstDate(today: LocalDate, every: Int, period: IntervalUnit): LocalDate = when (period) {
    IntervalUnit.DAY -> today.plusDays(every.toLong())
    IntervalUnit.WEEK -> today.plusWeeks(every.toLong())
    IntervalUnit.MONTH -> today.plusMonths(every.toLong())
    IntervalUnit.YEAR -> today.plusYears(every.toLong())
}

/** What to create for [template], with the rhythm chosen and the [stock] given, if any. */
fun ReminderTemplate.create(every: Int?, period: IntervalUnit, first: LocalDate, stock: Double?): NewReminder {
    val tracked = this.stock != StockUse.NONE && stock != null
    val item = Item(
        name = name, icon = icon, unit = unit, trackStock = tracked,
        thresholdUnits = alert?.toDouble()?.takeIf { tracked },
    )
    val schedule = every?.let { Schedule(itemId = 0, interval = it, intervalUnit = period, startDate = first) }
    val times = if (schedule == null) emptyList()
    else listOf(ScheduleTime(scheduleId = 0, time = DEFAULT_REMINDER_TIME, quantity = 1.0.takeIf { tracked }))
    return NewReminder(item, stock.takeIf { tracked }, schedule, times)
}
