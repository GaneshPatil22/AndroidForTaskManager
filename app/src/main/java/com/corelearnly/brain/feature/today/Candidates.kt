package com.corelearnly.brain.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.api.models.Effort
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemUpdate
import com.corelearnly.brain.api.models.Plan
import com.corelearnly.brain.api.models.RankedItem
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.Board
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.feature.items.ItemRow
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.RankNum
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.prefs
import com.corelearnly.brain.ui.theme.Brain

private const val CAP = 5

/**
 * Captured work, in Brain's order. Numbered, because order is the point.
 * Tabs only filter and cap the server's lists; nothing is re-sorted.
 */
@Composable
fun Candidates(plan: Plan, exclude: String?) {
    val ui = LocalUi.current
    val board = prefs().board
    var tab by rememberSaveable { mutableStateOf(0) }
    var all by rememberSaveable { mutableStateOf(false) }
    val byId = ui.repo.items.collect().data?.associateBy { it.id } ?: emptyMap()
    val blocked = plan.blocked.map { it.item.id }.toSet()
    val top = plan.ranked.filter { it.item.id != exclude }
    val quick = plan.quickWins.filter { it.item.id != exclude }

    Column {
        SectionHead("Ranked by Brain", dot = Brain.c.rank, color = Brain.c.rankInk, sub = "Captured work, in Brain’s order.")
        Spacer(Modifier.padding(4.dp))
        val labels = listOf(if (board) "1-3-5" else "Next up", "Quick wins", "Waiting" + if (plan.blocked.isNotEmpty()) " ${plan.blocked.size}" else "")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, labels.size)) { Text(l) }
            }
        }
        Spacer(Modifier.padding(4.dp))
        when (tab) {
            0 -> if (board) BoardView(plan, blocked) else RankedList(top, plan, blocked, all, { all = it }, "Nothing ranked yet. Capture something and Brain will place it.")
            1 -> RankedList(quick, plan, blocked, all, { all = it }, "No quick wins right now.")
            else -> if (plan.blocked.isEmpty()) EmptyText("Nothing is waiting on anything else.") else Column {
                plan.blocked.forEachIndexed { i, b ->
                    if (i > 0) HDivider()
                    ItemRow(
                        b.item,
                        lead = { Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Lock, null, Modifier.size(15.dp), tint = Brain.c.faint) } },
                        reason = "Waits for " + b.blockedBy.joinToString { byId[it]?.title ?: "another item" },
                    )
                }
            }
        }
    }
}

@Composable
private fun RankedList(rows: List<RankedItem>, plan: Plan, blocked: Set<String>, all: Boolean, setAll: (Boolean) -> Unit, empty: String) {
    if (rows.isEmpty()) { EmptyText(empty); return }
    val shown = if (all) rows else rows.take(CAP)
    Column {
        shown.forEachIndexed { i, r ->
            if (i > 0) HDivider()
            ItemRow(
                r.item,
                lead = { RankNum(plan.ranked.indexOfFirst { it.item.id == r.item.id } + 1) },
                reason = whyLine(r, r.item.id in blocked),
                actions = { RowActions(r.item) },
            )
        }
        if (rows.size > CAP) TextButton(onClick = { setAll(!all) }) { Text(if (all) "Show fewer" else "Show all ${rows.size}") }
    }
}

/** The part of the server's reason the row doesn't already show. */
private fun whyLine(r: RankedItem, blocked: Boolean): String? {
    val parts = mutableListOf<String>()
    if (r.why.unblocks > 0) parts += "unblocks ${r.why.unblocks}"
    if (r.why.servesGoals > 0) parts += "serves ${Labels.plural(r.why.servesGoals, "goal")}"
    if (blocked) parts += "waiting on something first"
    if (parts.isEmpty()) return null
    return parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
}

@Composable
private fun RowActions(item: Item) {
    val ui = LocalUi.current
    val timer = prefs().timer
    Row {
        if (timer) IconButton(onClick = {
            ui.app.timers.focusOn(item.id, item.title, Labels.EFFORT_MINUTES[item.effort.`value` ?: Effort.unknown]!!)
            ui.openTimers()
        }) { Icon(Icons.Outlined.PlayArrow, "Focus on ${item.title}", tint = Brain.c.muted) }
        IconButton(onClick = { markDone(ui, item) }) { Icon(Icons.Filled.Check, "Done: ${item.title}", tint = Brain.c.rank) }
    }
}

fun markDone(ui: com.corelearnly.brain.ui.Ui, item: Item) = ui.act {
    ui.repo.updateItem(item.id, ItemUpdate(status = ItemStatus.done))
    ui.say("Done.", "Undo") { ui.act { ui.repo.updateItem(item.id, ItemUpdate(status = ItemStatus.open)) } }
}

/**
 * The optional 1-3-5 board: the same ranked list, bucketed by effort and
 * capped. Rearranging is for today, on this device; it changes neither the
 * item nor Brain's ranking.
 */
@Composable
private fun BoardView(plan: Plan, blocked: Set<String>) {
    val ui = LocalUi.current
    val clk = clock()
    val items = ui.repo.items.collect().data ?: emptyList()
    val arrangement by ui.app.device.board.collectAsStateWithLifecycle()
    var moving by remember { mutableStateOf<String?>(null) }
    val day = plan.day
    val doneToday = items.filter { i -> i.status == ItemStatus.done && Days.parseInstant(i.updatedAt)?.let { Days.dayKey(it, clk.tz) } == day }
    val todays = arrangement.takeIf { it.day == day }
    val groups = Board.build(plan.ranked, blocked, doneToday, todays?.order ?: emptyList(), todays?.moved ?: emptyMap())
    fun step(id: String, dir: Int) {
        val m = Board.step(groups, id, dir) ?: return
        ui.app.device.updateBoard { a ->
            val moved = (if (a.day == day) a.moved else emptyMap()) + (m.to?.let { mapOf(id to it.name) } ?: emptyMap())
            com.corelearnly.brain.data.BoardArrangement(day, m.order, moved)
        }
    }
    Column {
        for (g in groups) {
            Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${g.bucket.n}", color = Brain.c.rank, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text(g.bucket.title, fontWeight = FontWeight.SemiBold, color = Brain.c.muted)
                Text(" · ${g.bucket.hint}", color = Brain.c.faint)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Brain.c.bg).padding(start = 10.dp)) {
                if (g.slots.isEmpty()) Sub("Nothing this size right now.", Modifier.padding(vertical = 6.dp))
                for (r in g.slots) {
                    ItemRow(r.item, reason = r.ranked?.let { whyLine(it, false) }, actions = {
                        when {
                            r.done -> Pill("done", ChipTone.Plain)
                            moving == r.item.id -> Row {
                                IconButton(onClick = { step(r.item.id, -1) }) { Icon(Icons.Outlined.KeyboardArrowUp, "Move up") }
                                IconButton(onClick = { step(r.item.id, 1) }) { Icon(Icons.Outlined.KeyboardArrowDown, "Move down") }
                                TextButton(onClick = { moving = null }) { Text("Done") }
                            }
                            else -> IconButton(onClick = { moving = r.item.id }) { Icon(Icons.Outlined.SwapVert, "Rearrange ${r.item.title}", tint = Brain.c.muted) }
                        }
                    })
                }
                if (g.overflow.isNotEmpty()) Sub("+${g.overflow.size} more waiting for a slot")
            }
        }
        if (todays?.order?.isNotEmpty() == true) TextButton(onClick = { ui.app.device.updateBoard { com.corelearnly.brain.data.BoardArrangement() } }) { Text("Back to Brain’s order") }
    }
}
