package com.corelearnly.brain.notify

import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.Occurrence
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.data.ReminderPrefs
import com.corelearnly.brain.data.TimerLogic
import com.corelearnly.brain.data.TimerMode
import com.corelearnly.brain.data.TimerState
import com.corelearnly.brain.feature.timer.activeTimers
import com.corelearnly.brain.feature.timer.clockText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RemindersTest {
    private fun c(id: String, title: String, kind: CommitmentKind, rule: Rule.Kind = Rule.Kind.monthlyOnDay, note: String? = null) = Commitment(
        id = id, title = title, kind = kind, rule = Rule(kind = rule, day = 1), ruleText = "x", minutes = 5,
        startOn = "2026-01-01", paused = false, streak = 0, createdAt = "x", updatedAt = "x", note = note,
    )

    private val rent = c("R", "Rent", CommitmentKind.payment, note = "22k")
    private val sip = c("S", "SIP", CommitmentKind.payment)
    private val walk = c("W", "Walk", CommitmentKind.habit, Rule.Kind.daily)
    private val read = c("D", "Read", CommitmentKind.habit, Rule.Kind.daily)
    private val review = c("V", "Weekly review", CommitmentKind.ritual, Rule.Kind.weeklyOn)
    private val all = listOf(rent, sip, walk, read, review)
    private val prefs = ReminderPrefs(enabled = true)

    @Test fun morningDigestNamesPaymentsAndCountsDailyHabits() {
        val occ = listOf(
            Occurrence("W", "2026-12-01"), Occurrence("D", "2026-12-01"),
            Occurrence("R", "2026-12-01"), Occurrence("V", "2026-12-01"),
        )
        val r = buildReminders("2026-12-01", occ, all, prefs).single { it.id == "morning:2026-12-01" }
        assertEquals("08:00", r.at)
        assertEquals("Today: Rent (22k)", r.title)
        // Server order for dated ones, then the daily count. The amount stays text, never added.
        assertEquals("Rent (22k) · Weekly review · 2 daily habits", r.body)
    }

    @Test fun withoutPaymentsTheTitleCountsCommitments() {
        val r = buildReminders("2026-12-01", listOf(Occurrence("W", "2026-12-01")), all, prefs).single()
        assertEquals("Today: 1 commitment", r.title)
        assertEquals("1 daily habit", r.body)
    }

    @Test fun doneSkippedAndMovedAwayAreLeftOut() {
        val occ = listOf(
            Occurrence("W", "2026-12-01", OccurrenceState.done),
            Occurrence("D", "2026-12-01", OccurrenceState.skipped),
            Occurrence("V", "2026-12-01", OccurrenceState.moved, movedTo = "2026-12-03"),
            Occurrence("R", "2026-12-01", OccurrenceState.moved, movedTo = "2026-12-01"),
        )
        val out = buildReminders("2026-12-01", occ, all, prefs.copy(paymentEve = false))
        assertEquals(listOf("morning:2026-12-03"), out.map { it.id })
        assertEquals("2026-12-03", out.single().day)
    }

    @Test fun paymentEveFiresTheDayBeforeAtTheEveningTime() {
        val occ = listOf(Occurrence("R", "2026-12-03"), Occurrence("S", "2026-12-03"), Occurrence("W", "2026-12-03"))
        val out = buildReminders("2026-12-01", occ, all, prefs.copy(eveningAt = "21:30"))
        val eve = out.single { it.id == "eve:2026-12-03" }
        assertEquals("2026-12-02", eve.day)
        assertEquals("21:30", eve.at)
        assertEquals("Tomorrow: Rent (22k), SIP", eve.title)
        assertEquals("Due Thursday, 3 December.", eve.body)
        assertTrue(buildReminders("2026-12-01", occ, all, prefs.copy(paymentEve = false)).none { it.id.startsWith("eve:") })
    }

    @Test fun onlyTheHorizonIsCoveredAndUnknownCommitmentsAreSkipped() {
        val occ = listOf(Occurrence("R", "2026-12-08"), Occurrence("R", "2026-12-09"), Occurrence("GONE", "2026-12-02"))
        val ids = buildReminders("2026-12-01", occ, all, prefs).map { it.id }
        assertEquals(listOf("eve:2026-12-08", "morning:2026-12-08", "eve:2026-12-09"), ids)
    }

    @Test fun timingShowsTodaysPastOnesAndArmsLaterOnesInTheUsersZone() {
        val list = listOf(
            Reminder("morning:2026-12-01", "2026-12-01", "08:00", "t", "b"),
            Reminder("eve:2026-12-02", "2026-12-01", "20:00", "t", "b"),
            Reminder("morning:2026-11-30", "2026-11-30", "08:00", "t", "b"),
            Reminder("morning:2026-12-02", "2026-12-02", "08:00", "t", "b"),
        )
        // 10:00 in Kolkata on 1 Dec = 04:30 UTC.
        val now = Instant.parse("2026-12-01T04:30:00Z")
        val p = ReminderTiming.plan(list, "Asia/Kolkata", now, shown = emptySet())
        assertEquals(listOf("morning:2026-12-01"), p.showNow.map { it.id })
        assertEquals(listOf("eve:2026-12-02", "morning:2026-12-02"), p.arm.map { it.first.id })
        assertEquals(Instant.parse("2026-12-01T14:30:00Z").toEpochMilli(), p.arm.first().second)

        val again = ReminderTiming.plan(list, "Asia/Kolkata", now, shown = setOf("morning:2026-12-01"))
        assertTrue(again.showNow.isEmpty())
    }

    @Test fun parseAtRejectsNonsense() {
        assertEquals(8 to 5, ReminderTiming.parseAt("08:05"))
        assertNull(ReminderTiming.parseAt("25:00"))
        assertNull(ReminderTiming.parseAt("8am"))
    }

    @Test fun timerTextAndAlarms() {
        assertEquals("25:00", clockText(1500))
        assertEquals("00:09", clockText(9))
        val s = TimerLogic.start(TimerLogic.start(TimerState(), TimerMode.Quick, 0), TimerMode.Break, 1000)
        assertEquals(mapOf(TimerMode.Break to 301_000L, TimerMode.Quick to 600_000L), TimerText.alarms(s))
        val paused = TimerLogic.pause(s, TimerMode.Quick, 60_000)
        assertEquals(setOf(TimerMode.Break), TimerText.alarms(paused).keys)
        assertEquals(listOf(TimerMode.Break, TimerMode.Quick), activeTimers(paused))
        assertEquals("Focus session done", TimerText.done(TimerLogic.Finished(TimerMode.Focus, "Focus", 25)).title)
        assertEquals("Tea: time is up.", TimerText.toast(TimerLogic.Finished(TimerMode.Quick, "Tea", 5)))
    }
}
