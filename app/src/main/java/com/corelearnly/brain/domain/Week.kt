package com.corelearnly.brain.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/**
 * ISO weeks ("2026-W49"), Monday to Sunday, numbered in the ISO
 * week-numbering year: 1 January 2027 is in 2026-W53. The client only uses
 * these to say which week it means; week-task ages come from the server.
 */
typealias WeekKey = String

object Weeks {
    private val RE = Regex("^(\\d{4})-W(\\d{2})$")

    fun of(day: DayKey): WeekKey {
        val d = LocalDate.parse(day)
        return "%04d-W%02d".format(d.get(IsoFields.WEEK_BASED_YEAR), d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
    }

    /** Monday of the week, or null for text that isn't a real ISO week. */
    fun start(week: WeekKey): DayKey? {
        val m = RE.matchEntire(week) ?: return null
        val year = m.groupValues[1].toInt()
        val w = m.groupValues[2].toInt()
        if (w !in 1..53) return null
        val monday1 = LocalDate.of(year, 1, 4).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val start = monday1.plusWeeks((w - 1).toLong()).toString()
        return if (of(start) == week) start else null
    }

    fun end(week: WeekKey): DayKey? = start(week)?.let { Days.addDays(it, 6) }
    fun add(week: WeekKey, n: Int): WeekKey = of(Days.addDays(start(week)!!, n * 7))
    fun days(week: WeekKey): List<DayKey> = start(week)!!.let { s -> (0..6).map { Days.addDays(s, it) } }
    fun contains(week: WeekKey, day: DayKey): Boolean = of(day) == week
}
