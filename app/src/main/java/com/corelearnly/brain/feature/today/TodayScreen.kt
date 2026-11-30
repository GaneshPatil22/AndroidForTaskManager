package com.corelearnly.brain.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.api.models.Plan
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.feature.commitments.OccurrenceRow
import com.corelearnly.brain.feature.commitments.OccurrenceView
import com.corelearnly.brain.feature.commitments.fromScheduled
import com.corelearnly.brain.feature.items.ItemRow
import com.corelearnly.brain.feature.journal.JournalEditor
import com.corelearnly.brain.feature.questions.TodayQuestion
import com.corelearnly.brain.feature.week.QuickAdd
import com.corelearnly.brain.domain.Weeks
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.Routes
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.ProposalTag
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.components.dashedBorder
import com.corelearnly.brain.ui.theme.Brain

/**
 * Today has two halves that must never read as one list: Committed (teal,
 * checkboxes, scheduled by you) and Ranked by Brain (indigo, numbered).
 * The big task is the hinge. "Today" is the plan's `day`, in the user's zone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen() {
    val ui = LocalUi.current
    val q = ui.repo.plan
    val s = q.collect()
    val plan = s.data
    PullToRefreshBox(isRefreshing = s.loading && plan != null, onRefresh = { q.refetch(); ui.repo.items.refetch(); ui.repo.questions.refetch() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            when {
                plan == null && s.error != null -> item { QueryProblem(s.error, "today’s plan") { q.refetch() } }
                plan == null -> item { Skeleton(5) }
                else -> todayContent(plan)
            }
            item { Spacer(Modifier.padding(48.dp)) }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.todayContent(plan: Plan) {
    val day = plan.day
    val all = plan.commitments.map { fromScheduled(it, day) }
    val views = all.filter { !it.carried }
    val carried = all.filter { it.carried }
    item { Header(plan, views, carried) }
    item { TodayQuestion(); Spacer(Modifier.padding(4.dp)) }
    item { BigTask(plan, day); Spacer(Modifier.padding(6.dp)) }
    item { Committed(plan, views, carried); Spacer(Modifier.padding(6.dp)) }
    item { WeekCard(plan); Spacer(Modifier.padding(10.dp)) }
    item { Candidates(plan, exclude = plan.bigTask?.itemId ?: plan.next?.item?.id); Spacer(Modifier.padding(10.dp)) }
    item { TodayJournal(day) }
}

@Composable
private fun Header(plan: Plan, views: List<OccurrenceView>, carried: List<OccurrenceView>) {
    var planning by rememberSaveable { mutableStateOf(false) }
    val doneN = views.count { it.state == OccurrenceState.done }
    val due = views.count { it.state != OccurrenceState.moved && it.state != OccurrenceState.skipped }
    val sub = buildString {
        if (views.isNotEmpty()) {
            append("$doneN of $due commitments done")
            if (plan.committedMinutes > 0) append(" · ${Days.fmtMinutes(plan.committedMinutes)} still committed")
        } else append("No commitments today.")
        if (carried.isNotEmpty()) append(" · ${carried.size} still owed from earlier")
    }
    Column(Modifier.padding(top = 4.dp, bottom = 12.dp)) {
        Text(Days.long(plan.day), style = MaterialTheme.typography.headlineMedium)
        Sub(sub, Modifier.padding(top = 2.dp))
        OutlinedButton(onClick = { planning = true }, modifier = Modifier.padding(top = 10.dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Plan tomorrow")
        }
    }
    if (planning) PlanTomorrow(plan) { planning = false }
}

@Composable
private fun Committed(plan: Plan, views: List<OccurrenceView>, carried: List<OccurrenceView>) {
    val ui = LocalUi.current
    val owed = views.count { it.state == null && it.place == plan.day }
    BrainCard(accent = Brain.c.sched) {
        SectionHead("Committed", dot = Brain.c.sched, color = Brain.c.schedInk, sub = "Scheduled by you, not ranked." + if (owed > 0) " $owed left." else "") {
            TextButton(onClick = { ui.navigate(Routes.COMMITMENTS) }) { Text("Edit") }
        }
        if (views.isEmpty()) EmptyText("Nothing scheduled. Habits, reviews and payments live in Commitments.")
        views.forEachIndexed { i, v -> if (i > 0) HDivider(); OccurrenceRow(v, plan.day) }
        if (carried.isNotEmpty()) {
            Text(
                "STILL OWED · FROM EARLIER DAYS", color = Brain.c.danger, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
            )
            carried.forEach { OccurrenceRow(it, plan.day) }
        }
    }
}

@Composable
private fun TodayJournal(day: DayKey) {
    val ui = LocalUi.current
    val q = remember(day) { ui.repo.journal(day, day) }
    val s = q.collect()
    SectionHead("Journal") { TextButton(onClick = { ui.navigate(Routes.JOURNAL) }) { Text("All entries") } }
    when {
        s.error != null && s.data == null -> QueryProblem(s.error, "the journal") { q.refetch() }
        s.data == null -> Skeleton(1)
        else -> JournalEditor(day, s.data!!.firstOrNull())
    }
}

/**
 * The evening ritual: see what tomorrow holds, add to it (planned for
 * tomorrow, never due), and pick its big task.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanTomorrow(plan: Plan, onClose: () -> Unit) {
    val ui = LocalUi.current
    val tomorrow = Days.addDays(plan.day, 1)
    val occQ = remember(tomorrow) { ui.repo.occurrences(tomorrow, tomorrow) }
    val dpQ = remember(tomorrow) { ui.repo.dailyPlans(tomorrow, tomorrow) }
    val occ = occQ.collect()
    val commitments = ui.repo.commitments.collect()
    val dp = dpQ.collect()
    val items = ui.repo.items.collect().data ?: emptyList()
    var choosing by remember { mutableStateOf(false) }
    val byId = commitments.data?.associateBy { it.id } ?: emptyMap()
    val views = (occ.data ?: emptyList()).filter { (it.movedTo ?: it.day) == tomorrow }.mapNotNull { o ->
        byId[o.commitmentId]?.let { OccurrenceView(it, o.day, tomorrow, o.state, o.movedTo) }
    }
    val minutes = views.filter { it.state == null }.sumOf { it.commitment.minutes }
    val confirmed = dp.data?.firstOrNull()
    val chosen = confirmed?.let { c -> items.firstOrNull { it.id == c.itemId } }
    val plannedTomorrow = items.filter { it.status == ItemStatus.open && it.plannedDay == tomorrow }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Brain.c.bg) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("Plan tomorrow", style = MaterialTheme.typography.titleLarge) }
            item {
                Text("${Days.long(tomorrow)}: already committed", fontWeight = FontWeight.Bold)
                when {
                    occ.error != null || commitments.error != null -> QueryProblem(occ.error ?: commitments.error, "tomorrow’s commitments")
                    occ.data == null -> Skeleton(2)
                    views.isEmpty() -> Sub("Nothing scheduled.")
                    else -> {
                        Sub("${views.size} commitments${if (minutes > 0) ", about ${Days.fmtMinutes(minutes)}" else ""}. Shown so you know how much room the day has; nothing here is subtracted for you.")
                        views.forEach { OccurrenceRow(it, plan.day, compact = true) }
                    }
                }
            }
            item {
                Text("Planned for tomorrow", fontWeight = FontWeight.Bold)
                Spacer(Modifier.padding(2.dp))
                QuickAdd(Weeks.of(tomorrow), plan.day, fixedDay = tomorrow, placeholder = "Update LinkedIn profile")
                Sub("Planned for tomorrow, not due. If it isn’t done, it stays in its week’s list and counts the weeks it waits. To plan a task you already have, use its calendar chip.", Modifier.padding(top = 6.dp))
                plannedTomorrow.forEach { ItemRow(it) }
            }
            item {
                Text("Tomorrow’s big task", fontWeight = FontWeight.Bold)
                Spacer(Modifier.padding(2.dp))
                when {
                    confirmed != null -> BrainCard {
                        Text(chosen?.title ?: "An item", fontWeight = FontWeight.Bold)
                        Sub(if (confirmed.swapped) "You chose this over Brain’s pick." else "Brain’s pick, confirmed by you.")
                        TextButton(onClick = { choosing = true }) { Text("Change") }
                    }
                    plan.next != null -> BrainCard(container = Brain.c.proposalSoft, dashed = Brain.c.proposalLine) {
                        ProposalTag()
                        Text(plan.next!!.item.title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                        Sub(plan.next!!.reason)
                        Button(onClick = { choosing = true }, modifier = Modifier.padding(top = 8.dp)) { Text("Choose") }
                    }
                    else -> Sub("Nothing to propose yet.")
                }
                Spacer(Modifier.padding(16.dp))
            }
        }
    }
    if (choosing) Chooser(day = tomorrow, plan = plan, current = confirmed?.itemId, title = "Choose tomorrow’s big task") { choosing = false }
}
