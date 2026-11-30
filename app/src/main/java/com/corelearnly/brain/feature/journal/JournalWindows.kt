package com.corelearnly.brain.feature.journal

import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days

/**
 * The website's JournalPage pages back through earlier entries 90 days at a
 * time (the server reads at most 92), starting yesterday.
 */
object JournalWindows {
    const val WINDOW = 90

    /** The i-th window back (0 = the one ending yesterday), as from..through. */
    fun window(today: DayKey, i: Int): Pair<DayKey, DayKey> {
        val through = Days.addDays(today, -1 - i * WINDOW)
        return Days.addDays(through, -(WINDOW - 1)) to through
    }

    /** "Tue 24 Nov" and its year, as the entry's day heading. */
    fun heading(day: DayKey): Pair<String, String> = Days.short(day) to day.take(4)
}
