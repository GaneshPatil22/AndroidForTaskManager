package com.corelearnly.brain.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Time in the user's timezone (from /v1/me), never the phone's and never UTC.
 * A day is a key "YYYY-MM-DD" in that zone. A port of the website's
 * domain/time.ts.
 */
typealias DayKey = String

object Days {
    val NAMES = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val D3 = NAMES.map { it.take(3) }
    val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val M3 = MONTHS.map { it.take(3) }

    fun zone(tz: String): ZoneId = runCatching { ZoneId.of(tz) }.getOrDefault(ZoneId.systemDefault())

    fun dayKey(at: Instant, tz: String): DayKey = at.atZone(zone(tz)).toLocalDate().toString()
    fun today(tz: String, now: Instant = Instant.now()): DayKey = dayKey(now, tz)

    fun parse(k: DayKey): LocalDate = LocalDate.parse(k)
    fun addDays(k: DayKey, n: Int): DayKey = parse(k).plusDays(n.toLong()).toString()
    /** Whole calendar days from a to b (b later is positive). */
    fun between(a: DayKey, b: DayKey): Int = ChronoUnit.DAYS.between(parse(a), parse(b)).toInt()

    /** 0 = Sunday … 6 = Saturday. */
    fun weekday(k: DayKey): Int = parse(k).dayOfWeek.value % 7
    fun dayOfMonth(k: DayKey): Int = parse(k).dayOfMonth
    fun monday(k: DayKey): DayKey = addDays(k, -((weekday(k) + 6) % 7))

    /** "Tuesday, 24 November". */
    fun long(k: DayKey): String = "${NAMES[weekday(k)]}, ${dayOfMonth(k)} ${MONTHS[parse(k).monthValue - 1]}"
    /** "Tue 24 Nov". */
    fun short(k: DayKey): String = "${D3[weekday(k)]} ${dayOfMonth(k)} ${M3[parse(k).monthValue - 1]}"
    /** "24 Nov". */
    fun dayMonth(k: DayKey): String = "${dayOfMonth(k)} ${M3[parse(k).monthValue - 1]}"

    fun relative(k: DayKey, today: DayKey): String {
        val n = between(today, k)
        return when {
            n == 0 -> "Today"
            n == 1 -> "Tomorrow"
            n == -1 -> "Yesterday"
            n > 0 -> "In $n days"
            else -> "${-n} days ago"
        }
    }

    data class Due(val text: String, val urgent: Boolean)

    /** "due today", "overdue by 2 days", "due tomorrow", "due in 5 days", "due Tue 8 Dec". */
    fun dueLabel(dueIso: String, now: Instant, tz: String): Due? {
        val due = parseInstant(dueIso) ?: return null
        val dk = dayKey(due, tz)
        val n = between(dayKey(now, tz), dk)
        return when {
            n < 0 -> Due("overdue by ${-n} day${if (n == -1) "" else "s"}", true)
            n == 0 -> Due("due today", true)
            n == 1 -> Due("due tomorrow", true)
            n <= 14 -> Due("due in $n days", false)
            else -> Due("due ${short(dk)}", false)
        }
    }

    fun parseInstant(iso: String): Instant? = runCatching { Instant.parse(iso) }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(iso).toInstant() }.getOrNull()

    /** The instant at which the wall clock in `tz` reads that day and time. */
    fun instantAt(day: DayKey, hour: Int, minute: Int, tz: String): Instant =
        parse(day).atTime(hour, minute).atZone(zone(tz)).toInstant()

    fun isValidZone(tz: String): Boolean = runCatching { ZoneId.of(tz) }.isSuccess

    fun ordinal(n: Int): String {
        val v = n % 100
        val s = if (v in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$s"
    }

    fun fmtMinutes(m: Int): String {
        if (m < 60) return "$m min"
        val h = m / 60
        val r = m % 60
        return if (r != 0) "$h h $r min" else "$h h"
    }
}
