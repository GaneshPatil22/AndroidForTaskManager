package com.corelearnly.brain.feature.week

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Periods
import com.corelearnly.brain.domain.Weeks
import com.corelearnly.brain.feature.calendar.CalendarNav
import com.corelearnly.brain.feature.calendar.DayData
import com.corelearnly.brain.feature.calendar.DayDetailSheet
import com.corelearnly.brain.feature.calendar.Planned
import com.corelearnly.brain.feature.calendar.dated
import com.corelearnly.brain.feature.calendar.habitCount
import com.corelearnly.brain.feature.calendar.habits
import com.corelearnly.brain.feature.calendar.plannedAnyDay
import com.corelearnly.brain.feature.calendar.plannedFor
import com.corelearnly.brain.feature.calendar.plannedOn
import com.corelearnly.brain.feature.calendar.rangeLabel
import com.corelearnly.brain.feature.calendar.rememberDays
import com.corelearnly.brain.feature.commitments.OccurrenceRow
import com.corelearnly.brain.feature.today.AgeBadge
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.PageTitle
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain
import com.corelearnly.brain.ui.theme.SectionLabel

/**
 * Monday to Sunday (website WeekPage). Dated commitments are named; daily
 * habits are one line per day, because seven habits times seven days is a
 * wall, not a plan. A past day left undone is not marked as failed: the
 * review is where patterns show. Planned tasks sit under the day you
 * picked, or in "Any day" when you picked only the week.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(offset: Int) {
    val ui = LocalUi.current
    val today = clock().today
    var cur by rememberSaveable(offset) { mutableIntStateOf(offset) }
    var open by rememberSaveable { mutableStateOf<DayKey?>(null) }
    val range = Periods.weekRange(Days.addDays(today, cur * 7))
    val week = Weeks.of(range.from)
    val current = Weeks.of(today)
    val days = rememberDays(range.from, range.through)
    val plan = ui.repo.plan.collect().data
    val items = ui.repo.items.collect().data.orEmpty()
    val planned = plannedFor(week, current, plan?.week?.week, plan?.week?.tasks, items)
    val anyDay = plannedAnyDay(planned, range.from, range.through)

    PullToRefreshBox(isRefreshing = days.loading && days.data != null, onRefresh = days.refetch, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                PageTitle(rangeLabel(range.from, range.through), modifier = Modifier.padding(bottom = 0.dp)) {
                    CalendarNav(cur, "week") { cur = it }
                }
            }
            item { PlannedBand(week, current, today, planned, anyDay) }
            val data = days.data
            when {
                data == null && days.error != null -> item { QueryProblem(days.error, "the week", days.refetch) }
                data == null -> item { Skeleton(5) }
                else -> items(data, key = { it.day }) { d ->
                    WeekDay(d, today, plannedOn(planned, d.day), items) { open = d.day }
                }
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
    days.data?.firstOrNull { it.day == open }?.let { d -> DayDetailSheet(d, today) { open = null } }
}

/** "Planned this week": yours, teal, not ranked. Quick add with a day picker. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannedBand(week: String, current: String, today: DayKey, planned: List<Planned>, anyDay: List<Planned>) {
    BrainCard(accent = Brain.c.sched) {
        SectionHead(
            when {
                week == current -> "Planned this week"
                week > current -> "Planned for the week"
                else -> "Planned that week"
            },
            color = Brain.c.schedInk,
            sub = if (planned.isNotEmpty()) "${planned.size} task${if (planned.size == 1) "" else "s"}, by you, not ranked" else "Nothing planned yet.",
        )
        if (week >= current) {
            Spacer(Modifier.height(10.dp))
            QuickAdd(week, today, days = true, placeholder = if (week == current) "Add to this week" else "Add to the week")
        }
        if (anyDay.isNotEmpty()) {
            Text("Any day", fontWeight = FontWeight.Bold, color = Brain.c.muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                anyDay.forEach { PlannedLine(it) }
            }
        }
    }
}

/** One planned task: tap to open it. Its age is the server's, when it has one. */
@Composable
private fun PlannedLine(p: Planned, modifier: Modifier = Modifier) {
    val ui = LocalUi.current
    val c = Brain.c
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(c.schedSoft).clickable { ui.openItem(p.item.id) }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.DateRange, null, Modifier.size(14.dp), tint = c.schedInk)
        Spacer(Modifier.width(6.dp))
        Text(p.item.title, fontSize = 14.sp, color = c.schedInk, modifier = Modifier.weight(1f, fill = false))
        p.weeksOld?.takeIf { it > 0 }?.let { Spacer(Modifier.width(6.dp)); AgeBadge(it) }
    }
}

