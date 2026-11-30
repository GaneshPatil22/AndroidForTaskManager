package com.corelearnly.brain.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.DailyPlan
import com.corelearnly.brain.api.models.Effort
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.api.models.ItemUpdate
import com.corelearnly.brain.api.models.Plan
import com.corelearnly.brain.api.models.RankedItem
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.feature.items.SizeChip
import com.corelearnly.brain.feature.items.itemMeta
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.ProposalTag
import com.corelearnly.brain.ui.components.RankNum
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.components.dashedBorder
import com.corelearnly.brain.ui.prefs
import com.corelearnly.brain.ui.theme.Brain
import com.corelearnly.brain.ui.theme.SectionLabel

/**
 * The hinge between the two halves: one substantial thing a day. Until you
 * confirm, it is Brain's proposal and looks like one (dashed amber). Choosing
 * another sends both ids, so the swap is recorded: Brain learns from it.
 */
@Composable
fun BigTask(plan: Plan, day: DayKey) {
    val ui = LocalUi.current
    val items = ui.repo.items.collect().data
    var choosing by remember { mutableStateOf(false) }
    val confirmed = plan.bigTask
    val proposal = plan.next
    val byId = items?.associateBy { it.id } ?: emptyMap()
    when {
        confirmed != null -> {
            val item = byId[confirmed.itemId] ?: plan.ranked.firstOrNull { it.item.id == confirmed.itemId }?.item
                ?: plan.plannedToday.firstOrNull { it.id == confirmed.itemId }
            Confirmed(confirmed, item, confirmed.proposedItemId?.let { byId[it] }) { choosing = true }
        }
        proposal == null -> BigShell(container = Brain.c.surface, border = true) {
            Label("Today’s big task")
            Text("Nothing to propose yet", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            Sub("Brain picks from what you capture. Dump what’s on your mind and it will rank it.")
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = ui.openCapture) { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Capture") }
                if (plan.plannedToday.isNotEmpty()) OutlinedButton(onClick = { choosing = true }) { Text("Choose from planned") }
            }
        }
        else -> Proposed(day, proposal) { choosing = true }
    }
    if (choosing) Chooser(day = day, plan = plan, current = confirmed?.itemId ?: proposal?.item?.id) { choosing = false }
}

@Composable
private fun Label(text: String) = Text(text.uppercase(), style = SectionLabel, color = Brain.c.muted)

