package net.grandou.rappels.lists

import java.time.LocalDate
import net.grandou.rappels.data.IntervalUnit
import net.grandou.rappels.ui.findItemIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderListsTest {
    private val coffee = ReminderList(
        "coffee_maker", "Cafetière", listOf("coffee_maker", "coffee"), listOf("cafetière", "machine à café"),
        listOf(ReminderTemplate("Détartrer", "coffee_maker", 3)),
    )

    private fun found(name: String, vararg icons: String) = ReminderMatch.find(listOf(coffee), name, icons.toList()).isNotEmpty()

    @Test fun anObjectIsKnownByItsDrawingOrItsName() {
        assertTrue(found("", "coffee"))
        assertTrue(found("Cafetiere"))
        assertTrue(found("ma machine à café rouge"))
        assertTrue(found("cafet"))
        assertEquals(false, found("caf"))
        assertEquals(false, found("croquettes", "dog"))
        assertEquals(false, found(""))
    }

    @Test fun stockIsCountedOnlyWhenSaid() {
        val filter = ReminderTemplate("Filtre", "water_filter", 1, IntervalUnit.MONTH, "filtre", StockUse.OPTIONAL)
        val first = LocalDate.of(2027, 1, 13)
        val without = filter.create(1, IntervalUnit.MONTH, first, null)
        assertEquals(false, without.item.trackStock)
        assertNull(without.times.single().quantity)
        assertEquals(first, without.schedule?.startDate)
        val with = filter.create(2, IntervalUnit.WEEK, first, 3.0)
        assertEquals(true, with.item.trackStock)
        assertEquals(1.0, with.times.single().quantity!!, 0.0)
        assertEquals(3.0, with.stock!!, 0.0)

        val pods = ReminderTemplate("Dosettes", "coffee", unit = "dosette", stock = StockUse.ALWAYS, alert = 10)
        val kept = pods.create(null, IntervalUnit.MONTH, first, 30.0)
        assertNull(kept.schedule)
        assertEquals(10.0, kept.item.thresholdUnits!!, 0.0)
    }

    @Test fun theFirstTimeIsOnePeriodAway() {
        assertEquals(LocalDate.of(2027, 3, 13), firstDate(LocalDate.of(2026, 12, 13), 3, IntervalUnit.MONTH))
    }

    /** Holds nothing when the build leaves the lists out. */
    @Test fun theCatalogIsSound() {
        val lists = reminderLists()
        assertEquals(lists.size, lists.map { it.key }.toSet().size)
        val names = lists.flatMap { it.reminders }.map { it.name }
        assertEquals(names.size, names.toSet().size)
        lists.forEach { list ->
            list.icons.forEach { assertNotNull("${list.key}: icon $it", findItemIcon(it)) }
            list.reminders.forEach { r ->
                assertNotNull("${r.name}: icon ${r.icon}", findItemIcon(r.icon))
                // Without a rhythm, only a counted stock with its alert says anything
                if (r.every == null) assertTrue(r.name, r.stock == StockUse.ALWAYS && r.alert != null)
            }
        }
    }

    /** "Auto-injecteur" is no car. */
    @Test fun aPrefixOfACompoundWordNamesNoObject() {
        listOf("Auto-injecteur", "auto-test").forEach { name ->
            assertEquals(name, emptyList<String>(), ReminderMatch.find(reminderLists(), name, emptyList()).map { it.key })
        }
    }
}
