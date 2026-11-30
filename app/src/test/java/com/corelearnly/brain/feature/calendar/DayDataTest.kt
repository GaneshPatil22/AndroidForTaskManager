package com.corelearnly.brain.feature.calendar

import com.corelearnly.brain.api.models.ClassifiedCategory
import com.corelearnly.brain.api.models.ClassifiedDate
import com.corelearnly.brain.api.models.ClassifiedEffort
import com.corelearnly.brain.api.models.ClassifiedGoal
import com.corelearnly.brain.api.models.ClassifiedItemType
import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.DailyPlan
import com.corelearnly.brain.api.models.DecidedBy
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.api.models.JournalEntry
import com.corelearnly.brain.api.models.Occurrence
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.api.models.WeekTask
import com.corelearnly.brain.feature.commitments.occurrenceRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayDataTest {
    private fun commitment(id: String, kind: CommitmentKind, rule: Rule.Kind) = Commitment(
        id = id, title = id, kind = kind, rule = Rule(kind = rule), ruleText = "x", minutes = 0,
        startOn = "2026-01-01", paused = false, streak = 0, createdAt = "x", updatedAt = "x",
    )
    private val rent = commitment("rent", CommitmentKind.payment, Rule.Kind.monthlyOnDay)
    private val read = commitment("read", CommitmentKind.habit, Rule.Kind.daily)
    private val walk = commitment("walk", CommitmentKind.habit, Rule.Kind.daily)

    private fun item(id: String, due: String? = null, status: ItemStatus = ItemStatus.open, week: String? = null, day: String? = null) = Item(
        id = id, title = id, status = status,
        type = ClassifiedItemType(1.0, DecidedBy.user, ItemType.task),
        effort = ClassifiedEffort(1.0, DecidedBy.user),
        dueAt = ClassifiedDate(1.0, DecidedBy.user, due),
        goal = ClassifiedGoal(1.0, DecidedBy.user),
        category = ClassifiedCategory(1.0, DecidedBy.user),
        createdAt = "x", updatedAt = "x", plannedWeek = week, plannedDay = day,
    )

    private fun group(occ: List<Occurrence> = emptyList(), items: List<Item> = emptyList(), tz: String = "Asia/Kolkata") =
        groupDays("2026-11-30", "2026-12-06", occ, listOf(rent, read, walk), emptyList(), emptyList(), items, tz)

    @Test fun everyDayOfTheRangeIsThereInOrder() {
        val days = group()
        assertEquals(7, days.size)
        assertEquals("2026-11-30", days.first().day)
        assertEquals("2026-12-06", days.last().day)
    }

    @Test fun aMovedOccurrenceShowsOnItsNewDayAndQuietlyAtHome() {
        val days = group(listOf(Occurrence("rent", "2026-12-01", OccurrenceState.moved, movedTo = "2026-12-03"))).associateBy { it.day }
        val there = days["2026-12-03"]!!.occurrences.single()
        assertEquals("2026-12-01", there.day)
        assertEquals("2026-12-03", there.place)
        assertNull(there.state)
        // Marking it from its new day still names the day it fell on.
        assertEquals("2026-12-01", occurrenceRequest(there, OccurrenceState.done).day)
        val home = days["2026-12-01"]!!.occurrences.single()
        assertEquals(OccurrenceState.moved, home.state)
        assertEquals("2026-12-01", home.place)
    }

    @Test fun aMoveOutOfTheRangeKeepsOnlyTheHomeRow() {
        val days = group(listOf(Occurrence("rent", "2026-12-06", OccurrenceState.moved, movedTo = "2026-12-08"))).associateBy { it.day }
        assertEquals(OccurrenceState.moved, days["2026-12-06"]!!.occurrences.single().state)
        assertEquals(1, days.values.sumOf { it.occurrences.size })
    }

    @Test fun theServersOrderIsKeptAndUnknownCommitmentsAreDropped() {
        val occ = listOf(
            Occurrence("walk", "2026-12-02"), Occurrence("ghost", "2026-12-02"),
            Occurrence("read", "2026-12-02", OccurrenceState.done), Occurrence("rent", "2026-12-02"),
        )
        val d = group(occ).first { it.day == "2026-12-02" }
        assertEquals(listOf("walk", "read", "rent"), d.occurrences.map { it.commitment.id })
        assertEquals(listOf("rent"), dated(d).map { it.commitment.id })
        assertEquals(HabitCount(done = 1, due = 2), habitCount(d))
    }

    @Test fun skippedAndMovedHabitsAreNotDue() {
        val occ = listOf(
            Occurrence("read", "2026-12-02", OccurrenceState.skipped),
            Occurrence("walk", "2026-12-02", OccurrenceState.done),
        )
        assertEquals(HabitCount(done = 1, due = 1), habitCount(group(occ).first { it.day == "2026-12-02" }))
    }

    @Test fun dueDatesUseTheUsersTimezoneNotUtc() {
        // 20:00 UTC on 1 Dec is already 2 Dec in Kolkata, still 1 Dec in New York.
        val it = item("pay", due = "2026-12-01T20:00:00Z")
        assertEquals(listOf("2026-12-02"), group(items = listOf(it)).filter { d -> d.due.isNotEmpty() }.map { d -> d.day })
        assertEquals(listOf("2026-12-01"), group(items = listOf(it), tz = "America/New_York").filter { d -> d.due.isNotEmpty() }.map { d -> d.day })
    }

    @Test fun onlyOpenItemsCountAsDue() {
        val done = item("old", due = "2026-12-01T05:00:00Z", status = ItemStatus.done)
        assertTrue(group(items = listOf(done)).all { it.due.isEmpty() })
    }

    @Test fun bigTaskAndJournalLandOnTheirDays() {
        val days = groupDays(
            "2026-11-30", "2026-12-06", emptyList(), emptyList(),
            listOf(DailyPlan("2026-12-01", "x", false, "t")), listOf(JournalEntry("2026-11-30", "hi", "t", "t")), emptyList(), "UTC",
        ).associateBy { it.day }
        assertEquals("x", days["2026-12-01"]!!.bigTask?.itemId)
        assertEquals("hi", days["2026-11-30"]!!.journal?.body)
    }

    @Test fun theCurrentWeekUsesThePlansListWithItsAges() {
        val a = item("a", week = "2026-W49")
        val p = plannedFor("2026-W49", "2026-W49", "2026-W49", listOf(WeekTask(a, 2)), listOf(a, item("b", week = "2026-W49")))
        assertEquals(listOf(Planned(a, 2)), p)
    }

    @Test fun anotherWeekUsesOpenItemsPlannedIntoIt() {
        val items = listOf(
            item("a", week = "2026-W50", day = "2026-12-09"), item("b", week = "2026-W50"),
            item("c", week = "2026-W50", status = ItemStatus.done), item("d", week = "2026-W49"),
        )
        val p = plannedFor("2026-W50", "2026-W49", "2026-W49", emptyList(), items)
        assertEquals(listOf("a", "b"), p.map { it.item.id })
        assertEquals(listOf("a"), plannedOn(p, "2026-12-09").map { it.item.id })
        assertEquals(listOf("b"), plannedAnyDay(p, "2026-12-07", "2026-12-13").map { it.item.id })
    }

    @Test fun monthGridStartsOnMonday() {
        assertEquals(1, leadingBlanks("2026-12-01")) // a Tuesday
        assertEquals(6, leadingBlanks("2026-11-01")) // a Sunday
        assertEquals(0, leadingBlanks("2027-02-01")) // a Monday
    }

    @Test fun rangeLabelNamesBothEnds() {
        assertEquals("30 Nov – 6 Dec 2026", rangeLabel("2026-11-30", "2026-12-06"))
    }
}
