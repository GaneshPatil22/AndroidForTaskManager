package com.corelearnly.brain.feature.commitments

import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.ScheduledCommitment
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days

/**
 * One commitment on one day, as drawn. `day` is the day it falls on by its
 * rule: what the API path takes. `place` is where it shows (`movedTo` if
 * moved). `daysLate` is set on a carried payment or ritual: an earlier day's,
 * still owed, shown today, and every mark names that earlier day.
 */
data class OccurrenceView(
    val commitment: Commitment,
    val day: DayKey,
    val place: DayKey,
    val state: OccurrenceState? = null,
    val movedTo: DayKey? = null,
    val daysLate: Int? = null,
) {
    val carried get() = daysLate != null
}

/** A row of the plan's `commitments`. A carried row is marked on its `originalDay`, never today. */
fun fromScheduled(s: ScheduledCommitment, planDay: DayKey): OccurrenceView =
    if (s.originalDay != null) OccurrenceView(s.commitment, day = s.originalDay!!, place = planDay, daysLate = s.daysLate ?: 0)
    else OccurrenceView(s.commitment, day = s.movedFrom ?: planDay, place = planDay, state = s.state, movedTo = s.movedTo)

/** The PUT (or DELETE when state is null) for one row: always on the day it fell on. */
data class OccurrenceRequest(val id: String, val day: DayKey, val state: OccurrenceState?, val movedTo: DayKey? = null)

fun occurrenceRequest(o: OccurrenceView, state: OccurrenceState?, movedTo: DayKey? = null) =
    OccurrenceRequest(o.commitment.id, o.day, state, movedTo)

/** "4 days late (due 26 Nov)". */
fun lateText(o: OccurrenceView): String {
    val n = o.daysLate ?: 0
    return "$n day${if (n == 1) "" else "s"} late (due ${Days.dayMonth(o.day)})"
}
