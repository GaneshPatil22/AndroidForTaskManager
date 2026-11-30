package com.corelearnly.brain.feature.items

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.Category
import com.corelearnly.brain.api.models.EdgeKind
import com.corelearnly.brain.api.models.Effort
import com.corelearnly.brain.api.models.GoalStatus
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.api.models.ItemUpdate
import com.corelearnly.brain.api.models.Span
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.feature.comments.CommentThread
import com.corelearnly.brain.outbox.CommentTarget
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.DayPickerDialog
import com.corelearnly.brain.ui.components.Decided
import com.corelearnly.brain.ui.components.Field
import com.corelearnly.brain.ui.components.FieldButton
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.Select
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain
import java.time.Instant

const val MADE_TASK = "Now a task. It joins Brain’s plan when the plan refreshes."

/** The one item sheet for the whole app: any row can open it (website itemSheet.tsx). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(id: String, onClose: () -> Unit) {
    val ui = LocalUi.current
    val items = ui.repo.items.collect()
    val plan = ui.repo.plan.collect().data
    // Items held by the plan count too, so a fresh item opens before the list refetches.
    val item = items.data?.firstOrNull { it.id == id }
        ?: plan?.let { p -> (p.ranked + p.quickWins + listOfNotNull(p.next)).map { it.item } + p.blocked.map { it.item } + p.plannedToday + p.week.tasks.map { it.item } }
            ?.firstOrNull { it.id == id }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = state, containerColor = Brain.c.bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(if (item?.type?.`value` == ItemType.idea) "Idea" else "Item", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            if (item == null) {
                if (items.data == null) Sub("Loading…") else Sub("This item isn’t loaded.")
                return@Column
            }
            val target = CommentTarget(itemId = item.id)
            if (item.type.`value` == ItemType.idea) {
                // On an idea the research notes are the main content, first.
                CommentThread(target, title = "Research notes", big = true,
                    placeholder = "What you found, links, open questions…",
                    empty = "Nothing yet. Collect what you find here until it’s ready to be a task.")
                HDivider()
            }
            androidx.compose.runtime.key(item.id + item.updatedAt) { EditorBody(item, onClose) }
            if (item.type.`value` != ItemType.idea) {
                HDivider()
                CommentThread(target)
            }
        }
    }
}

/**
 * Every field shows who decided it. Changing one sends `decidedBy: user` and
 * the server records a correction. Only changed fields are sent (BRIEF §2.4).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun EditorBody(item: Item, onClose: () -> Unit) {
    val ui = LocalUi.current
    val clk = clock()
    val goals = ui.repo.goals.collect().data ?: emptyList()
    val capture = ui.repo.captures.collect().data?.firstOrNull { it.id == item.captureId }

    var title by remember { mutableStateOf(item.title) }
    var type by remember { mutableStateOf(item.type.`value`) }
    var effort by remember { mutableStateOf(item.effort.`value`) }
    var due by remember { mutableStateOf(item.dueAt.`value`?.let(Days::parseInstant)) }
    var goalId by remember { mutableStateOf(item.goal.`value`) }
    var category by remember { mutableStateOf(item.category.`value`) }
    var error by remember { mutableStateOf<String?>(null) }
    var pickDay by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun changes(): ItemUpdate {
        val oldDue = item.dueAt.`value`?.let(Days::parseInstant)
        return ItemUpdate(
            title = title.trim().takeIf { it.isNotEmpty() && it != item.title },
            type = type.takeIf { it != null && it != item.type.`value` },
            effort = effort.takeIf { it != null && it != item.effort.`value` },
            dueAt = due.takeIf { it != null && it != oldDue }?.toString(),
            goalId = goalId.takeIf { it != null && it != item.goal.`value` },
            category = category.takeIf { it != null && it != item.category.`value` },
        )
    }

    fun send(u: ItemUpdate, done: String) {
        error = null
        busy = true
        ui.act(onError = { e -> busy = false; error = Errors.message(e, "Couldn’t save.") }) {
            ui.repo.updateItem(item.id, u)
            busy = false
            ui.say(done)
            onClose()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (capture != null) {
            val spans = listOfNotNull(item.type.evidence, item.effort.evidence, item.dueAt.evidence)
            Field(if (spans.isNotEmpty()) "What you captured · highlighted is where Brain read things" else "What you captured") {
                Text(
                    highlighted(capture.text, spans, SpanStyle(background = Brain.c.proposalSoft, color = Brain.c.proposal, fontWeight = FontWeight.SemiBold)),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brain.c.surface2).padding(12.dp),
                )
            }
        }
        Field("Title") {
            OutlinedTextField(title, { if (it.length <= 500) title = it }, modifier = Modifier.fillMaxWidth())
        }
        Field("Type", who = { Decided(item.type.decidedBy, item.type.`value` != null) }) {
            Select(type, ItemType.entries, { Labels.TYPE[it]!! }, placeholder = "Not decided") { type = it }
        }
        Field("Size", who = { Decided(item.effort.decidedBy, item.effort.`value` != null && item.effort.`value` != Effort.unknown) }) {
            val options = Effort.entries.filter { it != Effort.unknown || item.effort.`value` == Effort.unknown }
            Select(effort, options, { Labels.EFFORT_SHORT[it]!! }, placeholder = "Unknown (counts as medium)") { effort = it }
        }
        Field("Due", who = { Decided(item.dueAt.decidedBy, item.dueAt.`value` != null) }) {
            val zone = Days.zone(clk.tz)
            FieldButton(
                due?.atZone(zone)?.let { "${Days.short(it.toLocalDate().toString())}, %02d:%02d".format(it.hour, it.minute) } ?: "No due date",
                placeholder = due == null, modifier = Modifier.fillMaxWidth(),
            ) { pickDay = true }
        }
        Field("Goal", who = { Decided(item.goal.decidedBy, item.goal.`value` != null) }) {
            val active = goals.filter { it.status == GoalStatus.active || it.id == item.goal.`value` }
            Select(
                active.firstOrNull { it.id == goalId }, active,
                { g -> g.title + (g.periodText?.let { " · $it" } ?: "") },
                placeholder = if (active.isEmpty()) "No goals yet" else "No goal", enabled = active.isNotEmpty(),
            ) { goalId = it.id }
        }
        Field("Category", who = { Decided(item.category.decidedBy, item.category.`value` != null) }) {
            Select(category, Category.entries, { Labels.CATEGORY[it]!! }, placeholder = "None") { category = it }
        }
        if (plannable(item)) {
            Field("When you’ll do it") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlanChip(item)
                    Spacer(Modifier.width(10.dp))
                    Sub("Your plan, not a deadline. A planned task waits in This week instead of Brain’s ranking.", Modifier.weight(1f))
                }
            }
        }
        Sub("Clearing a value, like removing a due date, isn’t supported by the server yet.")

        Links(item)

        if (error != null) Banner(error!!, BannerTone.Danger)
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.status == ItemStatus.open) {
                OutlinedButton(onClick = { send(ItemUpdate(status = ItemStatus.dropped), "Dropped.") }) { Text("Drop") }
                if (item.type.`value` == ItemType.idea) OutlinedButton(onClick = { send(ItemUpdate(type = ItemType.task), MADE_TASK) }) { Text("Make it a task") }
                OutlinedButton(onClick = { send(ItemUpdate(status = ItemStatus.done), "Done.") }) { Text("Mark done") }
            } else OutlinedButton(onClick = { send(ItemUpdate(status = ItemStatus.open), "Reopened.") }) { Text("Reopen") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onClose) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button(enabled = !busy, onClick = {
                val u = changes()
                if (u == ItemUpdate()) onClose() else send(u, "Saved. Brain learns from what you changed.")
            }) { Text(if (busy) "Saving…" else "Save") }
        }
    }

    if (pickDay) {
        val zone = Days.zone(clk.tz)
        DayPickerDialog(initial = due?.atZone(zone)?.toLocalDate()?.toString() ?: clk.today, confirm = "Next", onDismiss = { pickDay = false }) { d ->
            pickDay = false
            pickTime = d
        }
    }
    pickTime?.let { day ->
        val zone = Days.zone(clk.tz)
        val cur = due?.atZone(zone)
        val tp = rememberTimePickerState(initialHour = cur?.hour ?: 9, initialMinute = cur?.minute ?: 0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = null },
            title = { Text("Due ${Days.short(day)}, at") },
            text = { TimePicker(tp) },
            confirmButton = { TextButton(onClick = { due = Days.instantAt(day, tp.hour, tp.minute, clk.tz); pickTime = null }) { Text("Set") } },
            dismissButton = { TextButton(onClick = { pickTime = null }) { Text("Cancel") } },
        )
    }
}

/** Spans are UTF-16 offsets, which is what Kotlin strings use. */
fun highlighted(text: String, spans: List<Span>, style: SpanStyle) = buildAnnotatedString {
    val sorted = spans.filter { it.end > it.start && it.end <= text.length }.sortedBy { it.start }
    var at = 0
    for (s in sorted) {
        if (s.start < at) continue
        append(text.substring(at, s.start))
        withStyle(style) { append(text.substring(s.start, s.end)) }
        at = s.end
    }
    append(text.substring(at))
}

