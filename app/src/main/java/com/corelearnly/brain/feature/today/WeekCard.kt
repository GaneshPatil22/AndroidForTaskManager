package com.corelearnly.brain.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.Plan
import com.corelearnly.brain.api.models.WeekTask
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.domain.Weeks
import com.corelearnly.brain.feature.items.ItemRow
import com.corelearnly.brain.feature.items.ageText
import com.corelearnly.brain.feature.items.plannable
import com.corelearnly.brain.feature.week.QuickAdd
import com.corelearnly.brain.outbox.EntryState
import com.corelearnly.brain.outbox.Planning
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.Routes
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.SchedBox
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain
import kotlinx.coroutines.launch

fun weekRange(start: String, end: String) = "${Days.dayMonth(start)} – ${Days.dayMonth(end)}"

/** The server's age as is: amber at 1 week, danger at 2+. */
@Composable
fun AgeBadge(weeksOld: Int) {
    val t = ageText(weeksOld) ?: return
    Pill(t, if (weeksOld >= 2) ChipTone.Danger else ChipTone.Guess, icon = null)
}

/**
 * What you planned: for today and for this week. Scheduled by you, so it sits
 * beside Brain's ranking, never inside it: teal, unnumbered, in the server's
 * order (`plannedToday`, then `week.tasks` oldest first).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekCard(plan: Plan) {
    val ui = LocalUi.current
    var planning by remember { mutableStateOf(false) }
    val todayIds = plan.plannedToday.map { it.id }.toSet()
    val rest = plan.week.tasks.filter { it.item.id !in todayIds }

    BrainCard(accent = Brain.c.sched) {
        SectionHead("This week", color = Brain.c.schedInk, sub = "${weekRange(plan.week.start, plan.week.end)} · planned by you, not ranked")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            TextButton(onClick = { ui.navigate(Routes.week(0)) }) { Text("This week") }
            TextButton(onClick = { ui.navigate(Routes.week(1)) }) { Text("Next week") }
            TextButton(onClick = { planning = true }) { Text("Plan next week") }
        }
        QuickAdd(plan.week.week, plan.day)
        PendingPlans()
        if (plan.plannedToday.isNotEmpty()) {
            Text("Planned for today", fontWeight = FontWeight.Bold, color = Brain.c.muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            plan.plannedToday.forEachIndexed { i, it -> if (i > 0) HDivider(); WeekRow(it, null) }
        }
        if (rest.isNotEmpty()) {
            if (plan.plannedToday.isNotEmpty()) Text("Rest of the week", fontWeight = FontWeight.Bold, color = Brain.c.muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            else Spacer(Modifier.padding(4.dp))
            rest.forEachIndexed { i, t -> if (i > 0) HDivider(); WeekRow(t.item, t) }
        }
        if (plan.plannedToday.isEmpty() && rest.isEmpty()) Sub("Nothing planned. Add something above, or use the calendar chip on any task.", Modifier.padding(top = 8.dp))
    }
    if (planning) PlanNextWeek(plan) { planning = false }
}

@Composable
private fun WeekRow(item: Item, task: WeekTask?) {
    val ui = LocalUi.current
    ItemRow(item, lead = { SchedBox(checked = false, onClick = { markDone(ui, item) }) }, after = task?.let { { AgeBadge(it.weeksOld) } })
}

/** Planning changes still on this device: sending, or refused and waiting for the user. */
@Composable
fun PendingPlans() {
    val ui = LocalUi.current
    val rows by ui.app.planOutbox.entries.collectAsStateWithLifecycle()
    if (rows.isEmpty()) return
    val sending = rows.filter { it.state == EntryState.Pending }
    if (sending.isNotEmpty()) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
            Spacer(Modifier.width(8.dp))
            Sub("Saved on this device, sending ${sending.size} plan change${if (sending.size == 1) "" else "s"}…")
        }
    }
    for (r in rows.filter { it.state == EntryState.Rejected }) {
        Banner(
            "${r.payload.title}: ${r.lastCode?.let(Errors::forCode) ?: r.lastError ?: "Not saved."}",
            BannerTone.Danger, action = "Discard", onAction = { ui.scope.launch { ui.app.planOutbox.discard(r.id) } },
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/**
 * The Sunday ritual: tick what next week is for. One PATCH per task through
 * the planning outbox. Nothing re-sorted: this week's (oldest first), then
 * Brain's ranking, then what is waiting.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanNextWeek(plan: Plan, onClose: () -> Unit) {
    val ui = LocalUi.current
    val items = ui.repo.items.collect().data ?: emptyList()
    val next = Weeks.add(plan.week.week, 1)
    val already = items.filter { it.status == ItemStatus.open && it.plannedWeek == next }
    val rows = remember(plan, items) {
        val seen = already.map { it.id }.toMutableSet()
        val out = mutableListOf<Pair<Item, String?>>()
        fun push(i: Item, from: String?) { if (plannable(i) && seen.add(i.id)) out += i to from }
        plan.week.tasks.forEach { push(it.item, ageText(it.weeksOld) ?: "this week") }
        plan.ranked.forEach { push(it.item, null) }
        plan.blocked.forEach { push(it.item, "waiting") }
        out
    }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Brain.c.bg) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) {
            item {
                Text("Plan next week", style = MaterialTheme.typography.titleLarge)
                Sub("Week of ${weekRange(Weeks.start(next)!!, Weeks.end(next)!!)}. Add new things, or tick tasks you already have. Both leave Brain’s ranking and wait in that week’s list.", Modifier.padding(vertical = 6.dp))
                QuickAdd(next, plan.day, placeholder = "Add to next week")
                if (already.isNotEmpty()) {
                    Text("Already in next week · ${already.size}", fontWeight = FontWeight.Bold, color = Brain.c.muted, modifier = Modifier.padding(top = 12.dp))
                    already.forEach { ItemRow(it, chips = false) }
                    Text("Add from what you have", fontWeight = FontWeight.Bold, color = Brain.c.muted, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (rows.isEmpty()) item { Sub("Nothing open to plan.", Modifier.padding(vertical = 8.dp)) }
            items(rows, key = { it.first.id }) { (item, from) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(item.id in picked, { on -> picked = if (on) picked + item.id else picked - item.id })
                    Text(item.title, modifier = Modifier.weight(1f))
                    if (from != null) Sub(from)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = picked.isNotEmpty() && !busy, onClick = {
                        busy = true
                        ui.act(onError = { busy = false; ui.say("Couldn’t save that on this device.") }) {
                            for ((i, _) in rows) if (i.id in picked) ui.repo.planItem(i.id, i.title, Planning(plannedWeek = next))
                            ui.app.queued()
                            ui.say("${picked.size} planned for next week.")
                            onClose()
                        }
                    }) { Text(if (picked.isNotEmpty()) "Plan ${picked.size} for next week" else "Plan for next week") }
                }
            }
        }
    }
}
