package com.corelearnly.brain.feature.commitments

import com.corelearnly.brain.api.models.Category
import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.CommitmentUpdate
import com.corelearnly.brain.api.models.NewCommitment
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.api.models.Weekday
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Labels

val WORKDAYS = listOf(Weekday.monday, Weekday.tuesday, Weekday.wednesday, Weekday.thursday, Weekday.friday)
val WEEKEND = listOf(Weekday.saturday, Weekday.sunday)

/**
 * The commitment form (website CommitmentsPage.tsx). Only the rule is
 * stored; the server works out the days. Nothing here computes a date.
 */
data class CommitmentDraft(
    val title: String = "",
    val kind: CommitmentKind = CommitmentKind.habit,
    val ruleKind: Rule.Kind = Rule.Kind.daily,
    val weekday: Weekday = Weekday.sunday,
    val weekdays: Set<Weekday> = WORKDAYS.toSet(),
    val day: Int = 1,
    val n: Int = 1,
    val minutes: String = "15",
    val note: String = "",
    val category: Category? = null,
    val goalId: String? = null,
    val startOn: DayKey,
    val endOn: DayKey? = null,
) {
    /** Whole minutes, 0 to 1440, as the website clamps the field. */
    val minutesValue: Int get() = (minutes.trim().toDoubleOrNull() ?: 0.0).let { Math.round(it).toInt() }.coerceIn(0, 1440)

    val ruleValid: Boolean get() = ruleKind != Rule.Kind.weeklyOnDays || weekdays.isNotEmpty()
    val canSave: Boolean get() = title.isNotBlank() && ruleValid

    /** Only the fields the rule's shape uses (anything else is the server's `invalid_rule`). */
    fun rule(): Rule = when (ruleKind) {
        Rule.Kind.daily -> Rule(kind = Rule.Kind.daily)
        Rule.Kind.weeklyOn -> Rule(kind = Rule.Kind.weeklyOn, weekday = weekday)
        // Sunday first, the server's week order.
        Rule.Kind.weeklyOnDays -> Rule(kind = Rule.Kind.weeklyOnDays, weekdays = Labels.WEEKDAYS_SUN_FIRST.filter { it in weekdays }.toCollection(LinkedHashSet()))
        Rule.Kind.monthlyOnDay -> Rule(kind = Rule.Kind.monthlyOnDay, day = day)
        Rule.Kind.monthlyOnNthWeekday, Rule.Kind.quarterlyOnNthWeekday -> Rule(kind = ruleKind, n = n, weekday = weekday)
    }

    fun toNew(): NewCommitment = NewCommitment(
        id = "", // made by Repo.createCommitment
        title = title.trim(), kind = kind, rule = rule(), minutes = minutesValue, startOn = startOn, paused = false,
        note = note.trim().ifEmpty { null }, category = category, goalId = goalId, endOn = endOn,
    )

    /** Only what changed; removing category, goal, end or note goes in `clear`. */
    fun changes(c: Commitment): CommitmentUpdate {
        val clear = mutableListOf<CommitmentUpdate.Clear>()
        val t = title.trim()
        val nt = note.trim()
        val r = rule()
        var note: String? = null
        var category: Category? = null
        var goalId: String? = null
        var endOn: String? = null
        if (nt != (c.note ?: "")) { if (nt.isNotEmpty()) note = nt else clear += CommitmentUpdate.Clear.note }
        if (this.category != c.category) { if (this.category != null) category = this.category else clear += CommitmentUpdate.Clear.category }
        if (this.goalId != c.goalId) { if (this.goalId != null) goalId = this.goalId else clear += CommitmentUpdate.Clear.goalId }
        if (this.endOn != c.endOn) { if (this.endOn != null) endOn = this.endOn else clear += CommitmentUpdate.Clear.endOn }
        return CommitmentUpdate(
            title = t.takeIf { it != c.title },
            kind = kind.takeIf { it != c.kind },
            rule = r.takeIf { !sameRule(it, c.rule) },
            minutes = minutesValue.takeIf { it != c.minutes },
            startOn = startOn.takeIf { it != c.startOn },
            note = note, category = category, goalId = goalId, endOn = endOn,
            clear = clear.takeIf { it.isNotEmpty() },
        )
    }

    companion object {
        fun of(c: Commitment) = CommitmentDraft(
            title = c.title, kind = c.kind, ruleKind = c.rule.kind,
            weekday = c.rule.weekday ?: Weekday.sunday,
            weekdays = c.rule.weekdays ?: WORKDAYS.toSet(),
            day = c.rule.day ?: 1, n = c.rule.n ?: 1,
            minutes = c.minutes.toString(), note = c.note ?: "", category = c.category, goalId = c.goalId,
            startOn = c.startOn, endOn = c.endOn,
        )
    }
}

/** Two rules are the same shape with the same values; weekday sets compare as sets. */
fun sameRule(a: Rule, b: Rule): Boolean =
    a.kind == b.kind && a.weekday == b.weekday && a.day == b.day && a.n == b.n &&
        (a.weekdays ?: emptySet<Weekday>()) == (b.weekdays ?: emptySet<Weekday>())

val NTH = listOf("First", "Second", "Third", "Fourth", "Fifth")
