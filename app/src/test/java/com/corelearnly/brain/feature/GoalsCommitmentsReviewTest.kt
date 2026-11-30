package com.corelearnly.brain.feature

import com.corelearnly.brain.api.models.Category
import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.CommitmentUpdate
import com.corelearnly.brain.api.models.Goal
import com.corelearnly.brain.api.models.GoalStatus
import com.corelearnly.brain.api.models.GoalUpdate
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.api.models.Weekday
import com.corelearnly.brain.core.BrainJson
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.feature.commitments.CommitmentDraft
import com.corelearnly.brain.feature.commitments.WEEKEND
import com.corelearnly.brain.feature.commitments.sameRule
import com.corelearnly.brain.feature.goals.GoalDraft
import com.corelearnly.brain.feature.goals.GoalTree
import com.corelearnly.brain.feature.goals.countText
import com.corelearnly.brain.feature.review.ReviewRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalsCommitmentsReviewTest {
    private fun goal(id: String, period: String? = null, parent: String? = null, status: GoalStatus = GoalStatus.active, target: Int? = null, done: Int? = null) =
        Goal(id = id, title = "Goal $id", status = status, createdAt = "2026-11-01T00:00:00Z", period = period, parentId = parent, targetCount = target, doneCount = done)

    private fun commitment(rule: Rule = Rule(kind = Rule.Kind.daily), note: String? = null, category: Category? = null, goalId: String? = null, endOn: String? = null) = Commitment(
        id = "c1", title = "Read", kind = CommitmentKind.habit, rule = rule, ruleText = "Every day", minutes = 15,
        startOn = "2026-11-01", paused = false, streak = 3, createdAt = "x", updatedAt = "x",
        note = note, category = category, goalId = goalId, endOn = endOn,
    )

    // ---------- goals ----------

    @Test fun monthGoalsRollUpIntoTheirQuarter() {
        val goals = listOf(
            goal("q", "2026-Q4"),
            goal("child", "2026-11", parent = "q"),
            goal("loose", "2026-12"),
            goal("open"),
            goal("oldMonth", "2026-10"),
        )
        val t = GoalTree.build(goals, "2026-11-30")
        assertEquals(listOf("2026-Q4", "2027-Q1"), t.current.map { it.q })
        val q4 = t.current[0]
        assertEquals(listOf("q"), q4.goals.map { it.goal.id })
        assertEquals(listOf("child"), q4.goals[0].children.map { it.id })
        // October has passed but has a loose goal, so it shows; November's only goal rolls up.
        assertEquals(listOf("2026-10", "2026-11", "2026-12"), q4.months.map { it.month })
        val nov = q4.months[1]
        assertTrue(nov.loose.isEmpty() && nov.allRolledUp && !nov.lapsed)
        assertEquals(listOf("loose"), q4.months[2].loose.map { it.id })
        assertTrue(q4.months[0].lapsed)
        assertEquals(listOf("open"), t.openEnded.map { it.id })
        assertTrue(t.past.isEmpty())
    }

    @Test fun lapsedEmptyMonthsHideAndPastQuartersAreNewestFirst() {
        val goals = listOf(goal("a", "2026-03"), goal("b", "2025-Q4"))
        val t = GoalTree.build(goals, "2026-11-30")
        assertEquals(listOf("2026-Q1", "2025-Q4"), t.past.map { it.q })
        assertEquals(listOf("2026-03"), t.past[0].months.map { it.month })
        assertTrue(t.past[1].months.isEmpty())
        // This quarter's lapsed, empty October is not shown.
        assertEquals(listOf("2026-11", "2026-12"), t.current[0].months.map { it.month })
    }

    @Test fun periodAndParentOptions() {
        assertEquals(
            listOf("2026-Q4", "2026-11", "2026-12", "2027-Q1", "2027-01", "2027-Q2"),
            GoalTree.periodOptions("2026-11-30"),
        )
        assertTrue("2026-02" in GoalTree.periodOptions("2026-11-30", "2026-02"))
        val goals = listOf(goal("q", "2026-Q4"), goal("q1", "2027-Q1"), goal("done", "2026-Q4", status = GoalStatus.achieved))
        assertEquals(listOf("q"), GoalTree.parentOptions(goals, "2026-11").map { it.id })
        assertTrue(GoalTree.parentOptions(goals, "2026-Q4").isEmpty())
        assertTrue(GoalTree.parentOptions(goals, null).isEmpty())
        assertTrue(GoalTree.parentOptions(goals, "2026-11", self = "q").isEmpty())
    }

    @Test fun countTextIsACountNeverAnAmount() {
        assertEquals("2 of 6 · November 2026", countText(goal("g", target = 6, done = 2).copy(periodText = "November 2026")))
        assertEquals("0 of 6", countText(goal("g", target = 6)))
        assertNull(countText(goal("g")))
    }

    @Test fun goalTargetIsAWholeNumberFrom1To1000() {
        assertEquals(6, GoalDraft(title = "x", count = true, target = "6").targetCount)
        assertNull(GoalDraft(count = true, target = "0").targetCount)
        assertNull(GoalDraft(count = true, target = "1001").targetCount)
        assertNull(GoalDraft(count = true, target = "").targetCount)
        assertFalse(GoalDraft(title = "x", count = true, target = "0").canCreate)
        assertTrue(GoalDraft(title = "x", count = false, target = "0").canCreate)
        val n = GoalDraft(title = " Reels ", period = "2026-11", count = true, target = "6").toNew()!!
        assertEquals("Reels", n.title)
        assertEquals(6, n.targetCount)
        assertNull(GoalDraft(title = "x", count = false, target = "6").toNew()!!.targetCount)
    }

    @Test fun goalEditSendsOnlyChangesAndClears() {
        val g = goal("g", "2026-11", parent = "q", target = 6, done = 2)
        assertEquals(GoalUpdate(), GoalDraft.of(g).changes(g))
        assertEquals(
            GoalUpdate(clear = listOf(GoalUpdate.Clear.period, GoalUpdate.Clear.parentId, GoalUpdate.Clear.targetCount)),
            GoalDraft.of(g).copy(period = null, parentId = null, count = false).changes(g),
        )
        assertEquals(GoalUpdate(title = "New", targetCount = 8), GoalDraft.of(g).copy(title = " New ", target = "8").changes(g))
        assertNull(GoalDraft.of(g).copy(target = "abc").changes(g))
    }

    // ---------- commitments ----------

    private val draft = CommitmentDraft(title = "Read", startOn = "2026-11-30")

    @Test fun eachRuleSendsOnlyItsOwnFields() {
        assertEquals(Rule(kind = Rule.Kind.daily), draft.copy(weekday = Weekday.friday, day = 4).rule())
        assertEquals(Rule(kind = Rule.Kind.weeklyOn, weekday = Weekday.friday), draft.copy(ruleKind = Rule.Kind.weeklyOn, weekday = Weekday.friday).rule())
        assertEquals(Rule(kind = Rule.Kind.monthlyOnDay, day = 31), draft.copy(ruleKind = Rule.Kind.monthlyOnDay, day = 31).rule())
        assertEquals(
            Rule(kind = Rule.Kind.quarterlyOnNthWeekday, n = 2, weekday = Weekday.monday),
            draft.copy(ruleKind = Rule.Kind.quarterlyOnNthWeekday, n = 2, weekday = Weekday.monday).rule(),
        )
        assertEquals(
            Rule(kind = Rule.Kind.monthlyOnNthWeekday, n = 5, weekday = Weekday.sunday),
            draft.copy(ruleKind = Rule.Kind.monthlyOnNthWeekday, n = 5).rule(),
        )
    }

    @Test fun daysOfTheWeekSendsOnlyTheSetSundayFirst() {
        val r = draft.copy(ruleKind = Rule.Kind.weeklyOnDays, weekday = Weekday.friday, weekdays = setOf(Weekday.saturday, Weekday.monday, Weekday.sunday)).rule()
        assertEquals(listOf(Weekday.sunday, Weekday.monday, Weekday.saturday), r.weekdays!!.toList())
        assertNull(r.weekday)
        assertEquals("""{"kind":"weeklyOnDays","weekdays":["sunday","monday","saturday"]}""", BrainJson.encodeToString(Rule.serializer(), r))
        assertFalse(draft.copy(ruleKind = Rule.Kind.weeklyOnDays, weekdays = emptySet()).canSave)
        assertTrue(draft.copy(ruleKind = Rule.Kind.weeklyOnDays, weekdays = WEEKEND.toSet()).canSave)
        assertFalse(draft.copy(title = "  ").canSave)
    }

    @Test fun minutesAreWholeAndClamped() {
        assertEquals(0, draft.copy(minutes = "").minutesValue)
        assertEquals(1440, draft.copy(minutes = "9999").minutesValue)
        assertEquals(45, draft.copy(minutes = "45").minutesValue)
    }

    @Test fun newCommitmentKeepsNoteAsText() {
        val n = draft.copy(kind = CommitmentKind.payment, note = " 22k ", ruleKind = Rule.Kind.monthlyOnDay, day = 4).toNew()
        assertEquals("22k", n.note)
        assertEquals(Rule(kind = Rule.Kind.monthlyOnDay, day = 4), n.rule)
        assertNull(draft.toNew().note)
        assertEquals(false, n.paused)
    }

    @Test fun commitmentEditSendsOnlyChangesAndClears() {
        val c = commitment(note = "22k", category = Category.money, goalId = "g", endOn = "2026-12-31",
            rule = Rule(kind = Rule.Kind.weeklyOnDays, weekdays = linkedSetOf(Weekday.sunday, Weekday.saturday)))
        val same = CommitmentDraft.of(c)
        assertEquals(CommitmentUpdate(), same.changes(c))
        // Same days, different order: not a change.
        assertEquals(CommitmentUpdate(), same.copy(weekdays = setOf(Weekday.saturday, Weekday.sunday)).changes(c))
        assertEquals(
            CommitmentUpdate(clear = listOf(CommitmentUpdate.Clear.note, CommitmentUpdate.Clear.category, CommitmentUpdate.Clear.goalId, CommitmentUpdate.Clear.endOn)),
            same.copy(note = " ", category = null, goalId = null, endOn = null).changes(c),
        )
        assertEquals(
            CommitmentUpdate(title = "Read more", minutes = 20, rule = Rule(kind = Rule.Kind.daily)),
            same.copy(title = "Read more ", minutes = "20", ruleKind = Rule.Kind.daily).changes(c),
        )
        assertTrue(sameRule(Rule(kind = Rule.Kind.daily), Rule(kind = Rule.Kind.daily)))
        assertFalse(sameRule(Rule(kind = Rule.Kind.monthlyOnDay, day = 4), Rule(kind = Rule.Kind.monthlyOnDay, day = 5)))
    }

    // ---------- review ----------

    @Test fun reviewRanges() {
        val today = "2026-11-30" // a Monday
        assertEquals(ReviewRange.Scope.Week, ReviewRange.initialScope(today))
        assertEquals(ReviewRange.Scope.Month, ReviewRange.initialScope("2026-12-03"))
        assertEquals(ReviewRange.Scope.Week, ReviewRange.initialScope("2026-12-06")) // a Sunday
        assertEquals(-1, ReviewRange.initialOffset(ReviewRange.Scope.Month, "2026-12-03"))

        val w = ReviewRange.range(ReviewRange.Scope.Week, today, -1)
        assertEquals("2026-11-23" to "2026-11-29", w.from to w.through)
        val m = ReviewRange.range(ReviewRange.Scope.Month, today, 1)
        assertEquals("2026-12-01" to "2026-12-31", m.from to m.through)
        val q = ReviewRange.range(ReviewRange.Scope.Quarter, today, 0)
        assertEquals("2026-10-01" to "2026-12-31", q.from to q.through)
        // The server looks at up to 92 days.
        for (s in ReviewRange.Scope.entries) for (o in -8..8) {
            val r = ReviewRange.range(s, today, o)
            assertTrue(Days.between(r.from, r.through) + 1 <= 92)
        }
        assertEquals("Week of 23 Nov, Monday to Sunday", ReviewRange.title(ReviewRange.Scope.Week, w))
        assertEquals("Q4 2026", ReviewRange.title(ReviewRange.Scope.Quarter, q))
        assertEquals(30, ReviewRange.daysElapsed(ReviewRange.range(ReviewRange.Scope.Month, today, 0), today))
        assertEquals(0, ReviewRange.daysElapsed(m, today))
        assertEquals(7, ReviewRange.daysElapsed(w, today))
    }
}
