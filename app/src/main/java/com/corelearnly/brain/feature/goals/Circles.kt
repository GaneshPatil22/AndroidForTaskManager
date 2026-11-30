package com.corelearnly.brain.feature.goals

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.Goal
import com.corelearnly.brain.api.models.GoalMark
import com.corelearnly.brain.api.models.GoalStatus
import com.corelearnly.brain.api.models.GoalUpdate
import com.corelearnly.brain.core.ApiError
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.components.DayPickerDialog
import com.corelearnly.brain.ui.components.Field
import com.corelearnly.brain.ui.components.FieldButton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

/** Past this many, circles stop being readable; a bar says the same thing. */
const val MAX_DRAWN = 40

private const val NOTE_MAX = 500

/**
 * A count goal's circles: `targetCount` of them, `doneCount` filled, in the
 * order they were filled (oldest day first, as the server sends the marks).
 * Tap an empty one to fill it; tap a filled one to see or change its note,
 * or empty it. Filling the last circle does not achieve the goal: that is
 * offered as its own tap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Circles(goal: Goal) {
    val target = goal.targetCount ?: return
    val ui = LocalUi.current
    val c = Brain.c
    val done = goal.doneCount ?: 0
    val active = goal.status == GoalStatus.active
    // Marks are only needed once something is filled.
    val rows = if (done > 0) {
        val q = remember(goal.id) { ui.repo.goalMarks(goal.id) }
        q.collect().data ?: emptyList()
    } else emptyList()
    var filling by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<GoalMark?>(null) }

    Column(Modifier.fillMaxWidth().padding(start = 25.dp, top = 2.dp, bottom = 4.dp)) {
        if (target <= MAX_DRAWN) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until target) {
                    val filled = i < done
                    val m = if (filled) rows.getOrNull(i) else null
                    Circle(
                        filled = filled, noted = m?.note != null, enabled = if (filled) m != null else active,
                        label = if (filled) "Circle ${i + 1}, filled" + (m?.let { " on ${Days.short(it.day)}" } ?: "") + (m?.note?.let { ": $it" } ?: "")
                        else "Fill circle ${i + 1}",
                    ) { if (filled) open = m else filling = true }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)).background(c.schedSoft)) {
                    Box(Modifier.fillMaxWidth(done.toFloat() / target).height(8.dp).background(c.sched))
                }
                if (active && done < target) {
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(onClick = { filling = true }) { Text("Fill one") }
                }
            }
        }
        Text(countText(goal) ?: "", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
        if (active && done >= target) {
            OutlinedButton(
                onClick = { ui.act(ok = "Achieved. Well done.") { ui.repo.updateGoal(goal.id, GoalUpdate(status = GoalStatus.achieved)) } },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text("All $target done · Mark achieved?", color = c.schedInk) }
        }
    }

    if (filling) MarkFiller(goal) { filling = false }
    open?.let { m -> MarkEditor(goal, m) { open = null } }
}

@Composable
private fun Circle(filled: Boolean, noted: Boolean, enabled: Boolean, label: String, onClick: () -> Unit) {
    val c = Brain.c
    var m = Modifier.size(28.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = label }
    if (!enabled && !filled) m = m.alpha(0.5f)
    // 28dp touch target, 22dp drawn circle.
    Box(m, contentAlignment = Alignment.Center) {
        var dot = Modifier.size(22.dp).clip(CircleShape)
        dot = if (filled) dot.background(c.sched) else dot.border(2.dp, c.sched, CircleShape)
        Box(dot, contentAlignment = Alignment.Center) {
            // A filled circle with a note gets a small ring inside, so notes are findable.
            if (filled && noted) Box(Modifier.size(12.dp).border(2.dp, c.surface, CircleShape))
        }
    }
}

@Composable
private fun MarkFiller(goal: Goal, onDone: () -> Unit) {
    val ui = LocalUi.current
    val today = clock().today
    var day by remember { mutableStateOf(today) }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val target = goal.targetCount ?: 0

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Fill a circle") },
        text = {
            Column {
                Sub("${goal.title} · ${countText(goal) ?: ""}")
                Field("Day") {
                    FieldButton(if (day == today) "Today" else Days.short(day), modifier = Modifier.fillMaxWidth()) { picking = true }
                }
                Field("Note (optional)") {
                    OutlinedTextField(note, { if (it.length <= NOTE_MAX) note = it }, placeholder = { Text("Which one, where, how it went") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (err != null) Banner(err!!, BannerTone.Danger)
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                err = null
                busy = true
                ui.act(onError = { e ->
                    busy = false
                    err = if (e is ApiError && e.code == "target_reached") Errors.targetReached(target) else Errors.message(e, "Couldn’t fill it.")
                }) {
                    ui.repo.addGoalMark(goal.id, day.takeIf { it != today }, note.trim().ifEmpty { null })
                    val n = (goal.doneCount ?: 0) + 1
                    ui.say(if (n >= target) "All $target done." else "$n of $target.")
                    onDone()
                }
            }) { Text("Fill it") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
    if (picking) {
        DayPickerDialog(initial = day, max = today, onDismiss = { picking = false }) { d -> picking = false; day = d }
    }
}

@Composable
private fun MarkEditor(goal: Goal, mark: GoalMark, onDone: () -> Unit) {
    val ui = LocalUi.current
    var note by remember { mutableStateOf(mark.note ?: "") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val fail: (Throwable) -> Unit = { e -> busy = false; err = Errors.message(e, "Couldn’t save.") }

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Filled circle") },
        text = {
            Column {
                Sub("${goal.title} · filled on ${Days.short(mark.day)}")
                Field("Note") {
                    OutlinedTextField(note, { if (it.length <= NOTE_MAX) note = it }, placeholder = { Text("No note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    ui.act(ok = "Emptied.", onError = fail) { ui.repo.deleteGoalMark(goal.id, mark.id); onDone() }
                }) { Text("Empty this circle", color = Brain.c.danger, fontWeight = FontWeight.SemiBold) }
                if (err != null) Banner(err!!, BannerTone.Danger)
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                if (note.trim() == (mark.note ?: "")) { onDone(); return@Button }
                busy = true
                ui.act(ok = "Saved.", onError = fail) { ui.repo.updateGoalMark(goal.id, mark.id, note.trim()); onDone() }
            }) { Text("Save note") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}
