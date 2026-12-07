package dev.nx1.clock

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Next ring times (run: ./gradlew testReleaseUnitTest). */
class AlarmTest {
    /** Wednesday 2026-11-25 at [h]:[m]. */
    private fun wed(h: Int, m: Int, plusDays: Int = 0) = Calendar.getInstance().apply {
        clear(); set(2026, Calendar.NOVEMBER, 25 + plusDays, h, m)
    }.timeInMillis

    private val MON = 1 shl 0
    private val WED = 1 shl 2
    private val SAT = 1 shl 5
    private val SUN = 1 shl 6

    @Test fun once() {
        assertEquals(wed(7, 30), Alarm(1, 7, 30).next(wed(6, 0)))
        assertEquals(wed(7, 30, 1), Alarm(1, 7, 30).next(wed(8, 0)))
        assertEquals(wed(7, 30, 1), Alarm(1, 7, 30).next(wed(7, 30)))  // the minute it rang: tomorrow
        assertNull(Alarm(1, 7, 30, enabled = false).next(wed(6, 0)))
    }

    @Test fun repeating() {
        assertEquals(wed(7, 0), Alarm(1, 7, 0, WED).next(wed(6, 0)))
        assertEquals(wed(7, 0, 7), Alarm(1, 7, 0, WED).next(wed(8, 0)))
        assertEquals(wed(9, 0, 3), Alarm(1, 9, 0, SAT or SUN).next(wed(6, 0)))   // Saturday
        assertEquals(wed(6, 0, 5), Alarm(1, 6, 0, MON).next(wed(6, 0)))         // next Monday
        assertEquals(wed(7, 0, 1), Alarm(1, 7, 0, 0x7F).next(wed(7, 0)))
    }

    @Test fun snoozed() {
        val until = wed(7, 40)
        assertEquals(until, Alarm(1, 7, 30, snoozedUntil = until).next(wed(7, 31)))
        assertEquals(until, Alarm(1, 7, 30, enabled = false, snoozedUntil = until).next(wed(7, 31)))
        assertEquals(wed(7, 30, 1), Alarm(1, 7, 30, snoozedUntil = until).next(wed(7, 41)))
    }

    @Test fun skip() {
        val a = Alarm(1, 7, 0, WED)
        val skipped = a.copy(skip = wed(7, 0))
        assertEquals(wed(7, 0, 7), skipped.next(wed(6, 0)))          // this Wednesday skipped: next week
        assertEquals(true, skipped.skipping(wed(6, 0)))
        assertEquals(wed(7, 0, 7), skipped.next(wed(8, 0)))          // after it: stale skip, normal
        assertEquals(false, skipped.skipping(wed(8, 0)))
        val daily = Alarm(1, 7, 0, 0x7F, skip = wed(7, 0))
        assertEquals(wed(7, 0, 1), daily.next(wed(6, 0)))
    }

    @Test fun dayBits() {
        assertEquals(0, Alarm.dayBit(Calendar.MONDAY))
        assertEquals(6, Alarm.dayBit(Calendar.SUNDAY))
    }
}