private enum class LinkChoice(val label: String) { BlockedBy("Waits for"), Blocks("Must finish before"), Relates("Related to") }

/**
 * Links to other items. A suggested link is Brain's proposal: it counts for
 * nothing until confirmed, and a dismissed one never comes back.
 */
@Composable
private fun Links(item: Item) {
    val ui = LocalUi.current
    val edges = ui.repo.edges.collect().data ?: emptyList()
    val items = ui.repo.items.collect().data ?: emptyList()
    val byId = items.associateBy { it.id }
    val mine = edges.filter { it.kind != EdgeKind.serves && (it.from == item.id || it.to == item.id) }
    val candidates = items.filter { it.id != item.id && it.status == ItemStatus.open }
    var choice by remember { mutableStateOf(LinkChoice.BlockedBy) }
    var other by remember { mutableStateOf<Item?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    Field("Depends on") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (e in mine) {
                val out = e.from == item.id
                val o = byId[if (out) e.to else e.from]
                val phrase = when (e.kind) {
                    EdgeKind.blocks -> if (out) "Must finish before" else "Waits for"
                    EdgeKind.duplicate -> "Same as"
                    else -> "Related to"
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brain.c.surface).padding(10.dp)) {
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(phrase) }
                        append(" ")
                        append(o?.title ?: "an item")
                    })
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        if (!e.confirmed) {
                            Pill("${Labels.confidenceWord(e.confidence)} · Brain’s guess", ChipTone.Guess)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { ui.act { ui.repo.confirmEdge(e.id) } }) { Text("Confirm") }
                            TextButton(onClick = { ui.act { ui.repo.rejectEdge(e.id) } }) { Text("Dismiss", color = Brain.c.muted) }
                        } else Pill("You confirmed", ChipTone.Yours)
                    }
                }
            }
            if (candidates.isNotEmpty()) {
                Select(choice, LinkChoice.entries, { it.label }) { choice = it }
                Select(other, candidates, { it.title }, placeholder = "Choose an item…") { other = it }
                OutlinedButton(enabled = other != null, onClick = {
                    val o = other ?: return@OutlinedButton
                    val (from, to) = if (choice == LinkChoice.BlockedBy) o.id to item.id else item.id to o.id
                    err = null
                    ui.act(onError = { e -> err = Errors.message(e, "Couldn’t link.") }) {
                        ui.repo.createEdge(from, to, if (choice == LinkChoice.Relates) EdgeKind.relates else EdgeKind.blocks)
                        other = null
                    }
                }) { Text("Link") }
            }
            if (err != null) Banner(err!!, BannerTone.Danger)
        }
    }
}
