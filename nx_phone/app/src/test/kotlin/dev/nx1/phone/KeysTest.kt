package dev.nx1.phone

import org.junit.Assert.assertEquals
import org.junit.Test

/** Dialpad helpers (run: ./gradlew testReleaseUnitTest). */
class KeysTest {
    @Test fun clean() = assertEquals("+95912*#,;", Keys.clean("+95 (9) 12-*# ,;x"))

    @Test fun duration() {
        assertEquals("0:05", Keys.duration(5))
        assertEquals("1:05", Keys.duration(65))
        assertEquals("1:02:03", Keys.duration(3723))
    }

    @Test fun letters() = assertEquals("PQRS", Keys.LETTERS['7'])
}
