package com.corelearnly.brain.widget

import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.Occurrence
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.Plan
import com.corelearnly.brain.api.models.WeekTask
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.WeekKey
import com.corelearnly.brain.domain.Weeks
import com.corelearnly.brain.feature.commitments.OccurrenceView
import com.corelearnly.brain.feature.commitments.fromScheduled
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/*
 * What each widget shows, as plain functions (tested in WidgetLogicTest).
 * Nothing here ranks, scores or schedules: rows keep the server's order,
 * and which day a commitment falls on always comes from the server
 * (`plan.commitments`, `/v1/occurrences`). Dates only place rows on a day.
 */

/** A tick that is on its way to the server: (commitment, the day it is marked on). */
data class OccKey(val id: String, val day: DayKey)

// ---------- This week ----------

data class WeekRows(
    /** `plan.plannedToday`, still open. */
    val today: List<Item>,
    /** The rest of `plan.week.tasks`, oldest first as sent, still open. */
    val week: List<WeekTask>,
    /** Done tasks planned for a day of this week or for the week. */
    val done: List<Item>,
) {
    val empty get() = today.isEmpty() && week.isEmpty() && done.isEmpty()
}

/**
 * The This week widget. `items` is the full item list (it holds the done
 * ones, which the plan leaves out); `pending` are ticks still being sent,
 * shown at once.
 */
fun weekRows(plan: Plan, items: List<Item>?, pending: Map<String, ItemStatus> = emptyMap()): WeekRows {
    val known = items?.associateBy { it.id } ?: emptyMap()
    fun status(i: Item) = pending[i.id] ?: known[i.id]?.status ?: i.status
    val todayIds = plan.plannedToday.map { it.id }.toSet()
    val today = plan.plannedToday.filter { status(it) == ItemStatus.`open` }
    val week = plan.week.tasks.filter { it.item.id !in todayIds && status(it.item) == ItemStatus.`open` }

    val days = daysThrough(plan.week.start, plan.week.end).toSet()
    fun inWeek(i: Item) = (i.plannedDay != null && i.plannedDay in days) || i.plannedWeek == plan.week.week
    val all = LinkedHashMap<String, Item>()
    items?.forEach { all[it.id] = it }
    (plan.plannedToday + plan.week.tasks.map { it.item }).forEach { all.putIfAbsent(it.id, it) }
    val done = all.values.filter { status(it) == ItemStatus.done && inWeek(it) }.map { it.copy(status = ItemStatus.done) }
    return WeekRows(today, week, done)
}

/** "This week · 30 Nov – 6 Dec". */
fun weekTitle(plan: Plan) = "This week · ${Days.dayMonth(plan.week.start)} – ${Days.dayMonth(plan.week.end)}"

// ---------- Habits ----------

enum class Dot { Done, Past, Today, Future }

data class HabitRow(
    val commitment: Commitment,
    /** Today's occurrence, when the habit falls on today. Ticked on its own day. */
    val today: OccurrenceView?,
    val doneToday: Boolean,
    /** Each day this month it falls on, in date order. */
    val dots: List<Pair<DayKey, Dot>>,
)

data class HabitRows(val open: List<HabitRow>, val doneToday: List<HabitRow>) {
    val empty get() = open.isEmpty() && doneToday.isEmpty()
}

private fun place(o: Occurrence): DayKey = o.movedTo ?: o.day

private fun state(o: Occurrence, pending: Map<OccKey, OccurrenceState?>): OccurrenceState? {
    val k = OccKey(o.commitmentId, o.day)
    return if (pending.containsKey(k)) pending[k] else o.state
}

/**
 * Habits that are not paused and fall on at least one day of
 * [from]..[through] (this month), in the server's commitment order.
 */
fun habitRows(
    commitments: List<Commitment>,
    occurrences: List<Occurrence>,
    today: DayKey,
    from: DayKey,
    through: DayKey,
    pending: Map<OccKey, OccurrenceState?> = emptyMap(),
): HabitRows {
    val byId = occurrences.groupBy { it.commitmentId }
    val rows = commitments.filter { it.kind == CommitmentKind.habit && !it.paused }.mapNotNull { c ->
        val mine = byId[c.id].orEmpty().filter { place(it) in from..through }.sortedBy { place(it) }
        if (mine.isEmpty()) return@mapNotNull null
        val todays = mine.firstOrNull { place(it) == today }
        val dots = mine.map { o ->
            val p = place(o)
            p to when {
                state(o, pending) == OccurrenceState.done -> Dot.Done
                p == today -> Dot.Today
                p < today -> Dot.Past
                else -> Dot.Future
            }
        }
        val view = todays?.let { OccurrenceView(c, day = it.day, place = today, state = state(it, pending), movedTo = it.movedTo) }
        HabitRow(c, view, view?.state == OccurrenceState.done, dots)
    }
    val (done, open) = rows.partition { it.doneToday }
    return HabitRows(open, done)
}

// ---------- Rituals & payments ----------

data class DueRow(
    /** Ticks go through `occurrenceRequest(view, …)`: a carried row is marked on its `originalDay`. */
    val view: OccurrenceView,
    /** "4 days late", "Today", "Tue 22 Dec". */
    val whenText: String,
)

data class RitualRows(
    /** Today's, payments first, then rituals. */
    val today: List<DueRow>,
    /** The rest of the month: missed (carried) first, then payments by date, then rituals by date. */
    val all: List<DueRow>,
    /** This month's done ones, by date. */
    val done: List<DueRow>,
) {
    val empty get() = today.isEmpty() && all.isEmpty() && done.isEmpty()
}

