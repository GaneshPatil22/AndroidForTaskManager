package com.corelearnly.brain.data

import com.corelearnly.brain.api.models.ClassifiedCategory
import com.corelearnly.brain.api.models.ClassifiedDate
import com.corelearnly.brain.api.models.ClassifiedEffort
import com.corelearnly.brain.api.models.ClassifiedGoal
import com.corelearnly.brain.api.models.ClassifiedItemType
import com.corelearnly.brain.api.models.DecidedBy
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.core.BrainJson
import com.corelearnly.brain.outbox.PlannedRow
import com.corelearnly.brain.outbox.Planning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

fun item(id: String, captureId: String? = null, plannedDay: String? = null, plannedWeek: String? = null) = Item(
    id = id, title = "t$id", status = ItemStatus.open,
    type = ClassifiedItemType(confidence = 0.5, decidedBy = DecidedBy.t0),
    effort = ClassifiedEffort(confidence = 0.5, decidedBy = DecidedBy.t0),
    dueAt = ClassifiedDate(confidence = 0.0, decidedBy = DecidedBy.t0),
    goal = ClassifiedGoal(confidence = 0.0, decidedBy = DecidedBy.t0),
    category = ClassifiedCategory(confidence = 0.0, decidedBy = DecidedBy.t0),
    createdAt = "2026-11-30T00:00:00Z", updatedAt = "2026-11-30T00:00:00Z",
    captureId = captureId, plannedDay = plannedDay, plannedWeek = plannedWeek,
)

class PlannedTest {
    @Test fun planTomorrowSendsPlannedDayAndNeverDueAt() {
        val entries = listOf(PlannedRow("C1", day = "2026-12-01", week = null, text = "x", addedOn = "2026-11-30"))
        val c = PlannedStore.changes(entries, listOf(item("I1", captureId = "C1"))).single()
        assertEquals(Planning(plannedDay = "2026-12-01"), c.planning)
        val wire = BrainJson.encodeToString(com.corelearnly.brain.api.models.ItemUpdate.serializer(), c.planning.toUpdate())
        assertEquals("""{"plannedDay":"2026-12-01"}""", wire)
        assertFalse(wire.contains("dueAt"))
    }

    @Test fun weekOnlyEntriesSendTheWeek() {
        val entries = listOf(PlannedRow("C1", day = null, week = "2026-W50", text = "x", addedOn = "2026-11-30"))
        assertEquals(Planning(plannedWeek = "2026-W50"), PlannedStore.changes(entries, listOf(item("I1", "C1"))).single().planning)
    }

    @Test fun nothingUntilTheItemExistsOrWhenAlreadyPlanned() {
        val entries = listOf(PlannedRow("C1", "2026-12-01", null, "x", "2026-11-30"))
        assertEquals(0, PlannedStore.changes(entries, emptyList()).size)
        assertEquals(0, PlannedStore.changes(entries, listOf(item("I1", "C1", plannedDay = "2026-12-01"))).size)
    }
}
