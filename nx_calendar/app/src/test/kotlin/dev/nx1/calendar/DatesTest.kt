package dev.nx1.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Month grid and event days (run: ./gradlew testReleaseUnitTest). */
class DatesTest {
    private val bangkok = ZoneId.of("Asia/Bangkok")

    @Test fun grid() {
        val g = Dates.monthGrid(YearMonth.of(2026, 11), DayOfWeek.SUNDAY)
        assertEquals(42, g.size)
        assertEquals(LocalDate.of(2026, 11, 1), g.first())          // 1 Nov 2026 is a Sunday
        val m = Dates.monthGrid(YearMonth.of(2026, 11), DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 10, 26), m.first())
        assertEquals(DayOfWeek.MONDAY, m.first().dayOfWeek)
    }

    @Test fun allDay() {
        val d = LocalDate.of(2026, 11, 26)
        val start = Dates.utcMidnight(d)
        val end = Dates.utcMidnight(d.plusDays(1))
        assertEquals(d..d, Dates.days(start, end, true, bangkok))
        assertEquals(d..d.plusDays(2), Dates.days(start, Dates.utcMidnight(d.plusDays(3)), true, bangkok))
    }

    @Test fun timed() {
        val s = Dates.localMs(LocalDateTime.of(2026, 11, 26, 23, 0), bangkok)
        val e = Dates.localMs(LocalDateTime.of(2026, 11, 27, 1, 0), bangkok)
        assertEquals(LocalDate.of(2026, 11, 26)..LocalDate.of(2026, 11, 27), Dates.days(s, e, false, bangkok))
        val e2 = Dates.localMs(LocalDateTime.of(2026, 11, 27, 0, 0), bangkok)
        assertEquals(LocalDate.of(2026, 11, 26)..LocalDate.of(2026, 11, 26), Dates.days(s, e2, false, bangkok))  // ends at midnight
    }

    @Test fun durations() {
        assertEquals(3600_000L, Cal.duration("P3600S"))
        assertEquals(86400_000L, Cal.duration("P1D"))
        assertEquals(5400_000L, Cal.duration("PT1H30M"))
        assertEquals(7 * 86400_000L, Cal.duration("P1W"))
    }

    @Test fun timeLink() {
        assertEquals(1764115200000L, Dates.timeLinkMs("/time/1764115200000"))
        assertEquals(0L, Dates.timeLinkMs("/time/0"))
        assertEquals(null, Dates.timeLinkMs("/events/12"))
        assertEquals(null, Dates.timeLinkMs("/time/"))
        assertEquals(null, Dates.timeLinkMs("/time/abc"))
        assertEquals(null, Dates.timeLinkMs(null))
    }
}
