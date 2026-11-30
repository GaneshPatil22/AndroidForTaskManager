package com.corelearnly.brain.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock

/** The days of a range, or why they couldn't load. */
class DaysState(val data: List<DayData>?, val error: Throwable?, val loading: Boolean, val refetch: () -> Unit)

/**
 * Reads a range (at most 92 days: a week or a month here) and groups it by
 * day. Waits for occurrences and commitments; the rest fill in as they come.
 */
@Composable
fun rememberDays(from: DayKey, through: DayKey): DaysState {
    val ui = LocalUi.current
    val repo = ui.repo
    val tz = clock().tz
    val occQ = remember(from, through) { repo.occurrences(from, through) }
    val plansQ = remember(from, through) { repo.dailyPlans(from, through) }
    val journalQ = remember(from, through) { repo.journal(from, through) }
    val occ = occQ.collect()
    val commitments = repo.commitments.collect()
    val plans = plansQ.collect()
    val journal = journalQ.collect()
    val items = repo.items.collect()
    val data = remember(from, through, tz, occ.data, commitments.data, plans.data, journal.data, items.data) {
        val o = occ.data
        val c = commitments.data
        if (o == null || c == null) null
        else groupDays(from, through, o, c, plans.data.orEmpty(), journal.data.orEmpty(), items.data.orEmpty(), tz)
    }
    return DaysState(
        data = data,
        error = occ.error ?: commitments.error,
        loading = occ.loading || commitments.loading || plans.loading || journal.loading,
        refetch = {
            occQ.refetch(); plansQ.refetch(); journalQ.refetch()
            repo.commitments.refetch(); repo.items.refetch(); repo.plan.refetch()
        },
    )
}

/** Previous · This week/month · Next. */
@Composable
fun CalendarNav(offset: Int, unit: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        IconButton(onClick = { onChange(offset - 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous $unit") }
        OutlinedButton(enabled = offset != 0, onClick = { onChange(0) }) { Text("This $unit") }
        IconButton(onClick = { onChange(offset + 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next $unit") }
    }
}
