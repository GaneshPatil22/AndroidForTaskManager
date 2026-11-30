package com.corelearnly.brain.feature.goals

import com.corelearnly.brain.api.models.Goal
import com.corelearnly.brain.api.models.GoalStatus
import com.corelearnly.brain.api.models.GoalUpdate
import com.corelearnly.brain.api.models.NewGoal
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Periods

/**
 * How the Goals screen groups goals (website GoalsPage.tsx): each quarter
 * with its quarter goals, the month goals rolling up into them, and its
 * three months' loose goals. Calendar grouping only; Brain's order is never
 * touched and nothing is ranked.
 */
object GoalTree {
    data class Node(val goal: Goal, val children: List<Goal>)
    data class Month(val month: String, val loose: List<Goal>, val lapsed: Boolean, val allRolledUp: Boolean)
    data class Quarter(val q: String, val goals: List<Node>, val lapsed: Boolean, val months: List<Month>)
    data class Tree(val current: List<Quarter>, val openEnded: List<Goal>, val past: List<Quarter>)

    fun build(goals: List<Goal>, today: DayKey): Tree {
        val thisQ = Periods.quarterOf(today)
        val qs = linkedSetOf(thisQ, Periods.shift(thisQ, 1))
        for (g in goals) {
            val p = g.period ?: continue
            val parsed = Periods.parse(p) ?: continue
            qs += if (parsed.horizon == Periods.Horizon.Quarter) p else Periods.quarterOfMonth(p)
        }
        val desc = qs.sortedDescending()
        val current = desc.filter { Periods.bounds(it).through >= today }.reversed()
        val past = desc.filter { Periods.bounds(it).through < today }
        return Tree(
            current = current.map { quarter(it, goals, today) },
            openEnded = goals.filter { it.period == null },
            past = past.map { quarter(it, goals, today) },
        )
    }

    fun quarter(q: String, goals: List<Goal>, today: DayKey): Quarter {
        val qGoals = goals.filter { it.period == q }
        val qIds = qGoals.map { it.id }.toSet()
        val months = Periods.monthsIn(q).mapNotNull { m ->
            val loose = goals.filter { it.period == m && it.parentId !in qIds }
            val lapsed = Periods.bounds(m).through < today
            if (lapsed && loose.isEmpty()) null
            else Month(m, loose, lapsed, allRolledUp = loose.isEmpty() && goals.any { it.period == m })
        }
        return Quarter(
            q = q,
            goals = qGoals.map { g -> Node(g, goals.filter { it.parentId == g.id }) },
            lapsed = Periods.bounds(q).through < today,
            months = months,
        )
    }

    /** Periods worth offering: this and the next two months and quarters, plus the goal's own. */
    fun periodOptions(today: DayKey, extra: String? = null): List<String> {
        val m = Periods.monthOf(today)
        val q = Periods.quarterOf(today)
        val set = linkedSetOf(m, Periods.shift(m, 1), Periods.shift(m, 2), q, Periods.shift(q, 1), Periods.shift(q, 2))
        if (extra != null && Periods.parse(extra) != null) set += extra
        return set.sortedWith(
            compareBy<String> { Periods.bounds(it).from }
                .thenBy { if (Periods.parse(it)!!.horizon == Periods.Horizon.Quarter) 0 else 1 },
        )
    }

    /** Quarter goals a month goal could roll up into: active ones for the quarter holding the month. */
    fun parentOptions(goals: List<Goal>, period: String?, self: String? = null): List<Goal> {
        if (period == null || Periods.parse(period)?.horizon != Periods.Horizon.Month) return emptyList()
        val q = Periods.quarterOfMonth(period)
        return goals.filter { it.period == q && it.id != self && it.status == GoalStatus.active }
    }
}

/** "2 of 6 · November 2026". A count of things: no units, no currency, no totals. */
fun countText(goal: Goal): String? {
    val t = goal.targetCount ?: return null
    return "${goal.doneCount ?: 0} of $t" + (goal.periodText?.let { " · $it" } ?: "")
}

/** The goal form, new or edit. `period` and `parentId` null mean none. */
data class GoalDraft(
    val title: String = "",
    val period: String? = null,
    val parentId: String? = null,
    val count: Boolean = false,
    val target: String = "",
) {
    /** The target as a whole number 1–1000, or null if the field isn't one. */
    val targetCount: Int? get() = target.trim().toIntOrNull()?.takeIf { it in 1..1000 }
    val targetBad: Boolean get() = count && targetCount == null
    val canCreate: Boolean get() = title.isNotBlank() && !targetBad

    fun toNew(): NewGoal? {
        if (!canCreate) return null
        // The id is made by Repo.createGoal (a ULID).
        return NewGoal(id = "", title = title.trim(), period = period, parentId = parentId, targetCount = if (count) targetCount else null)
    }

    /** Only what changed; removals go in `clear`. Null when the target isn't valid. */
    fun changes(goal: Goal): GoalUpdate? {
        val clear = mutableListOf<GoalUpdate.Clear>()
        val t = title.trim()
        var period: String? = null
        var parent: String? = null
        var target: Int? = null
        if (this.period != goal.period) { if (this.period != null) period = this.period else clear += GoalUpdate.Clear.period }
        if (parentId != goal.parentId) { if (parentId != null) parent = parentId else clear += GoalUpdate.Clear.parentId }
        if (count) {
            val n = targetCount ?: return null
            if (n != goal.targetCount) target = n
        } else if (goal.targetCount != null) clear += GoalUpdate.Clear.targetCount
        return GoalUpdate(
            title = t.takeIf { it.isNotEmpty() && it != goal.title },
            period = period, parentId = parent, targetCount = target,
            clear = clear.takeIf { it.isNotEmpty() },
        )
    }

    companion object {
        fun of(goal: Goal) = GoalDraft(
            title = goal.title, period = goal.period, parentId = goal.parentId,
            count = goal.targetCount != null, target = goal.targetCount?.toString() ?: "",
        )
    }
}
