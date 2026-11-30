package com.corelearnly.brain.feature.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import com.corelearnly.brain.api.models.Goal
import com.corelearnly.brain.api.models.GoalStatus
import com.corelearnly.brain.api.models.GoalUpdate
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Periods
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

/** Which sheet is open: a new goal with a preset period, or an existing goal by id. */
private sealed interface Open {
    data class New(val period: String?) : Open
    data class Edit(val id: String) : Open
}

/**
 * Goals by period: each quarter with the month goals that roll up into it.
 * Brain never creates a goal; it only counts the ones you set, and only
 * while their period hasn't passed (website GoalsPage.tsx).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen() {
    val ui = LocalUi.current
    val q = ui.repo.goals
    val s = q.collect()
    val today = clock().today
    var open by remember { mutableStateOf<Open?>(null) }
    var showPast by rememberSaveable { mutableStateOf(false) }
    val goals = s.data
    val tree = remember(goals, today) { goals?.let { GoalTree.build(it, today) } }
    val onAdd: (String?) -> Unit = { open = Open.New(it) }
    val onOpen: (Goal) -> Unit = { open = Open.Edit(it.id) }

    PullToRefreshBox(isRefreshing = s.loading && goals != null, onRefresh = { q.refetch() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Sub("Set for a month or a quarter. A month goal can roll up into its quarter. Only you create goals.", Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    FilledTonalButton(onClick = { onAdd(null) }) { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("New goal") }
                }
            }
            when {
                goals == null && s.error != null -> item { QueryProblem(s.error, "goals") { q.refetch() } }
                tree == null -> item { Skeleton(5) }
                else -> {
                    if (s.error != null) item { QueryProblem(s.error, "goals") { q.refetch() } }
                    for (b in tree.current) item(key = "q:${b.q}") { QuarterBlock(b, today, onAdd, onOpen) }
                    if (tree.openEnded.isNotEmpty()) item(key = "open") {
                        BrainCard {
                            Text("No period", style = MaterialTheme.typography.titleLarge)
                            Sub("Open-ended goals always count while active.")
                            for (g in tree.openEnded) GoalItem(g, onOpen = onOpen)
                        }
                    }
                    if (tree.past.isNotEmpty()) {
                        item(key = "pastToggle") {
                            Row(Modifier.fillMaxWidth().clickable { showPast = !showPast }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Earlier quarters (${tree.past.size})", fontWeight = FontWeight.SemiBold, color = Brain.c.muted, modifier = Modifier.weight(1f))
                                Icon(if (showPast) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Brain.c.muted)
                            }
                        }
                        if (showPast) for (b in tree.past) item(key = "p:${b.q}") { QuarterBlock(b, today, onAdd, onOpen) }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    open?.let { o ->
        val all = goals ?: emptyList()
        when (o) {
            is Open.New -> GoalSheet(null, all, GoalDraft(period = o.period)) { open = null }
            is Open.Edit -> {
                val g = all.firstOrNull { it.id == o.id }
                if (g != null) androidx.compose.runtime.key(g.id) { GoalSheet(g, all, null) { open = null } }
            }
        }
    }
}

@Composable
private fun QuarterBlock(b: GoalTree.Quarter, today: DayKey, onAdd: (String?) -> Unit, onOpen: (Goal) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Periods.label(b.q), style = MaterialTheme.typography.titleLarge, color = Brain.c.ink)
            if (b.q == Periods.quarterOf(today)) { Spacer(Modifier.width(8.dp)); Pill("Now") }
            Spacer(Modifier.weight(1f))
            if (!b.lapsed) TextButton(onClick = { onAdd(b.q) }) { Text("+ Quarter goal") }
        }
        if (b.goals.isEmpty()) Sub("No quarter goals.", Modifier.padding(vertical = 4.dp))
        for (n in b.goals) {
            GoalItem(n.goal, onOpen = onOpen)
            if (n.children.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 8.dp)) {
                    Box(Modifier.width(2.dp).fillMaxHeight().background(Brain.c.line))
                    Column(Modifier.padding(start = 12.dp)) {
                        for (c in n.children) GoalItem(c, child = true, onOpen = onOpen)
                    }
                }
            }
        }
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (m in b.months) {
                BrainCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Periods.label(m.month), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (m.month == Periods.monthOf(today)) { Spacer(Modifier.width(6.dp)); Pill("Now") }
                        Spacer(Modifier.weight(1f))
                        if (!m.lapsed) TextButton(onClick = { onAdd(m.month) }) { Text("+ Month goal") }
                    }
                    if (m.loose.isNotEmpty()) for (g in m.loose) GoalItem(g, onOpen = onOpen)
                    else Sub(if (m.allRolledUp) "All roll up into a quarter goal above." else "Nothing set.")
                }
            }
        }
    }
}

@Composable
private fun GoalItem(goal: Goal, child: Boolean = false, onOpen: (Goal) -> Unit) {
    val ui = LocalUi.current
    val c = Brain.c
    val closed = goal.status != GoalStatus.active
    val full = goal.targetCount != null && (goal.doneCount ?: 0) >= goal.targetCount!!
    fun set(u: GoalUpdate, msg: String) = ui.act(ok = msg) { ui.repo.updateGoal(goal.id, u) }

    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (goal.status == GoalStatus.achieved) Icons.Filled.Check else Icons.Outlined.Flag, null, Modifier.size(17.dp), tint = if (closed) c.faint else c.muted)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f).clickable { onOpen(goal) }.padding(vertical = 6.dp)) {
                Text(
                    goal.title, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (child) FontWeight.Medium else FontWeight.SemiBold,
                    color = if (closed) c.muted else c.ink,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (child && goal.periodText != null) Sub(goal.periodText!!)
                    when (goal.status) {
                        GoalStatus.achieved -> Pill("Achieved", ChipTone.Sched)
                        GoalStatus.abandoned -> Pill("Let go")
                        GoalStatus.active -> {}
                    }
                }
            }
            when {
                closed -> TextButton(onClick = { set(GoalUpdate(status = GoalStatus.active), "Reopened.") }) { Text("Reopen") }
                // A full count goal offers "Mark achieved?" under its circles instead.
                full -> {}
                else -> TextButton(onClick = { set(GoalUpdate(status = GoalStatus.achieved), "Achieved. Well done.") }) { Text("Achieved", color = c.schedInk) }
            }
        }
        Circles(goal)
    }
}
