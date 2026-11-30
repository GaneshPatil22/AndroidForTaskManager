package com.corelearnly.brain.feature.inbox

import com.corelearnly.brain.api.models.Capture
import com.corelearnly.brain.api.models.CaptureStatus
import com.corelearnly.brain.api.models.Edge
import com.corelearnly.brain.api.models.EdgeKind
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.outbox.Entry
import com.corelearnly.brain.outbox.EntryState
import kotlin.math.abs

/** The website's InboxPage, as plain functions. */
object InboxLogic {
    /** Captures newest first (the server sends oldest first), grouped by the day they were captured in the user's zone. */
    fun groups(captures: List<Capture>, tz: String): List<Pair<DayKey, List<Capture>>> {
        val out = LinkedHashMap<DayKey, MutableList<Capture>>()
        for (c in captures.asReversed()) {
            val k = Days.parseInstant(c.capturedAt)?.let { Days.dayKey(it, tz) } ?: c.capturedAt.take(10)
            out.getOrPut(k) { mutableListOf() } += c
        }
        return out.map { (k, v) -> k to v.toList() }
    }

    /** "Today", "Yesterday", else "Tue 24 Nov". */
    fun dayHeading(day: DayKey, today: DayKey): String =
        if (abs(Days.between(day, today)) <= 1) Days.relative(day, today) else Days.short(day)

    /** The item each capture became, by `captureId`. */
    fun byCapture(items: List<Item>): Map<String, Item> =
        items.mapNotNull { i -> i.captureId?.let { it to i } }.toMap()

    fun pending(c: Capture) = c.status == CaptureStatus.raw || c.status == CaptureStatus.enriching

    /** A capture's status in plain words, when it has not (yet) become an item. */
    fun statusText(s: CaptureStatus): String = when (s) {
        CaptureStatus.raw, CaptureStatus.enriching -> "Brain is organising this…"
        CaptureStatus.failed -> "Brain couldn’t organise this yet. It will try again; the capture is safe."
        CaptureStatus.enriched -> "Organised"
    }

    /** Brain's suggested links: unconfirmed edges whose both ends are items we have. */
    fun suggestions(edges: List<Edge>, itemIds: Set<String>): List<Edge> =
        edges.filter { !it.confirmed && it.from in itemIds && it.to in itemIds }

    fun edgePhrase(k: EdgeKind): String = when (k) {
        EdgeKind.blocks -> "must finish before"
        EdgeKind.duplicate -> "is the same as"
        else -> "relates to"
    }

    /** A capture still on this device: sending, or refused with the server's reason. */
    fun <P> outboxText(e: Entry<P>): String = when (e.state) {
        EntryState.Rejected -> "Refused: " + (e.lastCode?.let(Errors::forCode) ?: e.lastError ?: "invalid")
        EntryState.Pending -> if (e.attempts > 0) "Saved on this device · waiting for Brain · tried ${e.attempts}×" else "Saved on this device, sending…"
    }
}
