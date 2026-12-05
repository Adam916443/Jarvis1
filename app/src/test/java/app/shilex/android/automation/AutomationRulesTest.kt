package app.shilex.android.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AutomationRulesTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone)
    private val thursday9 = Automation(1, "subs", "check subs", setOf(4), 9, 0)

    @Test fun nextThursdayFromSaturday() {
        // 2026-12-05 is a Saturday; the next Thursday is 2026-12-10.
        assertEquals(at(2026, 12, 10, 9, 0), AutomationRules.next(thursday9, at(2026, 12, 5, 21, 0)))
    }

    @Test fun sameDayLaterAndEarlier() {
        val thursday = at(2026, 12, 10, 8, 0)
        assertEquals(at(2026, 12, 10, 9, 0), AutomationRules.next(thursday9, thursday))
        assertEquals(at(2026, 12, 17, 9, 0), AutomationRules.next(thursday9, at(2026, 12, 10, 9, 0)))
    }

    @Test fun disabledAndPastOnceNeverRun() {
        assertNull(AutomationRules.next(thursday9.copy(enabled = false), at(2026, 12, 5, 0, 0)))
        val once = Automation(2, "x", "y", emptySet(), 9, 0, onceAt = at(2026, 12, 1, 9, 0).toInstant().toEpochMilli())
        assertNull(AutomationRules.next(once, at(2026, 12, 5, 0, 0)))
    }

    @Test fun parsesDaysAndTimes() {
        assertEquals(setOf(4), AutomationRules.parseDays("Thursday"))
        assertEquals(setOf(1, 5), AutomationRules.parseDays("mon, fri"))
        assertEquals(setOf(1, 2, 3, 4, 5), AutomationRules.parseDays("weekdays"))
        assertEquals((1..7).toSet(), AutomationRules.parseDays("daily"))
        assertEquals(setOf(4), AutomationRules.parseDays("الخميس"))
        assertEquals(emptySet<Int>(), AutomationRules.parseDays("once"))
        assertNull(AutomationRules.parseDays("blursday"))
        assertEquals(21 to 0, AutomationRules.parseTime("21:00"))
        assertEquals(21 to 0, AutomationRules.parseTime("9pm"))
        assertEquals(9 to 30, AutomationRules.parseTime("9:30 am"))
        assertEquals(0 to 5, AutomationRules.parseTime("12:05 am"))
        assertNull(AutomationRules.parseTime("25:00"))
    }

    @Test fun roundTripsThroughJson() {
        val a = thursday9.copy(lastResult = "1,234 subscribers", duePending = 5L)
        assertEquals(listOf(a), AutomationRules.decode(AutomationRules.encode(listOf(a))))
    }
}