@Composable
private fun WeekDay(d: DayData, today: DayKey, planned: List<Planned>, items: List<Item>, onOpen: () -> Unit) {
    val c = Brain.c
    val isToday = d.day == today
    val past = d.day < today
    val big = d.bigTask?.let { b -> items.firstOrNull { it.id == b.itemId } }
    val dated = dated(d)
    val hasHabits = habits(d).isNotEmpty()
    BrainCard(
        container = if (past) c.bg else c.surface,
        border = if (isToday) c.ink else c.line,
        padding = 14.dp,
    ) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpen).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Days.D3[Days.weekday(d.day)].uppercase(), style = SectionLabel, color = c.muted)
            Spacer(Modifier.width(8.dp))
            Text("${Days.dayOfMonth(d.day)}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (past) c.muted else c.ink)
            if (isToday) { Spacer(Modifier.width(8.dp)); Pill("Today", ChipTone.Sched) }
            if (d.journal != null) { Spacer(Modifier.width(8.dp)); Icon(Icons.Outlined.EditNote, "Journal written", Modifier.size(16.dp), tint = c.faint) }
            Spacer(Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open ${Days.long(d.day)}", tint = c.muted)
        }
        val empty = big == null && planned.isEmpty() && dated.isEmpty() && !hasHabits && d.due.isEmpty()
        if (empty) Sub("Nothing on this day.", Modifier.padding(top = 4.dp))
        if (big != null) {
            Column(Modifier.padding(top = 8.dp).fillMaxWidth().clickable(onClick = onOpen)) {
                Text("BIG TASK", style = SectionLabel.copy(fontSize = 11.sp), color = c.muted)
                Text(big.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = c.ink)
            }
        }
        if (planned.isNotEmpty()) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                planned.forEach { PlannedLine(it, Modifier.fillMaxWidth()) }
            }
        }
        if (dated.isNotEmpty()) {
            Column(Modifier.padding(top = 4.dp)) {
                dated.forEach { o -> OccurrenceRow(o, today, compact = true) }
            }
        }
        if (hasHabits) HabitLine(d, today, onOpen)
        if (d.due.isNotEmpty()) {
            Text(
                "${d.due.size} due: ${d.due.joinToString(", ") { it.title }}",
                style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clickable(onClick = onOpen),
            )
        }
    }
}

/** "N of M daily", with a teal bar. Tapping opens the day, where each habit is listed. */
@Composable
private fun HabitLine(d: DayData, today: DayKey, onOpen: () -> Unit) {
    val c = Brain.c
    val h = habitCount(d)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onOpen).padding(vertical = 4.dp)) {
        Box(Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { if (h.due > 0) h.done.toFloat() / h.due else 0f },
                modifier = Modifier.fillMaxWidth().height(5.dp),
                color = c.sched, trackColor = c.schedSoft, strokeCap = StrokeCap.Round,
                gapSize = 0.dp, drawStopIndicator = {},
            )
        }
        Sub(if (d.day <= today) "${h.done} of ${h.due} daily" else "${h.due} daily", Modifier.padding(top = 4.dp))
    }
}
