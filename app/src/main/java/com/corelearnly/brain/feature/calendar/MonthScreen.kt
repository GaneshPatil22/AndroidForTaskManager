package com.corelearnly.brain.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Periods
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.PageTitle
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

/**
 * The month, Monday first. Only dated commitments appear in the grid (as
 * small teal bars); daily habits would fill every square with the same
 * things. A dot marks a confirmed big task. Tap a day for its detail.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthScreen() {
    val today = clock().today
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf<DayKey?>(null) }
    val month = Periods.shift(Periods.monthOf(today), offset)
    val range = Periods.bounds(month)
    val days = rememberDays(range.from, range.through)

    PullToRefreshBox(isRefreshing = days.loading && days.data != null, onRefresh = days.refetch, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            item {
                PageTitle(Periods.label(month), "What’s on each day.") { CalendarNav(offset, "month") { offset = it } }
            }
            val data = days.data
            when {
                data == null && days.error != null -> item { QueryProblem(days.error, "the month", days.refetch) }
                data == null -> item { Skeleton(5) }
                else -> {
                    item { MonthGrid(data, today) { open = it } }
                    item { Legend() }
                }
            }
            item { Spacer(Modifier.height(96.dp)) }
        }
    }
    days.data?.firstOrNull { it.day == open }?.let { d -> DayDetailSheet(d, today) { open = null } }
}

@Composable
private fun MonthGrid(data: List<DayData>, today: DayKey, onOpen: (DayKey) -> Unit) {
    val cells: List<DayData?> = List(leadingBlanks(data.first().day)) { null } + data
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (w in listOf(1, 2, 3, 4, 5, 6, 0)) {
                Text(
                    Days.D3[w].uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
                    color = Brain.c.muted, modifier = Modifier.weight(1f).padding(start = 4.dp, bottom = 2.dp),
                )
            }
        }
        for (week in cells.chunked(7)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (i in 0 until 7) {
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f)) {
                        if (d != null) MonthCell(d, today) { onOpen(d.day) } else Spacer(Modifier.heightIn(min = 68.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthCell(d: DayData, today: DayKey, onClick: () -> Unit) {
    val c = Brain.c
    val isToday = d.day == today
    val past = d.day < today
    val shown = monthDated(d)
    val shape = RoundedCornerShape(8.dp)
    val label = buildString {
        append(Days.long(d.day))
        if (shown.isNotEmpty()) append(", ${shown.size} commitment${if (shown.size == 1) "" else "s"}")
        if (d.bigTask != null) append(", big task set")
        if (d.due.isNotEmpty()) append(", ${d.due.size} due")
    }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(shape)
            .background(if (past) c.bg else c.surface)
            .border(if (isToday) 2.dp else 1.dp, if (isToday) c.ink else c.line, shape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${Days.dayOfMonth(d.day)}", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = if (past) c.muted else c.ink,
            )
            Spacer(Modifier.weight(1f))
            if (d.bigTask != null) Box(Modifier.size(6.dp).clip(CircleShape).background(c.rank))
            if (d.journal != null) Icon(Icons.Outlined.EditNote, null, Modifier.size(12.dp), tint = c.faint)
        }
        for (o in shown.take(3)) {
            val pay = o.commitment.kind == CommitmentKind.payment
            Box(
                Modifier.fillMaxWidth().height(if (pay) 6.dp else 5.dp)
                    .alpha(if (o.state == OccurrenceState.done) 0.4f else 1f)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (pay) c.sched else c.sched.copy(alpha = 0.45f)),
            )
        }
        if (shown.size > 3) Text("+${shown.size - 3}", fontSize = 10.sp, color = c.muted)
        if (d.due.isNotEmpty()) Text("${d.due.size} due", fontSize = 10.sp, color = c.muted, maxLines = 1)
    }
}

@Composable
private fun Legend() {
    val c = Brain.c
    Row(Modifier.padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(c.rank))
        Spacer(Modifier.width(6.dp)); Sub("Big task")
        Spacer(Modifier.width(14.dp))
        Box(Modifier.width(16.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.sched.copy(alpha = 0.45f)))
        Spacer(Modifier.width(6.dp)); Sub("Commitment")
        Spacer(Modifier.width(14.dp))
        Box(Modifier.width(16.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.sched))
        Spacer(Modifier.width(6.dp)); Sub("Payment")
    }
}
