package com.corelearnly.brain.feature

import com.corelearnly.brain.api.models.Capture
import com.corelearnly.brain.api.models.CaptureSource
import com.corelearnly.brain.api.models.CaptureStatus
import com.corelearnly.brain.api.models.ClassifiedItemType
import com.corelearnly.brain.api.models.DecidedBy
import com.corelearnly.brain.api.models.Edge
import com.corelearnly.brain.api.models.EdgeKind
import com.corelearnly.brain.api.models.EdgeSuggestedBy
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.data.item
import com.corelearnly.brain.feature.ideas.IdeaLogic
import com.corelearnly.brain.feature.inbox.InboxLogic
import com.corelearnly.brain.feature.items.ItemFilter
import com.corelearnly.brain.feature.items.ItemFilters
import com.corelearnly.brain.feature.journal.JournalWindows
import com.corelearnly.brain.outbox.Entry
import com.corelearnly.brain.outbox.EntryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun it(id: String, title: String = "t$id", status: ItemStatus = ItemStatus.open, type: ItemType? = ItemType.task, createdAt: String = "2026-11-30T00:00:00Z") =
    item(id).copy(title = title, status = status, type = ClassifiedItemType(confidence = 0.5, decidedBy = DecidedBy.t0, `value` = type), createdAt = createdAt)

class ItemFiltersTest {
    private val all = listOf(
        it("1", "Pay rent"),
        it("2", "Call mum", status = ItemStatus.done),
        it("3", "Shelf idea", type = ItemType.idea),
        it("4", "Wifi password", type = ItemType.note),
        it("5", "RENT receipt", type = ItemType.note),
        it("6", "Old thing", status = ItemStatus.dropped, type = ItemType.note),
    )

    @Test fun openByDefaultNewestFirst() {
        assertEquals(listOf("5", "4", "3", "1"), ItemFilters.apply(all, ItemFilter()).map { it.id })
    }

    @Test fun statusTypeAndSearchCombine() {
        assertEquals(listOf("2"), ItemFilters.apply(all, ItemFilter(status = ItemStatus.done)).map { it.id })
        assertEquals(listOf("6"), ItemFilters.apply(all, ItemFilter(status = ItemStatus.dropped, type = ItemType.note)).map { it.id })
        assertEquals(listOf("5", "1"), ItemFilters.apply(all, ItemFilter(query = "rent")).map { it.id })
        assertEquals(listOf("5"), ItemFilters.apply(all, ItemFilter(type = ItemType.note, query = "Rent")).map { it.id })
    }

    @Test fun notesToggles() {
        val on = ItemFilters.toggleNotes(ItemFilter())
        assertEquals(ItemType.note, on.type)
        assertNull(ItemFilters.toggleNotes(on).type)
        assertEquals(ItemType.note, ItemFilters.toggleNotes(ItemFilter(type = ItemType.idea)).type)
    }

    @Test fun countsPerStatus() {
        assertEquals(4, ItemFilters.count(all, ItemStatus.open))
        assertEquals(1, ItemFilters.count(all, ItemStatus.done))
        assertEquals("Dropped", ItemFilters.statusLabel(ItemStatus.dropped))
    }
}

class IdeaLogicTest {
    @Test fun openIdeasNewestFirst() {
        val l = listOf(it("1", type = ItemType.idea), it("2"), it("3", type = ItemType.idea, status = ItemStatus.dropped), it("4", type = ItemType.idea))
        assertEquals(listOf("4", "1"), IdeaLogic.ideas(l).map { it.id })
    }

    @Test fun ageInTheUsersZone() {
        // 23:30 UTC on 29 Nov is already 30 Nov in Kolkata.
        assertEquals("today", IdeaLogic.age("2026-11-29T23:30:00Z", "2026-11-30", "Asia/Kolkata"))
        assertEquals("yesterday", IdeaLogic.age("2026-11-29T23:30:00Z", "2026-11-30", "UTC"))
        assertEquals("5 days ago", IdeaLogic.age("2026-11-25T12:00:00Z", "2026-11-30", "UTC"))
        assertEquals("3 weeks ago", IdeaLogic.age("2026-11-09T12:00:00Z", "2026-11-30", "UTC"))
        assertEquals("3 months ago", IdeaLogic.age("2026-09-01T12:00:00Z", "2026-11-30", "UTC"))
    }
}

class InboxLogicTest {
    private fun cap(id: String, at: String, status: CaptureStatus = CaptureStatus.enriched) =
        Capture(id = id, text = "c$id", source = CaptureSource.text, status = status, capturedAt = at)

    @Test fun capturesNewestFirstGroupedByUserDay() {
        val caps = listOf(
            cap("a", "2026-11-28T10:00:00Z"),
            cap("b", "2026-11-29T20:00:00Z"), // 30 Nov in Kolkata
            cap("c", "2026-11-30T05:00:00Z"),
        )
        val g = InboxLogic.groups(caps, "Asia/Kolkata")
        assertEquals(listOf("2026-11-30", "2026-11-28"), g.map { it.first })
        assertEquals(listOf("c", "b"), g[0].second.map { it.id })
    }

    @Test fun headings() {
        assertEquals("Today", InboxLogic.dayHeading("2026-11-30", "2026-11-30"))
        assertEquals("Yesterday", InboxLogic.dayHeading("2026-11-29", "2026-11-30"))
        assertEquals("Sat 28 Nov", InboxLogic.dayHeading("2026-11-28", "2026-11-30"))
    }

    @Test fun suggestionsAreUnconfirmedWithBothEnds() {
        fun e(id: String, from: String, to: String, confirmed: Boolean = false) =
            Edge(id = id, from = from, to = to, kind = EdgeKind.blocks, confidence = 0.9, suggestedBy = EdgeSuggestedBy.entries.first(), confirmed = confirmed)
        val edges = listOf(e("1", "A", "B"), e("2", "A", "B", confirmed = true), e("3", "A", "Z"))
        assertEquals(listOf("1"), InboxLogic.suggestions(edges, setOf("A", "B")).map { it.id })
        assertEquals("must finish before", InboxLogic.edgePhrase(EdgeKind.blocks))
        assertEquals("relates to", InboxLogic.edgePhrase(EdgeKind.serves))
    }

    @Test fun outboxWords() {
        val pending = Entry(id = "x", payload = "p", nextAttemptAt = 0)
        assertEquals("Saved on this device, sending…", InboxLogic.outboxText(pending))
        val refused = pending.copy(state = EntryState.Rejected, lastError = "bad", lastCode = "empty_body")
        assertEquals("Refused: Write something first.", InboxLogic.outboxText(refused))
        assertEquals("Refused: bad", InboxLogic.outboxText(refused.copy(lastCode = "nope")))
    }

    @Test fun statusInPlainWords() {
        assertEquals("Organised", InboxLogic.statusText(CaptureStatus.enriched))
        assertEquals(InboxLogic.statusText(CaptureStatus.raw), InboxLogic.statusText(CaptureStatus.enriching))
    }
}

class JournalWindowsTest {
    @Test fun windowsPageBackFromYesterdayWithinTheServerLimit() {
        assertEquals("2026-09-01" to "2026-11-29", JournalWindows.window("2026-11-30", 0))
        assertEquals("2026-06-03" to "2026-08-31", JournalWindows.window("2026-11-30", 1))
        val (from, through) = JournalWindows.window("2026-11-30", 3)
        assert(com.corelearnly.brain.domain.Days.between(from, through) + 1 <= 92)
    }
}
