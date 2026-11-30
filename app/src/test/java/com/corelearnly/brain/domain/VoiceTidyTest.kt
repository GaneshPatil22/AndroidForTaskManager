package com.corelearnly.brain.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTidyTest {
    @Test fun dropsFillerAndStutter() {
        assertEquals("Call the CA about advance tax kal", VoiceTidy.rules("um call the the CA uh about advance tax kal"))
    }

    @Test fun splitsOnlyWhereTheSpeakerSaidSo() {
        assertEquals(
            "Pay rent 22k on the 4th\nBook train tickets for next week",
            VoiceTidy.rules("pay rent 22k on the 4th next task book train tickets for next week"),
        )
    }

    @Test fun aModelMayNotTranslateOrInvent() {
        val heard = "call mom kal about the trip next task buy milk"
        assertTrue(VoiceTidy.keepsWords(heard, "Call mom kal about the trip.\nBuy milk."))
        assertFalse(VoiceTidy.keepsWords(heard, "Call mom tomorrow about the vacation.\nBuy milk by Friday."))
        assertFalse(VoiceTidy.keepsWords(heard, "Buy milk."))
        assertFalse(VoiceTidy.keepsWords(heard, ""))
    }
}
