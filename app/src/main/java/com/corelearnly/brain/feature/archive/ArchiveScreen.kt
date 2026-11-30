package com.corelearnly.brain.feature.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.Archive
import com.corelearnly.brain.api.models.MissedOccurrence
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.WeekTask
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.feature.commitments.kindIcon
import com.corelearnly.brain.feature.items.ItemRow
import com.corelearnly.brain.feature.items.thisWeek
import com.corelearnly.brain.feature.today.AgeBadge
import com.corelearnly.brain.outbox.Planning
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.Ui
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.PageTitle
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

/**
 * What fell out of the plan without being resolved. Both lists are the
 * server's, derived and never stored: week tasks three or more weeks old,
 * and payments or rituals unresolved for more than 15 days. Nothing is
 * deleted here. Bringing something back reuses what exists: a week task is
 * planned into this week again (its age starts over), a missed occurrence
 * is moved to today.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen() {
    val ui = LocalUi.current
    val s = ui.repo.archive.collect()
    val (week, today) = thisWeek()
    val data = s.data
    PullToRefreshBox(isRefreshing = s.loading && data != null, onRefresh = { ui.repo.archive.refetch() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item { PageTitle("Archive", "What slipped past without being done. Nothing here is deleted; bring back what still matters.") }
            when {
                data == null && s.error != null -> item { QueryProblem(s.error, "the archive") { ui.repo.archive.refetch() } }
                data == null -> item { Skeleton(4) }
                else -> archive(ui, data, week, today)
            }
            item { Spacer(Modifier.padding(48.dp)) }
        }
    }
}

private fun LazyListScope.archive(ui: Ui, a: Archive, week: String, today: DayKey) {
    item {
        Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
            SectionHead("Missed payments and rituals") { Sub("${a.counts.missed}") }
            Sub("Unresolved for more than 15 days, looking back a year. Bring one back to today, or let it go.", Modifier.padding(top = 2.dp))
            if (a.missed.isEmpty()) EmptyText("Nothing missed.")
        }
    }
    items(a.missed, key = { "${it.commitment.id}|${it.day}" }) { m -> Column { MissedRow(m) { st -> occ(ui, m, st, today) }; HDivider() } }

    item {
        Column(Modifier.padding(top = 20.dp, bottom = 4.dp)) {
            SectionHead("Old week tasks") { Sub("${a.counts.weekTasks}") }
            Sub("Planned three or more weeks ago and still open. Bringing one back plans it for this week.", Modifier.padding(top = 2.dp))
            if (a.weekTasks.isEmpty()) EmptyText("No old week tasks.")
        }
    }
    items(a.weekTasks, key = { "task:${it.item.id}" }) { t ->
        Column {
            ItemRow(
                t.item,
                after = { AgeBadge(t.weeksOld) },
                actions = { Button(onClick = { bringTask(ui, t, week) }) { Text("Bring back") } },
            )
            HDivider()
        }
    }
}

/** Both PUT the missed day itself: moved to today, or skipped. */
private fun occ(ui: Ui, m: MissedOccurrence, state: OccurrenceState, today: DayKey) =
    ui.act("Couldn’t save that.", ok = if (state == OccurrenceState.moved) "Moved to today." else "Let go. The ${Days.short(m.day)} one won’t come back.") {
        ui.repo.setOccurrence(m.commitment.id, m.day, state, movedTo = if (state == OccurrenceState.moved) today else null)
    }

private fun bringTask(ui: Ui, t: WeekTask, week: String) =
    ui.act("Couldn’t save that on this device.", ok = "Back in this week. Its age starts over.") {
        ui.repo.planItem(t.item.id, t.item.title, Planning(plannedWeek = week))
        ui.app.queued()
    }

@Composable
private fun MissedRow(m: MissedOccurrence, onSet: (OccurrenceState) -> Unit) {
    val c = Brain.c
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(kindIcon(m.commitment.kind), null, Modifier.size(18.dp).padding(top = 2.dp), tint = c.schedInk)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(m.commitment.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                m.commitment.note?.takeIf { it.isNotBlank() }?.let { Sub(it) }
                Text("${m.daysLate} days late (due ${Days.short(m.day)})", style = MaterialTheme.typography.bodySmall, color = c.danger, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            OutlinedButton(onClick = { onSet(OccurrenceState.skipped) }) { Text("Let it go") }
            Button(onClick = { onSet(OccurrenceState.moved) }) { Text("Bring back") }
        }
    }
}
