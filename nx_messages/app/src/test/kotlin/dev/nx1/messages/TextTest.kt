package dev.nx1.messages

import org.junit.Assert.assertEquals
import org.junit.Test

/** Address helpers (run: ./gradlew testReleaseUnitTest). */
class TextTest {
    @Test fun normalize() {
        assertEquals("+959123456", Text.normalize("+95 9-123 456"))
        assertEquals("09123456", Text.normalize("09 123 456"))
        assertEquals("MPT", Text.normalize("MPT"))
    }

    @Test fun recipients() {
        assertEquals(listOf("091", "092"), Text.recipients(" 091, 092 ;"))
        assertEquals(emptyList<String>(), Text.recipients(" , "))
    }
}