private val DUES = setOf(CommitmentKind.ritual, CommitmentKind.payment)

/** Payments before rituals; the order within each kind is kept (stable sort). */
private fun paymentsFirst(rows: List<DueRow>) = rows.sortedBy { if (it.view.commitment.kind == CommitmentKind.payment) 0 else 1 }

/**
 * Today: today's unresolved ones, payments then rituals. All: the plan's
 * carried rows (missed: an earlier day's, still unresolved, marked on their
 * `originalDay`), then this month's later payments by date, then rituals by
 * date. Done: this month's done ones. Nothing is computed about which days
 * a commitment falls on; the days are the server's. A note ("22k") is text.
 */
fun ritualRows(
    plan: Plan?,
    commitments: List<Commitment>,
    occurrences: List<Occurrence>,
    today: DayKey,
    pending: Map<OccKey, OccurrenceState?> = emptyMap(),
): RitualRows {
    fun st(v: OccurrenceView): OccurrenceState? = OccKey(v.commitment.id, v.day).let { if (pending.containsKey(it)) pending[it] else v.state }
    val byId = commitments.associateBy { it.id }

    // The plan is today's only once it has been fetched today.
    val todays = plan?.takeIf { it.day == today }
    val missed = mutableListOf<DueRow>()
    val todayRows = mutableListOf<DueRow>()
    if (todays != null) {
        val views = todays.commitments.filter { it.commitment.kind in DUES }.map { fromScheduled(it, todays.day) }
        for (v in views.filter { it.carried && st(it) == null }) missed += DueRow(v, lateShort(v.daysLate ?: 0))
        for (v in views.filter { !it.carried && planOpen(st(it), it.movedTo) }) todayRows += DueRow(v, "Today")
    }

    val mine = occurrences.mapNotNull { o -> byId[o.commitmentId]?.takeIf { it.kind in DUES }?.let { c -> OccurrenceView(c, o.day, place(o), o.state, o.movedTo) } }
    // Without today's plan, today's still come from the month's occurrences.
    if (todays == null) for (v in mine.filter { it.place == today && occOpen(st(it)) }) todayRows += DueRow(v, "Today")

    val month = mine.sortedBy { it.place }
    val later = month.filter { it.place > today && occOpen(st(it)) }.map { DueRow(it, whenLabel(it.place, today)) }
    val done = month.filter { st(it) == OccurrenceState.done }.map { DueRow(it.copy(state = OccurrenceState.done), whenLabel(it.place, today)) }
    return RitualRows(paymentsFirst(todayRows), missed + paymentsFirst(later), done)
}

/** A plan row is still to do: nothing recorded, or moved here from another day (not moved away). */
private fun planOpen(state: OccurrenceState?, movedTo: DayKey?) = state == null || (state == OccurrenceState.moved && movedTo == null)

/** An occurrence is still to do on its place: nothing recorded, or moved (it is placed on `movedTo`). */
private fun occOpen(state: OccurrenceState?) = state == null || state == OccurrenceState.moved

private fun lateShort(n: Int) = "$n day${if (n == 1) "" else "s"} late"

fun whenLabel(day: DayKey, today: DayKey): String = when (day) {
    today -> "Today"
    Days.addDays(today, 1) -> "Tomorrow"
    else -> Days.short(day)
}

// ---------- shared ----------

/** The calendar month of [today]: first and last day. */
fun monthRange(today: DayKey): Pair<DayKey, DayKey> {
    val d = LocalDate.parse(today)
    return d.withDayOfMonth(1).toString() to d.withDayOfMonth(d.lengthOfMonth()).toString()
}

private fun daysThrough(start: DayKey, end: DayKey): List<DayKey> =
    (0..Days.between(start, end).coerceIn(0, 31)).map { Days.addDays(start, it) }

/** "Updated 10:42" in the user's zone; a copy loaded from the device has no time. */
fun updatedText(updatedAtMs: Long, tz: String, failed: Boolean): String {
    val at = if (updatedAtMs > 0) Instant.ofEpochMilli(updatedAtMs).atZone(Days.zone(tz)).format(DateTimeFormatter.ofPattern("HH:mm")) else null
    return when {
        failed && at != null -> "Couldn’t refresh · updated $at"
        failed -> "Couldn’t refresh · saved copy"
        at != null -> "Updated $at"
        else -> "Saved copy"
    }
}

// ---------- quick add ----------

/** The quick-add pop-up's day choice. Never `dueAt`: a planned day is an intention. */
sealed interface DayChoice {
    data object AnyDay : DayChoice
    data object Today : DayChoice
    data object Tomorrow : DayChoice
    data class Picked(val day: DayKey) : DayChoice
}

/** (plannedDay, plannedWeek) for a quick add: exactly one is set. */
fun quickAddTarget(choice: DayChoice, today: DayKey): Pair<DayKey?, WeekKey?> = when (choice) {
    DayChoice.AnyDay -> null to Weeks.of(today)
    DayChoice.Today -> today to null
    DayChoice.Tomorrow -> Days.addDays(today, 1) to null
    is DayChoice.Picked -> choice.day to null
}

/** The last day the pop-up can plan for: the end of next week. */
fun quickAddMaxDay(today: DayKey): DayKey = Weeks.end(Weeks.add(Weeks.of(today), 1))!!
