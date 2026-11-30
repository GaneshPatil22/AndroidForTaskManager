package com.corelearnly.brain.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerTest {
    @Test fun focusFinishesIntoABreakAndLogsMinutes() {
        val s = TimerLogic.start(TimerState(), TimerMode.Focus, now = 0)
        assertTrue(s.focus.running)
        val (next, done) = TimerLogic.completeDue(s, "2026-11-30", now = FOCUS_SEC * 1000L)
        assertEquals(TimerMode.Focus, done.single().mode)
        assertFalse(next.focus.running)
        assertEquals("Break", next.view)
        assertEquals(25, next.focusMinutes["2026-11-30"])
    }

    @Test fun pauseKeepsTheTimeLeft() {
        val s = TimerLogic.pause(TimerLogic.start(TimerState(), TimerMode.Quick, 0), TimerMode.Quick, 60_000)
        assertEquals(QUICK_SEC - 60, s.quick.leftSec)
        assertFalse(s.quick.running)
    }

    @Test fun shortWorkGetsAQuickTimer() {
        val s = TimerLogic.forItem(TimerState(), "I", "Call bank", 5, 0)
        assertTrue(s.quick.running)
        assertEquals(300, s.quick.totalSec)
        assertFalse(s.focus.running)
    }
}
