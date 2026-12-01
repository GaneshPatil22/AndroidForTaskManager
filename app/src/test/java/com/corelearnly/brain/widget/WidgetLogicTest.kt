package com.corelearnly.brain.widget

import com.corelearnly.brain.api.models.ArchiveCounts
import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.Occurrence
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.Plan
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.api.models.ScheduledCommitment
import com.corelearnly.brain.api.models.WeekSection
import com.corelearnly.brain.api.models.WeekTask
import com.corelearnly.brain.data.item
import com.corelearnly.brain.feature.commitments.occurrenceRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLogicTest {
    private val today = "2026-12-02" // a Wednesday in 2026-W49 (30 Nov – 6 Dec)

    private fun plan(
        plannedToday: List<Item> = emptyList(),
        tasks: List<WeekTask> = emptyList(),
        commitments: List<ScheduledCommitment> = emptyList(),
        day: String = today,
    ) = Plan(
        ranked = emptyList(), quickWins = emptyList(), blocked = emptyList(), computedAt = "x", day = day,
        commitments = commitments, committedMinutes = 0, plannedToday = plannedToday,
        week = WeekSection(week = "2026-W49", start = "2026-11-30", end = "2026-12-06", tasks = tasks),
        archived = ArchiveCounts(weekTasks = 0, missed = 0),
    )

    private fun done(i: Item) = i.copy(status = ItemStatus.done)

    private fun commitment(id: String, kind: CommitmentKind, paused: Boolean = false, note: String? = null) = Commitment(
        id = id, title = "c$id", kind = kind, rule = Rule(kind = Rule.Kind.daily), ruleText = "Every day", minutes = 5,
        startOn = "2026-01-01", paused = paused, streak = 0, createdAt = "x", updatedAt = "x", note = note,
    )

    // ---------- This week ----------

    @Test fun weekKeepsTheServersOrderAndSplitsToday() {
        val a = item("A", plannedDay = today)
        val b = item("B", plannedWeek = "2026-W49")
        val c = item("C", plannedWeek = "2026-W49")
        val p = plan(plannedToday = listOf(a), tasks = listOf(WeekTask(c, 1), WeekTask(a, 0), WeekTask(b, 0)))
        val rows = weekRows(p, listOf(a, b, c))
        assertEquals(listOf("A"), rows.today.map { it.id })
        // The rest, oldest first as sent; today's are not repeated.
        assertEquals(listOf("C", "B"), rows.week.map { it.item.id })
        assertEquals(1, rows.week.first().weeksOld)
        assertTrue(rows.done.isEmpty())
    }

    @Test fun doneIsThisWeeksDoneItemsByDayOrWeek() {
        val items = listOf(
            done(item("D1", plannedDay = "2026-12-06")),
            done(item("D2", plannedWeek = "2026-W49")),
            done(item("D3", plannedDay = "2026-12-07")), // next week
            done(item("D4", plannedWeek = "2026-W48")), // last week
            done(item("D5")), // never planned
            item("O1", plannedWeek = "2026-W49"), // open
        )
        assertEquals(listOf("D1", "D2"), weekRows(plan(), items).done.map { it.id })
    }

    @Test fun aTickMovesTheRowToDoneAtOnceAndBack() {
        val a = item("A", plannedDay = today)
        val p = plan(plannedToday = listOf(a), tasks = listOf(WeekTask(a, 0)))
        val ticked = weekRows(p, listOf(a), pending = mapOf("A" to ItemStatus.done))
        assertTrue(ticked.today.isEmpty())
        assertEquals(listOf("A"), ticked.done.map { it.id })
        assertEquals(ItemStatus.done, ticked.done.single().status)

        // The items list already says done (optimistic) while the plan still lists it.
        assertEquals(listOf("A"), weekRows(p, listOf(done(a))).done.map { it.id })
        assertTrue(weekRows(p, listOf(done(a))).today.isEmpty())

        // Reopened from Done: leaves Done.
        val reopened = weekRows(p, listOf(done(a)), pending = mapOf("A" to ItemStatus.`open`))
        assertTrue(reopened.done.isEmpty())
        assertEquals(listOf("A"), reopened.today.map { it.id })
    }

    @Test fun anEmptyWeekSaysSo() {
        assertTrue(weekRows(plan(), emptyList()).empty)
        assertEquals("This week · 30 Nov – 6 Dec", weekTitle(plan()))
    }

    // ---------- Habits ----------

    @Test fun habitsAreUnpausedHabitsFallingThisMonth() {
        val cs = listOf(
            commitment("H1", CommitmentKind.habit),
            commitment("H2", CommitmentKind.habit, paused = true),
            commitment("R1", CommitmentKind.ritual),
            commitment("H3", CommitmentKind.habit), // nothing this month
        )
        val occ = listOf(
            Occurrence("H1", today), Occurrence("H2", today), Occurrence("R1", today),
            Occurrence("H3", "2026-11-30"),
        )
        val rows = habitRows(cs, occ, today, "2026-12-01", "2026-12-31")
        assertEquals(listOf("H1"), rows.open.map { it.commitment.id })
    }

    @Test fun dotsShowDonePastTodayAndFuture() {
        val h = commitment("H1", CommitmentKind.habit)
        val occ = listOf(
            Occurrence("H1", "2026-12-03"),
            Occurrence("H1", "2026-12-01", state = OccurrenceState.done),
            Occurrence("H1", "2026-12-02"),
            Occurrence("H1", "2026-11-29", state = OccurrenceState.moved, movedTo = "2026-12-01"), // moved into the month
        )
        val row = habitRows(listOf(h), occ, "2026-12-02", "2026-12-01", "2026-12-31").open.single()
        // Date order; the moved one is placed on movedTo.
        assertEquals(listOf("2026-12-01", "2026-12-01", "2026-12-02", "2026-12-03"), row.dots.map { it.first })
        assertEquals(listOf(Dot.Done, Dot.Past, Dot.Today, Dot.Future), row.dots.map { it.second })
        assertEquals("2026-12-02", row.today!!.day)
        assertFalse(row.doneToday)
    }

    @Test fun doneTodayMovesIntoItsOwnSectionAndPendingTicksShowAtOnce() {
        val a = commitment("A", CommitmentKind.habit)
        val b = commitment("B", CommitmentKind.habit)
        val occ = listOf(Occurrence("A", today, state = OccurrenceState.done), Occurrence("B", today))
        val rows = habitRows(listOf(a, b), occ, today, "2026-12-01", "2026-12-31")
        assertEquals(listOf("B"), rows.open.map { it.commitment.id })
        assertEquals(listOf("A"), rows.doneToday.map { it.commitment.id })

        // Untick A (clear) and tick B, both still on their way.
        val pending = mapOf(OccKey("A", today) to null, OccKey("B", today) to OccurrenceState.done)
        val after = habitRows(listOf(a, b), occ, today, "2026-12-01", "2026-12-31", pending)
        assertEquals(listOf("A"), after.open.map { it.commitment.id })
        assertEquals(listOf("B"), after.doneToday.map { it.commitment.id })
        assertEquals(Dot.Today, after.open.single().dots.single().second)
    }

    @Test fun aHabitNotFallingTodayHasNoTick() {
        val h = commitment("H", CommitmentKind.habit)
        val row = habitRows(listOf(h), listOf(Occurrence("H", "2026-12-05")), today, "2026-12-01", "2026-12-31").open.single()
        assertNull(row.today)
    }

    // ---------- Rituals & payments ----------

    @Test fun missedRowsAreMarkedOnTheirOriginalDayNeverToday() {
        val rent = commitment("RENT", CommitmentKind.payment, note = "22k")
        val p = plan(commitments = listOf(ScheduledCommitment(rent, originalDay = "2026-11-28", daysLate = 4)))
        val rows = ritualRows(p, listOf(rent), emptyList(), today)
        val r = rows.all.single()
        assertEquals("4 days late", r.whenText)
        assertEquals("2026-11-28", occurrenceRequest(r.view, OccurrenceState.done).day)
        assertEquals("22k", r.view.commitment.note) // shown as written, never added up
    }

    @Test fun todayHoldsTodaysUnresolvedAndMissedLeadsTheMonth() {
        val rent = commitment("RENT", CommitmentKind.payment)
        val review = commitment("REV", CommitmentKind.ritual)
        val gym = commitment("GYM", CommitmentKind.habit)
        val doneOne = commitment("DONE", CommitmentKind.ritual)
        val away = commitment("AWAY", CommitmentKind.ritual)
        val p = plan(
            commitments = listOf(
                ScheduledCommitment(review),
                ScheduledCommitment(gym),
                ScheduledCommitment(doneOne, state = OccurrenceState.done),
                ScheduledCommitment(away, state = OccurrenceState.moved, movedTo = "2026-12-04"),
                ScheduledCommitment(rent, originalDay = "2026-11-28", daysLate = 4),
            ),
        )
        val rows = ritualRows(p, listOf(rent, review, gym, doneOne, away), emptyList(), today)
        assertEquals(listOf("REV"), rows.today.map { it.view.commitment.id })
        assertEquals("Today", rows.today[0].whenText)
        assertEquals(today, occurrenceRequest(rows.today[0].view, OccurrenceState.done).day)
        assertEquals(listOf("RENT"), rows.all.map { it.view.commitment.id })
    }

    @Test fun aMovedInRowIsTodaysAndMarkedOnTheDayItCameFrom() {
        val rev = commitment("REV", CommitmentKind.ritual)
        val p = plan(commitments = listOf(ScheduledCommitment(rev, movedFrom = "2026-11-30", state = OccurrenceState.moved)))
        val r = ritualRows(p, listOf(rev), emptyList(), today).today.single()
        assertEquals("2026-11-30", occurrenceRequest(r.view, OccurrenceState.done).day)
    }

    @Test fun theMonthIsPaymentsByDateThenRitualsByDateAndDoneIsThisMonths() {
        val a = commitment("A", CommitmentKind.payment, note = "1.2k")
        val b = commitment("B", CommitmentKind.ritual)
        val h = commitment("H", CommitmentKind.habit)
        val occ = listOf(
            Occurrence("A", "2026-12-20"),
            Occurrence("B", "2026-12-05"),
            Occurrence("B", "2026-12-12", state = OccurrenceState.moved, movedTo = "2026-12-14"),
            Occurrence("B", "2026-12-26", state = OccurrenceState.skipped),
            Occurrence("H", "2026-12-04"),
            Occurrence("A", "2026-12-01", state = OccurrenceState.done),
            Occurrence("B", today), // today's: from the plan, not upcoming
        )
        val rows = ritualRows(plan(), listOf(a, b, h), occ, today)
        assertEquals(listOf("A", "B", "B"), rows.all.map { it.view.commitment.id })
        assertEquals(listOf("2026-12-20", "2026-12-05", "2026-12-14"), rows.all.map { it.view.place })
        assertEquals("Sat 5 Dec", rows.all[1].whenText)
        // A moved one is still marked on the day it fell on.
        assertEquals("2026-12-12", occurrenceRequest(rows.all[2].view, OccurrenceState.done).day)
        assertEquals(listOf("A"), rows.done.map { it.view.commitment.id })
        assertEquals("2026-12-01", rows.done.single().view.day)
    }

    @Test fun withoutTodaysPlanTodaysComeFromTheOccurrences() {
        val b = commitment("B", CommitmentKind.ritual)
        val stale = plan(day = "2026-12-01", commitments = listOf(ScheduledCommitment(b)))
        val rows = ritualRows(stale, listOf(b), listOf(Occurrence("B", today)), today)
        assertEquals(listOf(today), rows.today.map { it.view.day })
    }

    @Test fun aPendingTickLeavesTodayAndShowsInDone() {
        val b = commitment("B", CommitmentKind.ritual)
        val occ = listOf(Occurrence("B", today))
        val rows = ritualRows(plan(commitments = listOf(ScheduledCommitment(b))), listOf(b), occ, today, mapOf(OccKey("B", today) to OccurrenceState.done))
        assertTrue(rows.today.isEmpty())
        assertEquals(listOf("B"), rows.done.map { it.view.commitment.id })
    }

    @Test fun todayIsPaymentsThenRitualsAndMissedComeFirstInTheMonth() {
        val review = commitment("REV", CommitmentKind.ritual)
        val rent = commitment("RENT", CommitmentKind.payment)
        val emi = commitment("EMI", CommitmentKind.payment)
        val sip = commitment("SIP", CommitmentKind.payment)
        val p = plan(
            commitments = listOf(
                ScheduledCommitment(review),
                ScheduledCommitment(rent),
                ScheduledCommitment(emi, originalDay = "2026-11-25", daysLate = 7),
            ),
        )
        val occ = listOf(Occurrence("REV", "2026-12-06"), Occurrence("SIP", "2026-12-10"))
        val rows = ritualRows(p, listOf(review, rent, emi, sip), occ, today)
        assertEquals(listOf("RENT", "REV"), rows.today.map { it.view.commitment.id })
        assertEquals(listOf("EMI", "SIP", "REV"), rows.all.map { it.view.commitment.id })
        assertEquals("7 days late", rows.all.first().whenText)
    }

    // ---------- shared, quick add ----------

    @Test fun monthAndUpdatedText() {
        assertEquals("2026-12-01" to "2026-12-31", monthRange(today))
        assertEquals("2027-02-01" to "2027-02-28", monthRange("2027-02-14"))
        assertEquals("Saved copy", updatedText(0, "UTC", failed = false))
        assertEquals("Updated 10:42", updatedText(java.time.Instant.parse("2026-12-02T10:42:00Z").toEpochMilli(), "UTC", failed = false))
        assertEquals("Couldn’t refresh · updated 16:12", updatedText(java.time.Instant.parse("2026-12-02T10:42:00Z").toEpochMilli(), "Asia/Kolkata", failed = true))
    }

    @Test fun quickAddPlansADayOrTheWeekNeverBoth() {
        assertEquals(null to "2026-W49", quickAddTarget(DayChoice.AnyDay, today))
        assertEquals(today to null, quickAddTarget(DayChoice.Today, today))
        assertEquals("2026-12-03" to null, quickAddTarget(DayChoice.Tomorrow, today))
        assertEquals("2026-12-09" to null, quickAddTarget(DayChoice.Picked("2026-12-09"), today))
        // Sunday's tomorrow is next week's Monday.
        assertEquals("2026-12-07" to null, quickAddTarget(DayChoice.Tomorrow, "2026-12-06"))
        assertEquals("2026-12-13", quickAddMaxDay(today))
    }
}
