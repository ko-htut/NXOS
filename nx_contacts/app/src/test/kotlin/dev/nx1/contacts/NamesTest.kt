package dev.nx1.contacts

import org.junit.Assert.assertEquals
import org.junit.Test

/** List sections, initials and avatar colours (run: ./gradlew testReleaseUnitTest). */
class NamesTest {
    @Test fun sections() {
        assertEquals("A", Names.section("anna"))
        assertEquals("E", Names.section("Élodie"))
        assertEquals("#", Names.section("123 Taxi"))
        assertEquals("#", Names.section(""))
        assertEquals("မ", Names.section("မောင်မောင်"))
    }

    @Test fun initials() {
        assertEquals("AB", Names.initials("anna bell"))
        assertEquals("A", Names.initials("Anna"))
        assertEquals("မ", Names.initials("မောင် မောင်"))
        assertEquals("?", Names.initials("  "))
    }

    @Test fun tones() {
        assertEquals(Names.tone("Anna"), Names.tone(" anna "))
        assert(Names.tone("Zed") in 0..5)
    }

    @Test fun digits() = assertEquals("+959123", Names.digits("+95 9-123"))
}
