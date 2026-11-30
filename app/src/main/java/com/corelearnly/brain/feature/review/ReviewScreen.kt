package com.corelearnly.brain.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.CommitmentReview
import com.corelearnly.brain.api.models.Goal
import com.corelearnly.brain.api.models.GoalReview
import com.corelearnly.brain.api.models.GoalStatus
import com.corelearnly.brain.api.models.GoalUpdate
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.Review
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Periods
import com.corelearnly.brain.feature.commitments.kindIcon
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.Routes
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain
import kotlin.math.roundToInt

/**
 * The Sunday review and the first-Saturday monthly review. This is where
 * patterns surface ("4 of 7 on reading"), not the daily view. Counts only,
 * all from the server: no amounts are ever added up, and a commitment with
 * no history is normal (website ReviewPage.tsx).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen() {
    val ui = LocalUi.current
    val today = clock().today
    var scope by rememberSaveable { mutableStateOf(ReviewRange.initialScope(today)) }
    var offset by rememberSaveable { mutableStateOf(ReviewRange.initialOffset(scope, today)) }
    val range = ReviewRange.range(scope, today, offset)
    val q = remember(range) { ui.repo.review(range.from, range.through) }
    val s = q.collect()
    val review = s.data

    PullToRefreshBox(isRefreshing = s.loading && review != null, onRefresh = { q.refetch() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ReviewRange.Scope.entries.forEachIndexed { i, sc ->
                            SegmentedButton(
                                selected = scope == sc,
                                onClick = { scope = sc; offset = 0 },
                                shape = SegmentedButtonDefaults.itemShape(i, ReviewRange.Scope.entries.size),
                            ) { Text(sc.label) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { offset -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous ${scope.unit}") }
                        Text(ReviewRange.title(scope, range), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (offset != 0) TextButton(onClick = { offset = 0 }) { Text("This ${scope.unit}") }
                        IconButton(onClick = { offset += 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next ${scope.unit}") }
                    }
                }
            }
            when {
                review == null && s.error != null -> item { QueryProblem(s.error, "the review") { q.refetch() } }
                review == null -> item { Skeleton(5) }
                else -> {
                    if (s.error != null) item { QueryProblem(s.error, "the review") { q.refetch() } }
                    item { Stats(review, range, today) }
                    item { Commitments(review.commitments) }
                    item {
                        Goals(review.goals, today, link = if (scope == ReviewRange.Scope.Month) "Set next month’s goals" else "All goals")
                    }
                    item(key = "big:${range.from}") { BigTasks(range) }
                    item(key = "journal:${range.from}") { Journal(range) }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun Stats(r: Review, range: Periods.Range, today: DayKey) {
    BrainCard {
        Stat(r.bigTasksConfirmed, "big tasks confirmed", if (r.bigTasksSwapped > 0) "${r.bigTasksSwapped} swapped from Brain’s pick" else "all Brain’s pick")
        HDivider()
        Stat(r.journalEntries, "journal entries", "of ${ReviewRange.daysElapsed(range, today)} days")
        HDivider()
        // Counts of days, never amounts.
        Stat(r.commitments.sumOf { it.done }, "commitments kept", "of ${r.commitments.sumOf { it.expected }} expected")
    }
}

@Composable
private fun Stat(n: Int, label: String, sub: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$n", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Brain.c.ink, modifier = Modifier.width(64.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Sub(sub)
        }
    }
}

@Composable
private fun Commitments(rows: List<CommitmentReview>) {
    BrainCard(accent = Brain.c.sched) {
        SectionHead("Commitments", dot = Brain.c.sched, color = Brain.c.schedInk, sub = "Done of expected · a missed day only resets a streak")
        if (rows.isEmpty()) EmptyText("Nothing was scheduled in this period.")
        rows.forEachIndexed { i, r ->
            if (i > 0) HDivider()
            CommitmentLine(r)
        }
    }
}

@Composable
private fun CommitmentLine(r: CommitmentReview) {
    val c = r.commitment
    val p = Brain.c
    val notes = listOfNotNull(
        r.missed.takeIf { it > 0 }?.let { "$it missed" },
        r.skipped.takeIf { it > 0 }?.let { "$it skipped" },
        r.moved.takeIf { it > 0 }?.let { "$it moved ahead" },
        if (c.kind == CommitmentKind.habit && r.streak > 0) "${r.streak}-day streak now" else null,
    )
    // The hit rate is the server's; absent when nothing was expected.
    val rate = r.hitRate
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(p.schedSoft), contentAlignment = Alignment.Center) {
            Icon(kindIcon(c.kind), null, Modifier.size(16.dp), tint = p.schedInk)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(
                    "${r.done} of ${r.expected}" + (rate?.let { " · ${(it * 100).roundToInt()}%" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium, color = p.ink,
                )
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.surface2)) {
                val f = (rate ?: 0.0).toFloat().coerceIn(0f, 1f)
                if (f > 0f) Box(Modifier.fillMaxWidth(f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.sched))
            }
            if (notes.isNotEmpty()) Sub(notes.joinToString(" · "))
        }
    }
}

@Composable
private fun Goals(goals: List<GoalReview>, today: DayKey, link: String) {
    val ui = LocalUi.current
    BrainCard {
        SectionHead("Goals") { TextButton(onClick = { ui.navigate(Routes.GOALS) }) { Text(link) } }
        if (goals.isEmpty()) {
            EmptyText("No goals for this period. Set one; Brain never makes them up.")
            return@BrainCard
        }
        // Month goals already shown under their quarter aren't repeated.
        val nested = goals.flatMap { g -> g.children.map { it.id } }.toSet()
        for (g in goals.filter { it.goal.id !in nested }) {
            GoalReviewLine(g.goal, today)
            if (g.children.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 8.dp)) {
                    Box(Modifier.width(2.dp).fillMaxHeight().background(Brain.c.line))
                    Column(Modifier.padding(start = 12.dp)) { for (c in g.children) GoalReviewLine(c, today) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalReviewLine(goal: Goal, today: DayKey) {
    val ui = LocalUi.current
    val p = Brain.c
    val ended = goal.period?.let { Periods.parse(it) != null && Periods.bounds(it).through < today } ?: false
    fun set(status: GoalStatus, msg: String) = ui.act(ok = msg) { ui.repo.updateGoal(goal.id, GoalUpdate(status = status)) }

    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (goal.status == GoalStatus.achieved) Icons.Filled.Check else Icons.Outlined.Flag, null, Modifier.size(16.dp), tint = p.muted)
            Spacer(Modifier.width(8.dp))
            Text(goal.title, fontWeight = FontWeight.SemiBold, color = if (goal.status == GoalStatus.active) p.ink else p.muted, modifier = Modifier.weight(1f))
        }
        FlowRow(
            Modifier.padding(start = 24.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            goal.periodText?.let { Sub(it, Modifier.align(Alignment.CenterVertically)) }
            goal.targetCount?.let { t -> Pill("${goal.doneCount ?: 0} of $t", ChipTone.Sched, modifier = Modifier.align(Alignment.CenterVertically)) }
            when (goal.status) {
                GoalStatus.active -> {
                    if (ended) Pill("Period ended · no longer counts", modifier = Modifier.align(Alignment.CenterVertically))
                }
                GoalStatus.achieved -> Pill("Achieved", ChipTone.Sched, modifier = Modifier.align(Alignment.CenterVertically))
                GoalStatus.abandoned -> Pill("Let go", modifier = Modifier.align(Alignment.CenterVertically))
            }
        }
        if (goal.status == GoalStatus.active) {
            Row(Modifier.padding(start = 16.dp)) {
                OutlinedButton(onClick = { set(GoalStatus.achieved, "Achieved.") }) { Text("Achieved") }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = { set(GoalStatus.abandoned, "Let go.") }) { Text("Let go", color = p.muted) }
            }
        }
    }
}

@Composable
private fun BigTasks(range: Periods.Range) {
    val ui = LocalUi.current
    val q = remember(range) { ui.repo.dailyPlans(range.from, range.through) }
    val plans = q.collect().data
    val items = ui.repo.items.collect().data
    if (plans.isNullOrEmpty()) return
    val byId = remember(items) { items?.associateBy { it.id } ?: emptyMap() }
    BrainCard {
        SectionHead("Big tasks")
        for (p in plans) {
            val item = byId[p.itemId]
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                Text(Days.short(p.day), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Brain.c.muted, modifier = Modifier.width(84.dp).padding(top = 2.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item?.title ?: "An item", modifier = Modifier.weight(1f, fill = false).clickable(enabled = item != null) { ui.openItem(p.itemId) })
                        if (item?.status == ItemStatus.done) { Spacer(Modifier.width(6.dp)); Pill("done", ChipTone.Sched) }
                    }
                    if (p.swapped) Sub("swapped from “${p.proposedItemId?.let { byId[it]?.title } ?: "Brain’s pick"}”")
                }
            }
        }
    }
}

@Composable
private fun Journal(range: Periods.Range) {
    val ui = LocalUi.current
    val q = remember(range) { ui.repo.journal(range.from, range.through) }
    val entries = q.collect().data
    if (entries.isNullOrEmpty()) return
    var open by remember(range) { mutableStateOf(entries.size <= 7) }
    BrainCard {
        SectionHead("Journal") { TextButton(onClick = { ui.navigate(Routes.JOURNAL) }) { Text("Open journal") } }
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Sub("${entries.size} entr${if (entries.size == 1) "y" else "ies"}", Modifier.weight(1f))
            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Brain.c.muted)
        }
        if (open) for (e in entries) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                Text(Days.short(e.day), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Brain.c.muted, modifier = Modifier.width(84.dp).padding(top = 2.dp))
                Text(e.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}
