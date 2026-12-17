package net.grandou.rappels.engine

import java.time.LocalTime
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.ScheduleWithTimes
import net.grandou.rappels.data.StockMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** How long the stock lasts. [days] and [runOutDate] are null when no planned dose is left uncovered. */
data class Coverage(
    /** Day of the first planned occurrence that the stock can no longer cover. */
    val runOutDate: LocalDate?,
    /** Number of days from today until [runOutDate]: 0 = the next dose is already missing. */
    val days: Int?,
    /**
     * Day of the last planned dose, when the stock covers them all because every rhythm ends within the
     * search horizon. Null otherwise: with [runOutDate] also null, the stock lasts beyond the horizon.
     */
    val lastDoseDate: LocalDate? = null,
    /**
     * Only with [lastDoseDate]: how long the stock would last if the rhythms that end last went on. Those
     * that ended earlier are not extended (e.g. the first step of a decreasing dose).
     */
    val ifContinued: Coverage? = null,
)

enum class StockLevel {
    /** The item does not track stock. */
    NOT_TRACKED,
    OK,
    /** Amber alert: running out soon. */
    LOW,
    /** Nothing left (or not enough for the next dose). */
    OUT,
}

/**
 * Stock computations: pure functions, no Android dependency. The stock itself is never stored:
 * it is the sum of the movements (`SUM(delta)`), passed here as a number. Rules in docs/schema.md.
 */
object StockCalculator {
    /**
     * Stock movement of "container finished", or null when the item cannot say it (no stock, no way to count
     * containers, nothing left). By container: one off. By unit with a lot size: the quantity is only approximate
     * (a 200-dose inhaler gives 195 or 210), so the opened box is taken to be the nearest multiple of the lot: 410
     * left of 600 gives -10, 395 gives +5 (the box went past its count), and a count already right gives 0.
     */
    fun finishDelta(item: Item, stock: Double): Double? {
        if (!item.trackStock || stock <= 1e-9) return null
        if (item.stockMode == StockMode.CONTAINERS) return if (stock >= 1.0 - 1e-9) -1.0 else null
        val lot = item.unitsPerPackage?.takeIf { it > 1.0 } ?: return null
        val rest = stock - Math.floor(stock / lot + 1e-9) * lot
        val target = stock - rest + if (rest > lot / 2 + 1e-9) lot else 0.0
        return target - stock
    }

    private const val EPSILON = 1e-9

    /** Movement to record when [quantity] is taken: null if the item does not track stock or there is no quantity. */
    fun consumptionDelta(item: Item, quantity: Double?): Double? =
        if (item.trackStock && item.stockMode == StockMode.UNITS && quantity != null && quantity > 0) -quantity else null

    /**
     * Simulates the planned doses from [from] on and finds when [stock] no longer covers one.
     * Only occurrences at or after [from] are consumed, except those for which [exclude] is true:
     * already answered, their movement is already in [stock]. Pass the start of the day as [from]
     * and today's answered occurrences as [exclude] to also count today's pending doses.
     * Days are those of [LogicalDay], starting at [dayStart].
     * Returns null if no dose with a quantity is planned within [horizonDays] (nothing to simulate).
     */
    fun coverage(
        stock: Double,
        schedules: List<ScheduleWithTimes>,
        from: LocalDateTime,
        horizonDays: Int = DEFAULT_HORIZON_DAYS,
        exclude: (PlannedOccurrence) -> Boolean = { false },
        dayStart: LocalTime = LocalTime.MIDNIGHT,
    ): Coverage? {
        val today = LogicalDay.of(from, dayStart)
        val doses = LogicalDay
            .occurrences(schedules, today, today.plusDays(horizonDays.toLong()), dayStart)
            .filter { it.dateTime >= from && !exclude(it) && (it.quantity ?: 0.0) > 0 }
        if (doses.isEmpty()) return null
        var remaining = stock
        for (dose in doses) {
            val q = dose.quantity!!
            if (remaining + EPSILON < q) {
                val day = LogicalDay.of(dose.dateTime, dayStart)
                return Coverage(day, ChronoUnit.DAYS.between(today, day).toInt())
            }
            remaining -= q
        }
        val end = today.plusDays(horizonDays.toLong())
        val consuming = schedules.filter { sw -> sw.schedule.active && sw.times.any { (it.quantity ?: 0.0) > 0 } }
        if (!consuming.all { sw -> sw.schedule.endDate?.let { it <= end } == true }) return Coverage(null, null)
        val lastEnd = consuming.maxOf { it.schedule.endDate!! }
        val continued = schedules.map {
            if (it.schedule.endDate == lastEnd) it.copy(schedule = it.schedule.copy(endDate = null)) else it
        }
        return Coverage(
            null, null,
            lastDoseDate = LogicalDay.of(doses.last().dateTime, dayStart),
            ifContinued = coverage(stock, continued, from, horizonDays, exclude, dayStart),
        )
    }

    /**
     * Level of an item: out of stock, low (the stock covers [Item.thresholdDays] days or fewer of its
     * schedules), or OK. Without any planned dose, falls back on [Item.thresholdUnits].
     */
    fun level(
        item: Item,
        stock: Double,
        schedules: List<ScheduleWithTimes>,
        from: LocalDateTime,
        exclude: (PlannedOccurrence) -> Boolean = { false },
        dayStart: LocalTime = LocalTime.MIDNIGHT,
    ): StockLevel {
        if (!item.trackStock) return StockLevel.NOT_TRACKED
        if (stock <= EPSILON) return StockLevel.OUT
        // Containers are not consumed by reminders: only the threshold in containers can raise the alert
        val cov = if (item.stockMode == StockMode.CONTAINERS) null
            else coverage(stock, schedules.filter { it.schedule.itemId == item.id }, from, exclude = exclude, dayStart = dayStart)
        if (cov == null) {
            val threshold = item.thresholdUnits
            return if (threshold != null && stock < threshold) StockLevel.LOW else StockLevel.OK
        }
        val days = cov.days ?: return StockLevel.OK
        return when {
            days == 0 -> StockLevel.OUT
            days <= item.thresholdDays -> StockLevel.LOW
            else -> StockLevel.OK
        }
    }

    const val DEFAULT_HORIZON_DAYS = 366
}
