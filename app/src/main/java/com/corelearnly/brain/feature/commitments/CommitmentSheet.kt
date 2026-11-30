package com.corelearnly.brain.feature.commitments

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corelearnly.brain.api.models.Category
import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.CommitmentUpdate
import com.corelearnly.brain.api.models.GoalStatus
import com.corelearnly.brain.api.models.Rule
import com.corelearnly.brain.api.models.Weekday
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.feature.comments.CommentThread
import com.corelearnly.brain.outbox.CommentTarget
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.components.DayPickerDialog
import com.corelearnly.brain.ui.components.Field
import com.corelearnly.brain.ui.components.FieldButton
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.Select
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

/** New (`c` null) or edit, with the comment thread under an existing one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitmentSheet(c: Commitment?, onClose: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = state, containerColor = Brain.c.bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(if (c == null) "New commitment" else "Edit commitment", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            CommitmentForm(c, onClose)
            if (c != null) {
                Spacer(Modifier.height(16.dp))
                HDivider()
                CommentThread(CommentTarget(commitmentId = c.id))
            }
        }
    }
}

private enum class DatePick { Start, End }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommitmentForm(c: Commitment?, onDone: () -> Unit) {
    val ui = LocalUi.current
    val today = clock().today
    val goals = ui.repo.goals.collect().data ?: emptyList()
    var d by remember { mutableStateOf(c?.let(CommitmentDraft::of) ?: CommitmentDraft(startOn = today)) }
    var more by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<DatePick?>(null) }
    val activeGoals = goals.filter { it.status == GoalStatus.active || it.id == c?.goalId }
    val fail: (Throwable) -> Unit = { e -> busy = false; err = Errors.message(e, "Couldn’t save.") }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Field("What") {
            OutlinedTextField(d.title, { if (it.length <= 200) d = d.copy(title = it) }, placeholder = { Text("Read 10 pages") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Field("Kind") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in CommitmentKind.entries) {
                    FilterChip(selected = d.kind == k, onClick = { d = d.copy(kind = k) }, label = { Text(Labels.KIND[k]!!) },
                        leadingIcon = { Icon(kindIcon(k), null, Modifier.size(16.dp)) })
                }
            }
            Sub(Labels.KIND_HINT[d.kind]!!)
        }
        Field("When") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Select(d.ruleKind, Rule.Kind.entries, { Labels.RULE[it]!! }) { d = d.copy(ruleKind = it) }
                when (d.ruleKind) {
                    Rule.Kind.monthlyOnDay -> Select(d.day, (1..31).toList(), { Days.ordinal(it) + if (it >= 29) " (or the last day)" else "" }) { d = d.copy(day = it) }
                    Rule.Kind.monthlyOnNthWeekday, Rule.Kind.quarterlyOnNthWeekday -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Select(d.n, (1..5).toList(), { NTH[it - 1] }, modifier = Modifier.weight(1f)) { d = d.copy(n = it) }
                        Select(d.weekday, Labels.WEEKDAYS_SUN_FIRST, { Labels.WEEKDAY[it]!! }, modifier = Modifier.weight(1f)) { d = d.copy(weekday = it) }
                    }
                    Rule.Kind.weeklyOn -> Select(d.weekday, Labels.WEEKDAYS_SUN_FIRST, { Labels.WEEKDAY[it]!! }) { d = d.copy(weekday = it) }
                    Rule.Kind.weeklyOnDays -> WeekdayPicker(d.weekdays) { d = d.copy(weekdays = it) }
                    Rule.Kind.daily -> {}
                }
                if (d.ruleKind == Rule.Kind.quarterlyOnNthWeekday) Sub("In January, April, July and October.")
                if ((d.ruleKind == Rule.Kind.monthlyOnNthWeekday || d.ruleKind == Rule.Kind.quarterlyOnNthWeekday) && d.n == 5) Sub("Months without a fifth one are skipped.")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Takes (minutes)", Modifier.weight(1f)) {
                OutlinedTextField(d.minutes, { v -> if (v.length <= 4 && v.all(Char::isDigit)) d = d.copy(minutes = v) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            }
            Field("Note", Modifier.weight(1f)) {
                // Just text: "22k" is never parsed or added up.
                OutlinedTextField(d.note, { if (it.length <= 200) d = d.copy(note = it) }, singleLine = true,
                    placeholder = { Text(if (d.kind == CommitmentKind.payment) "22k" else "Optional") }, modifier = Modifier.fillMaxWidth())
            }
        }

        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { more = !more }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("More: goal, category, start and end", color = Brain.c.muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(if (more) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Brain.c.muted)
        }
        if (more) {
            Field("Serves goal") {
                Select(d.goalId ?: "", listOf("") + activeGoals.map { it.id }, { id ->
                    if (id.isEmpty()) "None" else activeGoals.firstOrNull { it.id == id }?.let { g -> g.title + (g.periodText?.let { " · $it" } ?: "") } ?: "A goal"
                }) { d = d.copy(goalId = it.ifEmpty { null }) }
            }
            Field("Category") {
                Select<Category?>(d.category, listOf<Category?>(null) + Category.entries, { it?.let { k -> Labels.CATEGORY[k] } ?: "None" }, placeholder = "None") { d = d.copy(category = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Starts", Modifier.weight(1f)) {
                    FieldButton(Days.short(d.startOn), modifier = Modifier.fillMaxWidth()) { picking = DatePick.Start }
                }
                Field("Ends (optional)", Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FieldButton(d.endOn?.let(Days::short) ?: "No end", placeholder = d.endOn == null, modifier = Modifier.weight(1f)) { picking = DatePick.End }
                        if (d.endOn != null) IconButton(onClick = { d = d.copy(endOn = null) }) { Icon(Icons.Outlined.Close, "Remove the end date", tint = Brain.c.muted) }
                    }
                }
            }
        }

        if (err != null) Banner(err!!, BannerTone.Danger, modifier = Modifier.padding(top = 8.dp))

        if (c != null && confirmDelete) {
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(Brain.c.dangerSoft).padding(12.dp)) {
                Text("Ends it today. Past days stay in your reviews.", color = Brain.c.danger, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { confirmDelete = false }) { Text("Keep it") }
                    Button(
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Brain.c.danger, contentColor = Brain.c.onFill),
                        onClick = {
                            busy = true
                            ui.act(ok = "Deleted. Its history stays in your reviews.", onError = fail) { ui.repo.deleteCommitment(c.id); onDone() }
                        },
                    ) { Text("Delete") }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (c != null && !confirmDelete) {
                TextButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp), tint = Brain.c.muted); Spacer(Modifier.width(4.dp)); Text("Delete", color = Brain.c.muted)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDone) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button(enabled = d.canSave && !busy, onClick = {
                err = null
                if (c == null) {
                    busy = true
                    ui.act(ok = "Committed. It shows up on its days.", onError = fail) { ui.repo.createCommitment(d.toNew()); onDone() }
                } else {
                    val u = d.changes(c)
                    if (u == CommitmentUpdate()) { onDone(); return@Button }
                    busy = true
                    ui.act(ok = "Saved.", onError = fail) { ui.repo.updateCommitment(c.id, u); onDone() }
                }
            }) { Text(if (c == null) "Commit" else "Save") }
        }
    }

    picking?.let { which ->
        val start = which == DatePick.Start
        DayPickerDialog(
            initial = if (start) d.startOn else d.endOn ?: maxOf(d.startOn, today),
            min = if (start) null else d.startOn,
            onDismiss = { picking = null },
        ) { day: DayKey ->
            picking = null
            d = if (start) d.copy(startOn = day) else d.copy(endOn = day)
        }
    }
}

/** Seven toggles, Monday first, with shortcuts for the common shapes. Sends only the set. */
@Composable
private fun WeekdayPicker(value: Set<Weekday>, onChange: (Set<Weekday>) -> Unit) {
    val c = Brain.c
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (w in Labels.WEEKDAYS_MON_FIRST) {
                val on = w in value
                val shape = RoundedCornerShape(10.dp)
                var m = Modifier.weight(1f).height(40.dp).clip(shape)
                m = if (on) m.background(c.sched) else m.border(1.dp, c.lineStrong, shape)
                Box(
                    m.clickable(role = Role.Checkbox) { onChange(if (on) value - w else value + w) }
                        .semantics { selected = on; contentDescription = Labels.WEEKDAY[w]!! },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(Labels.WEEKDAY[w]!!.take(3), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) c.onFill else c.ink)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = value == WORKDAYS.toSet(), onClick = { onChange(WORKDAYS.toSet()) }, label = { Text("Weekdays") })
            FilterChip(selected = value == WEEKEND.toSet(), onClick = { onChange(WEEKEND.toSet()) }, label = { Text("Weekends") })
        }
        if (value.isEmpty()) Sub("Pick at least one day.", color = c.danger)
    }
}