@Composable
private fun BigShell(container: androidx.compose.ui.graphics.Color, dashed: Boolean = false, border: Boolean = false, strong: Boolean = false, content: @Composable () -> Unit) {
    val c = Brain.c
    val shape = RoundedCornerShape(18.dp)
    var m = Modifier.fillMaxWidth().clip(shape).background(container)
    m = when {
        dashed -> m.dashedBorder(c.proposalLine, 18.dp)
        strong -> m.border(1.5.dp, c.ink, shape)
        border -> m.border(1.dp, c.line, shape)
        else -> m
    }
    Column(m.padding(horizontal = 20.dp, vertical = 18.dp)) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Proposed(day: DayKey, proposal: RankedItem, onChoose: () -> Unit) {
    val ui = LocalUi.current
    var busy by remember { mutableStateOf(false) }
    BigShell(container = Brain.c.proposalSoft, dashed = true) {
        ProposalTag("Brain proposes · not confirmed")
        Text(
            proposal.item.title, style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).clickable { ui.openItem(proposal.item.id) },
        )
        Sub(proposal.reason)
        Box(Modifier.padding(top = 8.dp)) { SizeChip(proposal.item) }
        FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = {
                busy = true
                ui.act("Couldn’t confirm.", ok = "Confirmed as today’s big task.", onError = { e -> busy = false; ui.say(com.corelearnly.brain.domain.Errors.message(e, "Couldn’t confirm.")) }) {
                    ui.repo.confirmBigTask(day, proposal.item.id, proposal.item.id)
                    busy = false
                }
            }) { Icon(Icons.Filled.Check, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Make it today’s big task") }
            OutlinedButton(onClick = onChoose) { Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Choose another") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Confirmed(plan: DailyPlan, item: Item?, proposed: Item?, onChange: () -> Unit) {
    val ui = LocalUi.current
    val c = Brain.c
    val timer = prefs().timer
    val finished = item != null && item.status != ItemStatus.open
    BigShell(container = c.surface, strong = !finished, border = finished) {
        Label("Today’s big task · ${if (finished) "done" else "you confirmed it"}")
        Text(
            item?.title ?: "An item that isn’t loaded",
            style = MaterialTheme.typography.headlineSmall,
            color = if (finished) c.muted else c.ink,
            textDecoration = if (finished) TextDecoration.LineThrough else null,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).let { m -> if (item != null) m.clickable { ui.openItem(item.id) } else m },
        )
        if (item != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                if (!finished) { SizeChip(item); Spacer(Modifier.width(10.dp)) }
                itemMeta(item, showSize = finished)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted) }
            }
        }
        if (plan.swapped && proposed != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(14.dp), tint = c.muted)
                Spacer(Modifier.width(6.dp))
                Sub("You chose this over Brain’s pick, “${proposed.title}”. Brain learns from that.")
            }
        }
        if (item != null && !finished) {
            FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (timer) OutlinedButton(onClick = {
                    ui.app.timers.focusOn(item.id, item.title, Labels.EFFORT_MINUTES[item.effort.`value` ?: Effort.unknown]!!)
                    ui.openTimers()
                }) { Icon(Icons.Outlined.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Focus") }
                Button(onClick = {
                    ui.act(ok = "Big task done. That was the one that mattered.") { ui.repo.updateItem(item.id, ItemUpdate(status = ItemStatus.done)) }
                }) { Icon(Icons.Filled.Check, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Done") }
                TextButton(onClick = onChange) { Text("Change") }
            }
        }
    }
}

/**
 * Pick the day's big task, in Brain's order. Brain's pick is marked; anything
 * else is a swap. What you planned for that day comes first, unnumbered.
 * Used for today and, in the evening, for tomorrow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Chooser(day: DayKey, plan: Plan, current: String?, title: String = "Choose today’s big task", onClose: () -> Unit) {
    val ui = LocalUi.current
    val c = Brain.c
    val items = ui.repo.items.collect().data ?: emptyList()
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val proposedId = plan.next?.item?.id
    val blocked = plan.blocked.map { it.item.id }.toSet()
    fun matches(t: String) = q.isBlank() || t.contains(q, ignoreCase = true)
    val rows = plan.ranked.filter { matches(it.item.title) }
    // A week task is a big task only on its own planned day.
    val planned = (if (day == plan.day) plan.plannedToday else items.filter { it.status == ItemStatus.open && it.plannedDay == day })
        .filter { it.type.`value` != ItemType.idea && it.type.`value` != ItemType.note && matches(it.title) }

    fun pick(id: String) {
        busy = true
        ui.act(onError = { e -> busy = false; ui.say(com.corelearnly.brain.domain.Errors.message(e, "Couldn’t confirm.")) }) {
            val p = ui.repo.confirmBigTask(day, id, proposedId)
            ui.say(if (p.swapped) "Swapped. Brain records that you chose differently." else "Confirmed Brain’s pick.")
            onClose()
        }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.bg) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) {
            item {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Sub("In Brain’s order. Picking anything other than Brain’s pick is recorded as a swap, which teaches the ranking.", Modifier.padding(vertical = 6.dp))
                if (plan.ranked.size > 8) OutlinedTextField(q, { q = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
            }
            if (planned.isNotEmpty()) {
                item { Text("You planned these for ${if (day == plan.day) "today" else "that day"}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)) }
                items(planned, key = { "p" + it.id }) { i ->
                    ChooserRow(onClick = { if (!busy) pick(i.id) }, selected = i.id == current, lead = {
                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(c.schedSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(14.dp), tint = c.schedInk)
                        }
                    }, title = i.title, sub = "Planned by you, not ranked", trailing = { if (i.id == current) Pill("Current", ChipTone.Yours) })
                }
                item { Text("Ranked by Brain", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) }
            }
            items(rows, key = { "r" + it.item.id }) { r ->
                val n = plan.ranked.indexOf(r) + 1
                ChooserRow(
                    onClick = { if (!busy) pick(r.item.id) }, selected = r.item.id == current, lead = { RankNum(n) },
                    title = r.item.title, sub = r.reason + if (r.item.id in blocked) " · waiting on something first" else "",
                    trailing = {
                        if (r.item.id == proposedId) Pill("Brain’s pick", ChipTone.Guess)
                        else if (r.item.id == current) Pill("Current", ChipTone.Yours)
                    },
                )
            }
            if (rows.isEmpty()) item { Sub("Nothing matches.", Modifier.padding(vertical = 10.dp)) }
            item { Spacer(Modifier.padding(12.dp)) }
        }
    }
}

@Composable
private fun ChooserRow(onClick: () -> Unit, selected: Boolean, lead: @Composable () -> Unit, title: String, sub: String, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (selected) Brain.c.surface2 else Brain.c.bg)
            .clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Sub(sub)
        }
        trailing()
    }
}
