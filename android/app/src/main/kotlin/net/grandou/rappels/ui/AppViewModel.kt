package net.grandou.rappels.ui

import net.grandou.rappels.engine.AlarmPlanner
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalTime
import net.grandou.rappels.engine.LogicalDay
import net.grandou.rappels.Settings
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import net.grandou.rappels.data.AppDatabase
import net.grandou.rappels.data.Item
import net.grandou.rappels.lists.NewReminder
import net.grandou.rappels.data.Repository
import net.grandou.rappels.data.Schedule
import net.grandou.rappels.data.ScheduleTime
import net.grandou.rappels.data.ScheduleWithTimes
import net.grandou.rappels.data.Status
import net.grandou.rappels.data.ItemWithStock
import net.grandou.rappels.data.Occurrence
import net.grandou.rappels.reminders.ReminderEngine
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * What the screens observe: tracked items (see [ItemLine]) and the planned occurrences of today, [day] being the
 * user's current day (see [LogicalDay]).
 */
data class AppState(val day: LocalDate, val lines: List<ItemLine>, val today: List<TodayEntry>, val todayExtras: List<OneOffEntry>,
    /** Ids of the intakes (occurrences) whose container is ticked as finished. */
    val finishedCards: Set<Long> = emptySet(),
    /** Deleted items (archived in the database): no longer planned, but what they took stays in "Historique". */
    val archived: List<Item> = emptyList(),
    val archivedStats: Map<Long, IntakeStats> = emptyMap(),
    /** Ids of the items with something in their journal. */
    val withHistory: Set<Long> = emptySet(),
)

private val ANSWERED = setOf(Status.DONE, Status.SKIPPED, Status.MISSED)

