package com.corelearnly.brain.notify

import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.Occurrence
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.data.ReminderPrefs
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * Local reminders for commitments and dated payments (website
 * pwa/reminders.ts). Brain has no push server, so reminders come from this
 * device. Nothing here decides what is on a day: that comes from
 * /v1/occurrences, already expanded from the rules by the server.
 */
@Serializable
data class Reminder(
    /** Unique per reminder and day; also the notification's tag. */
    val id: String,
    /** The day it fires, in the user's timezone. */
    val day: DayKey,
    /** "HH:MM" in the user's timezone. */
    val at: String,
    val title: String,
    val body: String,
)

/** How many days ahead reminders are prepared, so they still fire if the app isn't opened. */
const val HORIZON_DAYS = 7

/**
 * Builds the reminders for `today` and the days after it. Pure. Order within
 * a day is the server's. Amounts in notes are shown as written, never added.
 */
fun buildReminders(today: DayKey, occurrences: List<Occurrence>, commitments: List<Commitment>, prefs: ReminderPrefs): List<Reminder> {
    val byId = commitments.associateBy { it.id }
    val onDay = linkedMapOf<DayKey, MutableList<Commitment>>()
    for (o in occurrences) {
        if (o.state == OccurrenceState.done || o.state == OccurrenceState.skipped) continue
        val place = o.movedTo ?: o.day
        if (o.state == OccurrenceState.moved && place == o.day) continue
        val c = byId[o.commitmentId] ?: continue
        onDay.getOrPut(place) { mutableListOf() } += c
    }
    fun label(c: Commitment) = if (!c.note.isNullOrEmpty()) "${c.title} (${c.note})" else c.title

    val out = mutableListOf<Reminder>()
    for (i in 0..HORIZON_DAYS) {
        val day = Days.addDays(today, i)
        val list = onDay[day].orEmpty()
        if (list.isNotEmpty()) {
            val dated = list.filter { it.rule.kind != Rule.Kind.daily }
            val daily = list.size - dated.size
            val parts = dated.map(::label) + if (daily > 0) listOf("$daily daily habit${if (daily == 1) "" else "s"}") else emptyList()
            val pays = dated.filter { it.kind == CommitmentKind.payment }
            out += Reminder(
                id = "morning:$day", day = day, at = prefs.morningAt,
                title = if (pays.isNotEmpty()) "Today: ${pays.joinToString(", ") { label(it) }}"
                else "Today: ${list.size} commitment${if (list.size == 1) "" else "s"}",
                body = parts.joinToString(" · "),
            )
        }
        if (prefs.paymentEve) {
            val tomorrow = Days.addDays(day, 1)
            val pays = onDay[tomorrow].orEmpty().filter { it.kind == CommitmentKind.payment }
            if (pays.isNotEmpty()) {
                out += Reminder(
                    id = "eve:$tomorrow", day = day, at = prefs.eveningAt,
                    title = "Tomorrow: ${pays.joinToString(", ") { label(it) }}",
                    body = "Due ${Days.long(tomorrow)}.",
                )
            }
        }
    }
    return out
}

/** When each reminder fires, and which are already due. Pure. */
object ReminderTiming {
    /** "HH:MM" → (hour, minute), or null when it isn't a time. */
    fun parseAt(at: String): Pair<Int, Int>? {
        val m = Regex("""^(\d{1,2}):(\d{2})$""").find(at.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        return if (h in 0..23 && min in 0..59) h to min else null
    }

    /** The instant the wall clock in `tz` reads the reminder's day and time. */
    fun instant(r: Reminder, tz: String): Instant? = parseAt(r.at)?.let { (h, m) -> Days.instantAt(r.day, h, m, tz) }

    data class Plan(
        /** Due now and not shown yet (today's, at or after their time). */
        val showNow: List<Reminder>,
        /** Still to come, with the epoch ms to fire at. */
        val arm: List<Pair<Reminder, Long>>,
    )

    /** Splits reminders into due-now and later. Past days and shown ones are dropped. */
    fun plan(reminders: List<Reminder>, tz: String, now: Instant, shown: Set<String>): Plan {
        val today = Days.today(tz, now)
        val showNow = mutableListOf<Reminder>()
        val arm = mutableListOf<Pair<Reminder, Long>>()
        for (r in reminders) {
            if (r.id in shown) continue
            val at = instant(r, tz) ?: continue
            when {
                at.isAfter(now) -> arm += r to at.toEpochMilli()
                r.day == today -> showNow += r
            }
        }
        return Plan(showNow, arm)
    }
}
