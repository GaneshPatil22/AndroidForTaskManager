package com.corelearnly.brain.data

import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.api.models.ScheduledCommitment
import com.corelearnly.brain.feature.commitments.fromScheduled
import com.corelearnly.brain.feature.commitments.lateText
import com.corelearnly.brain.feature.commitments.occurrenceRequest
import org.junit.Assert.assertEquals
import org.junit.Test

class OccurrenceTest {
    private val rent = Commitment(
        id = "01JDQ5Z8X3V7K2M9N4P6R8T0W1", title = "Rent", kind = CommitmentKind.payment,
        rule = Rule(kind = Rule.Kind.monthlyOnDay, day = 26), ruleText = "Every month on the 26th", minutes = 5,
        startOn = "2026-01-01", paused = false, streak = 0, createdAt = "x", updatedAt = "x",
    )

    @Test fun aCarriedRowIsMarkedOnItsOriginalDayNeverToday() {
        val v = fromScheduled(ScheduledCommitment(commitment = rent, originalDay = "2026-11-26", daysLate = 4), planDay = "2026-11-30")
        assertEquals("2026-11-26", occurrenceRequest(v, OccurrenceState.done).day)
        assertEquals("2026-11-26", occurrenceRequest(v, OccurrenceState.skipped).day)
        val moved = occurrenceRequest(v, OccurrenceState.moved, movedTo = "2026-12-01")
        assertEquals("2026-11-26", moved.day)
        assertEquals("2026-12-01", moved.movedTo)
        assertEquals("4 days late (due 26 Nov)", lateText(v))
    }

    @Test fun aMovedInRowIsMarkedOnTheDayItCameFrom() {
        val v = fromScheduled(ScheduledCommitment(commitment = rent, movedFrom = "2026-11-28", state = OccurrenceState.moved), "2026-11-30")
        assertEquals("2026-11-28", occurrenceRequest(v, OccurrenceState.done).day)
        assertEquals("2026-11-30", v.place)
    }

    @Test fun todaysRowIsMarkedToday() {
        val v = fromScheduled(ScheduledCommitment(commitment = rent), "2026-11-30")
        assertEquals("2026-11-30", occurrenceRequest(v, null).day)
    }
}
