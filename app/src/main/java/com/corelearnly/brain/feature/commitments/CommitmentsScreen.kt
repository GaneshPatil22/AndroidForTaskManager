package com.corelearnly.brain.feature.commitments

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.CommitmentUpdate
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

private sealed interface Open {
    data object New : Open
    data class Edit(val id: String) : Open
}

/**
 * Standing decisions: things you committed to once, that recur. They are
 * scheduled, never ranked. Only the rule is stored; the server works out
 * the days (`ruleText`, `nextOn`, `streak` are all the server's). Amounts in
 * a note are just text: nothing is ever added up.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitmentsScreen() {
    val ui = LocalUi.current
    val q = ui.repo.commitments
    val s = q.collect()
    val today = clock().today
    var open by remember { mutableStateOf<Open?>(null) }
    val list = s.data

    PullToRefreshBox(isRefreshing = s.loading && list != null, onRefresh = { q.refetch() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Sub("Habits, rituals, payments and time blocks. Decided once; they show up on their days.", Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    FilledTonalButton(onClick = { open = Open.New }) { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("New") }
                }
            }
            when {
                list == null && s.error != null -> item { QueryProblem(s.error, "commitments") { q.refetch() } }
                list == null -> item { Skeleton(5) }
                list.isEmpty() -> item {
                    BrainCard {
                        Text("No commitments yet.", fontWeight = FontWeight.Bold)
                        Sub(
                            "Add the things you do on a schedule: read 10 pages every day, a review every Sunday, rent on the 4th. They’ll appear on Today, apart from your captured work.",
                            Modifier.padding(top = 4.dp),
                        )
                    }
                }
                else -> {
                    if (s.error != null) item { QueryProblem(s.error, "commitments") { q.refetch() } }
                    for (k in CommitmentKind.entries) {
                        // The server's order within each kind.
                        val rows = list.filter { it.kind == k }
                        if (rows.isEmpty()) continue
                        item(key = k.value) {
                            BrainCard(accent = Brain.c.sched) {
                                SectionHead(Labels.KIND_PLURAL[k]!!, dot = Brain.c.sched, color = Brain.c.schedInk)
                                Spacer(Modifier.height(4.dp))
                                rows.forEachIndexed { i, c ->
                                    if (i > 0) HDivider()
                                    CommitmentRow(c, today) { open = Open.Edit(c.id) }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    when (val o = open) {
        null -> {}
        Open.New -> CommitmentSheet(null) { open = null }
        is Open.Edit -> list?.firstOrNull { it.id == o.id }?.let { c ->
            androidx.compose.runtime.key(c.id) { CommitmentSheet(c) { open = null } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommitmentRow(c: Commitment, today: DayKey, onEdit: () -> Unit) {
    val ui = LocalUi.current
    val p = Brain.c
    var busy by remember { mutableStateOf(false) }
    val meta = buildList {
        add(c.ruleText)
        if (c.minutes > 0) add(Days.fmtMinutes(c.minutes))
        if (c.kind == CommitmentKind.habit && c.streak > 0) add("${c.streak}-day streak")
        val next = c.nextOn
        if (!c.paused && next != null && c.rule.kind != Rule.Kind.daily) add("next " + if (next == today) "today" else Days.short(next))
        c.endOn?.let { add("until ${Days.short(it)}") }
    }.joinToString(" · ")

    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(p.schedSoft), contentAlignment = Alignment.Center) {
            Icon(kindIcon(c.kind), null, Modifier.size(17.dp), tint = p.schedInk)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clickable(onClick = onEdit).padding(vertical = 2.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(c.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = if (c.paused) p.muted else p.ink,
                    modifier = Modifier.align(Alignment.CenterVertically))
                c.note?.let { Pill(it, ChipTone.Sched, modifier = Modifier.align(Alignment.CenterVertically)) }
                if (c.paused) Pill("Paused", modifier = Modifier.align(Alignment.CenterVertically))
            }
            Sub(meta, Modifier.padding(top = 2.dp))
        }
        TextButton(enabled = !busy, onClick = {
            busy = true
            val wasPaused = c.paused
            ui.act(
                ok = if (wasPaused) "Resumed." else "Paused. Paused days are not missed days.",
                onError = { e -> busy = false; ui.say(com.corelearnly.brain.domain.Errors.message(e, "Couldn’t save that.")) },
            ) {
                ui.repo.updateCommitment(c.id, CommitmentUpdate(paused = !wasPaused))
                busy = false
            }
        }) { Text(if (c.paused) "Resume" else "Pause") }
    }
}
