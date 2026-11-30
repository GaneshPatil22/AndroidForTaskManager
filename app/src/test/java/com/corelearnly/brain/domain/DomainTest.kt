package com.corelearnly.brain.domain

import com.corelearnly.brain.core.ApiError
import com.corelearnly.brain.core.Ulid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    @Test fun splitsOneCapturePerLineAndDropsMarkers() {
        assertEquals(
            listOf("pay rent", "call mom", "buy milk", "file taxes"),
            Split.lines("- pay rent\n* call mom\r\n\n1. buy milk\n2) file taxes  "),
        )
        assertFalse(Split.canSplit("just one line\n\n"))
        assertTrue(Split.canSplit("a\nb"))
    }

    @Test fun isoWeeks() {
        assertEquals("2026-W53", Weeks.of("2027-01-01"))
        assertEquals("2026-W49", Weeks.of("2026-11-30"))
        assertEquals("2026-11-30", Weeks.start("2026-W49"))
        assertEquals("2026-12-06", Weeks.end("2026-W49"))
        assertNull(Weeks.start("2025-W53")) // 2025 has 52 weeks
        assertEquals("2027-W01", Weeks.add("2026-W53", 1))
        assertEquals(7, Weeks.days("2026-W49").size)
    }

    @Test fun periods() {
        assertEquals("2026-Q4", Periods.quarterOf("2026-11-30"))
        assertEquals(Periods.Range("2026-10-01", "2026-12-31"), Periods.bounds("2026-Q4"))
        assertEquals(Periods.Range("2028-02-01", "2028-02-29"), Periods.bounds("2028-02"))
        assertEquals("2027-01", Periods.shift("2026-12", 1))
        assertEquals("2026-Q1", Periods.shift("2025-Q4", 1))
        assertEquals("November 2026", Periods.label("2026-11"))
    }

    @Test fun days() {
        assertEquals("Monday, 30 November", Days.long("2026-11-30"))
        assertEquals("Mon 30 Nov", Days.short("2026-11-30"))
        assertEquals(1, Days.weekday("2026-11-30"))
        assertEquals(-4, Days.between("2026-11-30", "2026-11-26"))
        assertEquals("1 h 30 min", Days.fmtMinutes(90))
        assertEquals("22nd", Days.ordinal(22))
        assertEquals("13th", Days.ordinal(13))
    }

    @Test fun errorSentences() {
        assertEquals("That would make a loop: each would wait on the other.", Errors.message(ApiError(409, "cycle", "x")))
        assertEquals("server says", Errors.message(ApiError(400, "new_code", "server says")))
        assertTrue(Errors.message(ApiError(0, "network", "x")).startsWith("Can’t reach Brain"))
    }

    @Test fun ulids() {
        val a = Ulid.next(1_700_000_000_000)
        assertTrue(Ulid.PATTERN.matches(a))
        assertEquals(1_700_000_000_000, Ulid.time(a))
        val b = Ulid.next(1_700_000_000_001)
        assertTrue(a < b)
    }
}
