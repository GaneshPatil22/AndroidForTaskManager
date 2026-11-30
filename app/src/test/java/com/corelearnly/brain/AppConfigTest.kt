package com.corelearnly.brain

import org.junit.Assert.assertEquals
import org.junit.Test

class AppConfigTest {
    @Test fun nothingMissingWhenAllSet() {
        assertEquals(emptyList<String>(), AppConfig("https://a", "https://b", "k").missing())
    }

    @Test fun namesEachMissingValue() {
        assertEquals(
            listOf("SUPABASE_URL", "SUPABASE_PUBLISHABLE_KEY"),
            AppConfig("https://a", "", " ").missing(),
        )
    }
}
