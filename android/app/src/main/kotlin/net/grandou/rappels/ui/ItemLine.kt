package net.grandou.rappels.ui

import java.time.LocalTime
import net.grandou.rappels.engine.LogicalDay
import net.grandou.rappels.data.Item
import net.grandou.rappels.data.ItemWithStock
import net.grandou.rappels.data.ScheduleWithTimes
import net.grandou.rappels.data.StockMode
import net.grandou.rappels.engine.Coverage
import net.grandou.rappels.engine.PlannedOccurrence
import net.grandou.rappels.engine.RecurrenceEngine
import net.grandou.rappels.engine.StockCalculator
import net.grandou.rappels.engine.StockLevel
import java.time.LocalDate
import java.time.LocalDateTime

/** Everything a list row or the detail screen shows about an item, computed once from the database. */
data class ItemLine(
    val item: Item,
    val stock: Double,
    val level: StockLevel,
    val coverage: Coverage?,
    val schedules: List<ScheduleWithTimes>,
    /** Next planned occurrence strictly after "now", all schedules together; null if none. */
    val next: PlannedOccurrence?,
) {
    /** Low or out of stock: shown first, flagged in amber. */
    val needsAttention: Boolean get() = item.alertStock && (level == StockLevel.LOW || level == StockLevel.OUT)
}

/**
 * [handled]: today's planned occurrences already answered, as (schedule time id, date). Their stock movement is
 * already in the stock, and they are not "next". Pending doses of today count in the coverage.
 */
fun buildLine(
    row: ItemWithStock,
    allSchedules: List<ScheduleWithTimes>,
    now: LocalDateTime,
    handled: Set<Pair<Long, LocalDate>> = emptySet(),
    dayStart: LocalTime = LocalTime.MIDNIGHT,
): ItemLine {
    val mine = allSchedules.filter { it.schedule.itemId == row.item.id }.sortedBy { it.schedule.id }
    val exclude = { o: PlannedOccurrence -> (o.scheduleTimeId to o.date) in handled }
    val startOfDay = LogicalDay.of(now, dayStart).atTime(dayStart)
    val cov = if (row.item.trackStock && row.item.stockMode == StockMode.UNITS) StockCalculator.coverage(row.stock, mine, startOfDay, exclude = exclude, dayStart = dayStart) else null
    return ItemLine(
        item = row.item,
        stock = row.stock,
        level = StockCalculator.level(row.item, row.stock, mine, startOfDay, exclude, dayStart),
        coverage = cov,
        schedules = mine,
        next = RecurrenceEngine.next(mine, now, exclude = exclude),
    )
}
