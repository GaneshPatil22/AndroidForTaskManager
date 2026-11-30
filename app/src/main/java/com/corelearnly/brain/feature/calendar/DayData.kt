package com.corelearnly.brain.feature.calendar

import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.DailyPlan
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.JournalEntry
import com.corelearnly.brain.api.models.Occurrence
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.api.models.WeekTask
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.WeekKey
import com.corelearnly.brain.feature.commitments.OccurrenceView

/** Everything the calendar shows for one day (the website's `DayData`). */
data class DayData(
    val day: DayKey,
    val occurrences: List<OccurrenceView> = emptyList(),
    val bigTask: DailyPlan? = null,
    val journal: JournalEntry? = null,
    /** Open items due that day, in the user's timezone. */
    val due: List<Item> = emptyList(),
)

/**
 * Groups what the server returned for a range by day (website useDays.ts).
 * Only grouping: each occurrence is placed where the server says (`movedTo`,
 * else `day`), and the order within a day is the server's. A moved-away
 * occurrence also shows, quietly, on its own day. Nothing is computed about
 * which days a commitment falls on.
 */
fun groupDays(
    from: DayKey,
    through: DayKey,
    occurrences: List<Occurrence>,
    commitments: List<Commitment>,
    plans: List<DailyPlan>,
    journal: List<JournalEntry>,
    items: List<Item>,
    tz: String,
): List<DayData> {
    val byId = commitments.associateBy { it.id }
    val occ = LinkedHashMap<DayKey, MutableList<OccurrenceView>>()
    var d = from
    while (d <= through) { occ[d] = mutableListOf(); d = Days.addDays(d, 1) }

    for (o in occurrences) {
        val c = byId[o.commitmentId] ?: continue
        val place = o.movedTo ?: o.day
        occ[place]?.let { at ->
            val state = if (place != o.day && o.state == OccurrenceState.moved) null else o.state
            at += OccurrenceView(c, day = o.day, place = place, state = state, movedTo = o.movedTo)
        }
        if (o.state == OccurrenceState.moved && o.movedTo != null && o.movedTo != o.day) {
            occ[o.day]?.let { home -> home += OccurrenceView(c, day = o.day, place = o.day, state = OccurrenceState.moved, movedTo = o.movedTo) }
        }
    }
    val big = plans.associateBy { it.day }
    val notes = journal.associateBy { it.day }
    val due = HashMap<DayKey, MutableList<Item>>()
    for (i in items) {
        if (i.status != ItemStatus.open) continue
        val at = i.dueAt.`value`?.let(Days::parseInstant) ?: continue
        val k = Days.dayKey(at, tz)
        if (k in occ) due.getOrPut(k) { mutableListOf() } += i
    }
    return occ.map { (k, list) -> DayData(k, list, big[k], notes[k], due[k].orEmpty()) }
}

/** Daily habits: one "N of M daily" line, not seven rows a day. */
fun habits(d: DayData) = d.occurrences.filter { it.commitment.rule.kind == Rule.Kind.daily }

/** Everything that isn't a daily habit: payments, rituals, blocks, weekly habits. */
fun dated(d: DayData) = d.occurrences.filter { it.commitment.rule.kind != Rule.Kind.daily }

data class HabitCount(val done: Int, val due: Int)

/** Done out of those still due that day (moved and skipped ones don't count). */
fun habitCount(d: DayData): HabitCount {
    val h = habits(d)
    return HabitCount(
        done = h.count { it.state == OccurrenceState.done },
        due = h.count { it.state != OccurrenceState.moved && it.state != OccurrenceState.skipped },
    )
}

/** A month cell's commitments: dated ones, without the quiet moved-away copies. */
fun monthDated(d: DayData) = dated(d).filter { it.state != OccurrenceState.moved }

/** A planned task; its age is the server's, when it has one. */
data class Planned(val item: Item, val weeksOld: Int? = null)

/**
 * The tasks planned into `week`. For the current week, the plan's own list
 * (with the server's ages, in its order); for another week, the open items
 * planned into it, as the server listed them.
 */
fun plannedFor(week: WeekKey, currentWeek: WeekKey, planWeek: WeekKey?, planTasks: List<WeekTask>?, items: List<Item>): List<Planned> =
    if (week == currentWeek && planWeek == week && planTasks != null) planTasks.map { Planned(it.item, it.weeksOld) }
    else items.filter { it.status == ItemStatus.open && it.plannedWeek == week }.map { Planned(it) }

/** Planned tasks for one day of the range. */
fun plannedOn(planned: List<Planned>, day: DayKey) = planned.filter { it.item.plannedDay == day }

/** "Any day": no day picked, or a day outside the range drawn. */
fun plannedAnyDay(planned: List<Planned>, from: DayKey, through: DayKey) =
    planned.filter { p -> p.item.plannedDay.let { it == null || it < from || it > through } }

/** Empty cells before the 1st, Monday first. */
fun leadingBlanks(first: DayKey) = (Days.weekday(first) + 6) % 7

/** "30 Nov – 6 Dec 2026". */
fun rangeLabel(from: DayKey, through: DayKey) = "${Days.dayMonth(from)} – ${Days.dayMonth(through)} ${through.take(4)}"
