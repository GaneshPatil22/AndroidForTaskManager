package com.corelearnly.brain.feature.items

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corelearnly.brain.api.models.DecidedBy
import com.corelearnly.brain.api.models.Effort
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.domain.WeekKey
import com.corelearnly.brain.domain.Weeks
import com.corelearnly.brain.outbox.Planning
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.DayPickerDialog
import com.corelearnly.brain.ui.components.dashedBorder
import com.corelearnly.brain.ui.theme.Brain

/** Whether an item can be planned: open, and not an idea or a note. */
fun plannable(i: Item) = i.status == ItemStatus.open && i.type.`value` != ItemType.idea && i.type.`value` != ItemType.note

/** This week and today: the plan's when it has loaded (the server's), else the user's clock. */
@Composable
fun thisWeek(): Pair<WeekKey, DayKey> {
    val plan = LocalUi.current.repo.plan.collect().data
    val today = clock().today
    return (plan?.week?.week ?: Weeks.of(today)) to (plan?.day ?: today)
}

/** "Today", "Tomorrow", "Wed 2 Dec", "This week", "Next week", "Week of 14 Dec". */
fun plannedLabel(plannedWeek: String?, plannedDay: String?, thisWeek: WeekKey, today: DayKey): String? {
    if (plannedDay != null) {
        if (plannedDay == today) return "Today"
        if (plannedDay == Days.addDays(today, 1)) return "Tomorrow"
        return Days.short(plannedDay)
    }
    if (plannedWeek == null) return null
    if (plannedWeek == thisWeek) return "This week"
    if (plannedWeek == Weeks.add(thisWeek, 1)) return "Next week"
    return Weeks.start(plannedWeek)?.let { "Week of ${Days.dayMonth(it)}" } ?: plannedWeek
}

/**
 * One line of facts. Every classified value is marked when it is Brain's
 * guess (amber, underlined) rather than yours (plain).
 */
@Composable
fun itemMeta(item: Item, showType: Boolean = false, showSize: Boolean = true): AnnotatedString? {
    val c = Brain.c
    val clk = clock()
    val goals = LocalUi.current.repo.goals.collect().data
    val parts = mutableListOf<Pair<String, SpanStyle?>>()
    fun style(by: DecidedBy, urgent: Boolean = false): SpanStyle? = when {
        Labels.isGuess(by) -> SpanStyle(color = c.proposal, textDecoration = TextDecoration.Underline)
        urgent -> SpanStyle(color = c.danger, fontWeight = FontWeight.SemiBold)
        else -> null
    }
    if (showType) item.type.`value`?.let { parts += Labels.TYPE[it]!! to style(item.type.decidedBy) }
    if (showSize) item.effort.`value`?.takeIf { it != Effort.unknown }?.let { parts += Labels.SIZE_CHIP[it]!! to style(item.effort.decidedBy) }
    item.dueAt.`value`?.let { iso ->
        Days.dueLabel(iso, clk.now, clk.tz)?.let { d ->
            val urgent = d.urgent && item.status == ItemStatus.open
            parts += d.text to (style(item.dueAt.decidedBy).takeIf { Labels.isGuess(item.dueAt.decidedBy) } ?: if (urgent) SpanStyle(color = c.danger, fontWeight = FontWeight.SemiBold) else null)
        }
    }
    item.goal.`value`?.let { id -> goals?.firstOrNull { it.id == id }?.let { parts += it.title to style(item.goal.decidedBy) } }
    if (parts.isEmpty()) return null
    return buildAnnotatedString {
        parts.forEachIndexed { i, (t, s) ->
            if (i > 0) append(" · ")
            if (s != null) withStyle(s) { append(t) } else append(t)
        }
    }
}

/**
 * A tappable item: opens the item sheet. `lead` and `actions` are the
 * caller's. An open item's size and plan are chips changed in one tap.
 */