/** Holds the repository and the data the screens observe. Actions run in [viewModelScope]. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(AppDatabase.get(app))

    private val settings = Settings(app)
    private val dayStartSetting = MutableStateFlow(settings.dayStart)

    /** Time at which the user's day starts. */
    val dayStart = dayStartSetting.asStateFlow()

    /** Current time, refreshed every minute so "next reminder" and stock levels stay fresh. */
    private val ticks = flow {
        while (true) {
            emit(LocalDateTime.now())
            delay(60_000)
        }
    }

    /** Current time with the day start in force. */
    private val clock = combine(ticks, dayStartSetting) { now, start -> now to start }

    private val today = clock.map { (now, start) -> LogicalDay.of(now, start) to start }.distinctUntilChanged()

    /** Journal rows of the real dates today's occurrences may have; follows the day change. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val todayRows = today.flatMapLatest { (day, _) -> repo.occurrencesBetween(day, day.plusDays(1)) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val todayExtraRows = today.flatMapLatest { (day, start) ->
        dayBounds(day, dayStart = start).let { (a, b) -> repo.oneOffsBetween(a, b) }
    }

    /** Everything the screens show (null while loading), recomputed on any change and every minute. */
    val state: StateFlow<AppState?> =
        combine(combine(repo.itemsWithStock(), repo.archivedItems(), repo.doneOfArchived(), repo.observeFinishedOccurrences(), repo.itemsWithHistory()) { a, b, c, d, e -> listOf(a, b, c, d, e) }, repo.observeSchedules(), todayRows, todayExtraRows, clock) { base, schedules, allRows, extraRows, (now, start) ->
            @Suppress("UNCHECKED_CAST") val items = base[0] as List<ItemWithStock>
            @Suppress("UNCHECKED_CAST") val archived = base[1] as List<Item>
            @Suppress("UNCHECKED_CAST") val archivedDone = base[2] as List<Occurrence>
            @Suppress("UNCHECKED_CAST") val finished = base[3] as List<Long>
            @Suppress("UNCHECKED_CAST") val withHistory = base[4] as List<Long>
            val day = LogicalDay.of(now, start)
            val rows = AlarmPlanner.notOver(allRows, day, start)
            val handled = rows
                .filter { it.status in ANSWERED && it.scheduleTimeId != null && it.scheduledDate != null }
                .map { it.scheduleTimeId!! to it.scheduledDate!! }.toSet()
            AppState(
                day = day,
                // Attention first (low or out of stock), then by name
                lines = items.map { buildLine(it, schedules, now, handled, start) }
                    .sortedWith(compareByDescending<ItemLine> { it.needsAttention }),
                today = buildHistoryDay(items.map { it.item }, archived, schedules, rows, day, now, dayStart = start),
                todayExtras = buildOneOffs(items.map { it.item } + archived, extraRows),
                finishedCards = finished.toSet(),
                withHistory = withHistory.toSet(),
                archived = archived,
                archivedStats = intakeStats(archivedDone, dayStart = start),
            )
        }
            .flowOn(Dispatchers.Default)
            .map<AppState, AppState?> { it }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val snoozeSetting = MutableStateFlow(settings.snoozeMinutes)
    val snoozeMinutes = snoozeSetting.asStateFlow()

    fun setSnoozeMinutes(minutes: Int) {
        settings.snoozeMinutes = minutes
        snoozeSetting.value = minutes
    }

    /** A new day start regroups the days; the engine then catches up (what is missed, notifications, next alarm). */
    fun setDayStart(start: LocalTime) {
        write {
            settings.dayStart = start
            dayStartSetting.value = start
        }
    }

    /** Runs a change of data, then lets the alarm engine catch up (notifications, next alarm). */
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } finally { ReminderEngine.sync(getApplication()) }
        }
    }

    /** Creates an item (with its initial stock, if any); [onCreated] receives the new id. */
    fun createItem(item: Item, initialStock: Double?, onCreated: (Long) -> Unit) {
        write {
            val id = repo.createItem(item)
            if (item.trackStock && initialStock != null && initialStock > 0) repo.purchase(id, initialStock)
            // Navigate only once the list knows the item, otherwise its page would look like a deleted one.
            withTimeoutOrNull(2_000) { state.first { st -> st?.lines?.any { it.item.id == id } == true } }
            onCreated(id)
        }
    }

    /** Creates the reminders chosen in a list. */
    fun createReminders(reminders: List<NewReminder>, onCreated: () -> Unit) {
        write {
            repo.createReminders(reminders)
            onCreated()
        }
    }

    fun updateItem(item: Item) {
        write { repo.updateItem(item) }
    }

    /** Permanent deletion, with its history and stock. Nothing to undo. */
    fun deleteItem(item: Item) {
        write { repo.deleteItem(item) }
    }

    /**
     * What the user calls deleting: the item stops ringing and leaves the list, its history is kept.
     * With [archived] false, takes it back as it was (the "Annuler" of the message).
     */
    fun archiveItem(id: Long, archived: Boolean) {
        write { repo.archiveItem(id, archived) }
    }

    /** Brings a deleted item back, without its rhythms; [onRecovered] runs once the list shows it so. */
    fun recoverItem(id: Long, onRecovered: () -> Unit) {
        write {
            repo.recoverItem(id)
            withTimeoutOrNull(2_000) { state.first { st -> st?.lines?.any { it.item.id == id && it.schedules.isEmpty() } == true } }
            onRecovered()
        }
    }

    fun saveSchedule(schedule: Schedule, times: List<ScheduleTime>) {
        write { repo.saveSchedule(schedule, times) }
    }

    fun deleteSchedule(schedule: Schedule) {
        write { repo.deleteSchedule(schedule) }
    }

    /** Pauses or resumes a schedule (its times and history are kept). */
    fun setScheduleActive(sw: ScheduleWithTimes, active: Boolean) {
        write { repo.saveSchedule(sw.schedule.copy(active = active), sw.times) }
    }

    /** Journal rows of the planned occurrences of a range of days ("Historique"). */
    fun rowsBetween(from: LocalDate, to: LocalDate) = repo.occurrencesBetween(from, to.plusDays(1))

    /** One-off intakes taken in a day range ("Historique"). */
    fun oneOffsBetween(from: LocalDate, to: LocalDate) = repo.oneOffsBetween(
        dayBounds(from, dayStart = dayStart.value).first, dayBounds(to, dayStart = dayStart.value).second,
    )

    /** Records an intake outside any schedule, taken at [at] (epoch ms). */
    fun addOneOff(itemId: Long, quantity: Double?, at: Long, onAdded: (Long) -> Unit = {}) {
        write { onAdded(repo.recordOneOff(itemId, quantity, at = at)) }
    }

    /** Takes back a one-off entry by its row id (the "Annuler" of its message). */
    fun cancelOneOffRow(rowId: Long) {
        write { repo.cancelOccurrence(rowId) }
    }

    fun cancelOneOff(e: OneOffEntry) {
        write { repo.cancelOccurrence(e.row.id) }
    }

    // --- Today's answers ---

    fun markDone(e: TodayEntry) = answer(e, Status.DONE)
    fun skip(e: TodayEntry) = answer(e, Status.SKIPPED)

    fun postpone(e: TodayEntry) = answer(e, Status.SNOOZED, System.currentTimeMillis() + settings.snoozeMinutes * 60_000L)

    /** Takes back an answer: the row disappears, and the stock it consumed comes back. */
    fun undo(e: TodayEntry) {
        e.row?.let { write { repo.cancelOccurrence(it.id) } }
    }

    private fun answer(e: TodayEntry, status: Status, snoozedUntil: Long? = null) {
        write { repo.respond(e.planned.scheduleTimeId, e.planned.date, status, snoozedUntil = snoozedUntil) }
    }

    fun purchase(itemId: Long, units: Double) {
        write { repo.purchase(itemId, units) }
    }

    fun addPackage(itemId: Long) {
        write { repo.addPackage(itemId) }
    }

    /** Ticks or unticks "container finished" on a done intake of today. */
    fun setContainerFinished(itemId: Long, occurrenceId: Long, finished: Boolean) {
        write { repo.setContainerFinished(itemId, occurrenceId, finished) }
    }

    fun correctStock(itemId: Long, target: Double) {
        write { repo.correctStock(itemId, target) }
    }
}
