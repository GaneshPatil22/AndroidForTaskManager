package com.corelearnly.brain.domain

import java.time.YearMonth

/**
 * Goal periods: a month (`2026-11`) or a quarter (`2026-Q4`). Calendar
 * arithmetic only, to group and label goals and pick review ranges.
 */
object Periods {
    enum class Horizon { Month, Quarter }
    data class Parsed(val year: Int, val horizon: Horizon, val index: Int)
    data class Range(val from: DayKey, val through: DayKey)

    private val RE = Regex("^(\\d{4})-(?:(0[1-9]|1[0-2])|Q([1-4]))$")

    fun parse(p: String): Parsed? {
        val m = RE.matchEntire(p) ?: return null
        val y = m.groupValues[1].toInt()
        return if (m.groupValues[2].isNotEmpty()) Parsed(y, Horizon.Month, m.groupValues[2].toInt())
        else Parsed(y, Horizon.Quarter, m.groupValues[3].toInt())
    }

    fun monthOf(day: DayKey): String = day.take(7)
    fun quarterOf(day: DayKey): String = "${day.take(4)}-Q${(day.substring(5, 7).toInt() - 1) / 3 + 1}"
    fun quarterOfMonth(month: String): String = quarterOf("$month-01")

    fun bounds(p: String): Range {
        val x = parse(p) ?: error("not a period: $p")
        val first = if (x.horizon == Horizon.Month) x.index else (x.index - 1) * 3 + 1
        val months = if (x.horizon == Horizon.Month) 1 else 3
        val start = YearMonth.of(x.year, first)
        val end = start.plusMonths((months - 1).toLong()).atEndOfMonth()
        return Range(start.atDay(1).toString(), end.toString())
    }

    /** "November 2026", "Q4 2026": the server's `periodText` wording. */
    fun label(p: String): String {
        val x = parse(p) ?: return p
        return if (x.horizon == Horizon.Month) "${Days.MONTHS[x.index - 1]} ${x.year}" else "Q${x.index} ${x.year}"
    }

    fun monthsIn(p: String): List<String> {
        val x = parse(p) ?: return emptyList()
        if (x.horizon == Horizon.Month) return listOf(p)
        val first = (x.index - 1) * 3 + 1
        return (0..2).map { "%d-%02d".format(x.year, first + it) }
    }

    fun shift(p: String, n: Int): String {
        val x = parse(p) ?: return p
        return if (x.horizon == Horizon.Month) {
            val t = x.year * 12 + (x.index - 1) + n
            "%d-%02d".format(Math.floorDiv(t, 12), Math.floorMod(t, 12) + 1)
        } else {
            val t = x.year * 4 + (x.index - 1) + n
            "${Math.floorDiv(t, 4)}-Q${Math.floorMod(t, 4) + 1}"
        }
    }

    /** Monday-to-Sunday week containing `day`. */
    fun weekRange(day: DayKey): Range {
        val from = Days.monday(day)
        return Range(from, Days.addDays(from, 6))
    }

    fun contains(p: String, day: DayKey): Boolean = bounds(p).let { day >= it.from && day <= it.through }
}
