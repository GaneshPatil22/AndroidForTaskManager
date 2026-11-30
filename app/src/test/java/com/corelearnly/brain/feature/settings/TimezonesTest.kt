package com.corelearnly.brain.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimezonesTest {
    private val all = listOf("Etc/GMT+5", "SystemV/EST5", "UTC", "Europe/London", "Asia/Calcutta", "America/New_York", "EST")

    @Test fun keepsRegionZonesAndUtc() {
        assertEquals(listOf("America/New_York", "Asia/Calcutta", "Europe/London", "UTC"), Timezones.supported(all))
    }

    @Test fun theUsersOwnZoneIsAlwaysAnOption() {
        val list = Timezones.options("Asia/Kolkata", Timezones.supported(all))
        assertTrue("Asia/Kolkata" in list)
        assertEquals(list.sorted(), list)
        assertEquals(Timezones.supported(all), Timezones.options("UTC", Timezones.supported(all)))
    }

    @Test fun searchMatchesWordsAndSpaces() {
        val list = Timezones.supported(all)
        assertEquals(listOf("America/New_York"), Timezones.search(list, "new york"))
        assertEquals(listOf("America/New_York"), Timezones.search(list, "york america"))
        assertEquals(list, Timezones.search(list, "  "))
        assertEquals("America/New York", Timezones.display("America/New_York"))
    }
}
