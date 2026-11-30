package com.corelearnly.brain.feature.review

import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Periods

/**
 * Which days a review looks at (website ReviewPage.tsx). A week, a month or
 * a quarter: every one fits the server's 92-day limit. Calendar arithmetic
 * only; every count comes from `GET /review`.
 */
object ReviewRange {
    enum class Scope(val label: String, val unit: String) { Week("Week", "week"), Month("Month", "month"), Quarter("Quarter", "quarter") }

    /** Early in a month (not on a Sunday), the monthly review looks back at the month just ended. */
    fun initialScope(today: DayKey): Scope =
        if (Days.weekday(today) != 0 && Days.dayOfMonth(today) <= 7) Scope.Month else Scope.Week

    fun initialOffset(scope: Scope, today: DayKey): Int =
        if (scope == Scope.Month && Days.dayOfMonth(today) <= 7) -1 else 0

    fun range(scope: Scope, today: DayKey, offset: Int): Periods.Range = when (scope) {
        Scope.Week -> Periods.weekRange(Days.addDays(today, offset * 7))
        Scope.Month -> Periods.bounds(Periods.shift(Periods.monthOf(today), offset))
        Scope.Quarter -> Periods.bounds(Periods.shift(Periods.quarterOf(today), offset))
    }

    fun title(scope: Scope, r: Periods.Range): String = when (scope) {
        Scope.Week -> "Week of ${Days.dayMonth(r.from)}, Monday to Sunday"
        Scope.Month -> Periods.label(Periods.monthOf(r.from))
        Scope.Quarter -> Periods.label(Periods.quarterOf(r.from))
    }

    /** Days of the range up to today, for "of N days" under the journal count. */
    fun daysElapsed(r: Periods.Range, today: DayKey): Int {
        val end = if (r.through < today) r.through else today
        return if (end < r.from) 0 else Days.between(r.from, end) + 1
    }
}