@Composable
fun ItemRow(
    item: Item,
    modifier: Modifier = Modifier,
    lead: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    reason: String? = null,
    showType: Boolean = false,
    after: (@Composable () -> Unit)? = null,
    chips: Boolean = true,
) {
    val ui = LocalUi.current
    val c = Brain.c
    val closed = item.status != ItemStatus.open
    val sized = item.effort.`value` != null && item.effort.`value` != Effort.unknown
    val sizeChip = chips && !closed && (sized || item.type.`value` !in listOf(ItemType.note, ItemType.idea))
    Row(
        modifier.fillMaxWidth().clickable { ui.openItem(item.id) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead != null) { lead(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = if (closed) c.muted else c.ink,
                textDecoration = if (item.status == ItemStatus.done) TextDecoration.LineThrough else null,
            )
            val meta = itemMeta(item, showType, showSize = !sizeChip)
            val hasChips = chips && (plannable(item) || sizeChip) || after != null
            if (meta != null || reason != null || hasChips) {
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (chips && plannable(item)) PlanChip(item, compact = true)
                    if (sizeChip) SizeChip(item)
                    after?.invoke()
                }
                if (meta != null) Text(meta, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 3.dp))
                if (reason != null) Text(reason, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (actions != null) { Spacer(Modifier.width(6.dp)); actions() }
    }
}

/**
 * An item's size, changeable in one tap. A model's guess (t1, t2) says
 * "guess" in words; a rule's guess (t0) is only marked. Every change is the
 * user's decision, recorded by the server as a correction.
 */
@Composable
fun SizeChip(item: Item) {
    val ui = LocalUi.current
    val c = Brain.c
    var open by remember { mutableStateOf(false) }
    val value = item.effort.`value`?.takeIf { it != Effort.unknown }
    val by = item.effort.decidedBy
    val guess = value != null && Labels.isGuess(by)
    val model = guess && Labels.isModelGuess(by)
    val shape = RoundedCornerShape(50)
    Box {
        var m = Modifier.clip(shape)
        m = when {
            value == null -> m.dashedBorder(c.lineStrong, 50.dp, 1.dp)
            guess -> m.background(c.proposalSoft).dashedBorder(c.proposalLine, 50.dp, 1.dp)
            else -> m.background(c.surface2)
        }
        Row(m.clickable { open = true }.padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                value?.let { Labels.SIZE_CHIP[it]!! } ?: "Size?",
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = if (guess) c.proposal else if (value == null) c.muted else c.ink,
            )
            if (model) {
                Spacer(Modifier.width(4.dp))
                Text("guess", fontSize = 10.sp, color = c.proposal, fontWeight = FontWeight.Bold)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text("Size", style = MaterialTheme.typography.labelSmall, color = c.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            for (s in Labels.SIZES) {
                DropdownMenuItem(
                    text = { Text(Labels.EFFORT_SHORT[s]!!, fontWeight = if (s == value) FontWeight.Bold else null) },
                    onClick = {
                        open = false
                        if (s == value && !guess) return@DropdownMenuItem
                        ui.act("Couldn’t change the size.", ok = "Size set to ${Labels.SIZE_CHIP[s]}.") {
                            ui.repo.updateItem(item.id, com.corelearnly.brain.api.models.ItemUpdate(effort = s))
                        }
                    },
                )
            }
        }
    }
}

/**
 * When you mean to do it. Planning is your decision, never a correction, and
 * never touches the due date. Sent through the planning outbox.
 */
@Composable
fun PlanChip(item: Item, compact: Boolean = false) {
    val ui = LocalUi.current
    val c = Brain.c
    val (week, today) = thisWeek()
    var open by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val label = plannedLabel(item.plannedWeek, item.plannedDay, week, today)
    val next = Weeks.add(week, 1)
    fun send(p: Planning, said: String) {
        open = false
        ui.act("Couldn’t save that on this device.", ok = said) {
            ui.repo.planItem(item.id, item.title, p)
            ui.app.queued()
        }
    }
    val shape = RoundedCornerShape(50)
    Box {
        val bg = if (label != null) c.schedSoft else c.surface2
        Row(
            Modifier.clip(shape).background(bg).let { if (label == null) it.border(1.dp, c.line, shape) else it }
                .clickable { open = true }.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CalendarMonth, if (label == null) "Plan ${item.title}" else "Planned $label", Modifier.size(13.dp), tint = if (label != null) c.schedInk else c.muted)
            if (label != null || !compact) {
                Spacer(Modifier.width(4.dp))
                Text(label ?: "Plan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (label != null) c.schedInk else c.muted)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Today") }, onClick = { send(Planning(plannedDay = today), "Planned for today. It’s on Today, outside Brain’s ranking.") })
            DropdownMenuItem(text = { Text("Plan for this week") }, onClick = { send(Planning(plannedWeek = week), "Planned for this week. It leaves Brain’s ranking for This week.") })
            DropdownMenuItem(text = { Text("Plan for next week") }, onClick = { send(Planning(plannedWeek = next), "Planned for next week.") })
            DropdownMenuItem(text = { Text("Pick a day…") }, onClick = { open = false; picking = true })
            if (item.plannedWeek != null) {
                HorizontalDivider()
                if (item.plannedDay != null) {
                    DropdownMenuItem(text = { Text("Keep the week, no day") }, onClick = { send(Planning(clear = listOf("plannedDay")), "No day now; still planned for its week.") })
                }
                DropdownMenuItem(text = { Text("Not planned", color = c.danger) }, onClick = { send(Planning(clear = listOf("plannedWeek")), "Not planned. It’s back in Brain’s ranking.") })
            }
        }
    }
    if (picking) {
        DayPickerDialog(
            initial = item.plannedDay ?: today, min = today, max = Weeks.end(next), confirm = "Plan",
            onDismiss = { picking = false },
            onPick = { d -> picking = false; send(Planning(plannedDay = d), "Planned for ${Days.short(d)}.") },
        )
    }
}

/** Shown on week tasks: the server's age as is. This week's are not marked. */
fun ageText(weeksOld: Int): String? = if (weeksOld <= 0) null else "$weeksOld week${if (weeksOld == 1) "" else "s"} old"
