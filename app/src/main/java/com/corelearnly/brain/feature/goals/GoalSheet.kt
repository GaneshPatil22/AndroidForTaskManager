package com.corelearnly.brain.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.Goal
import com.corelearnly.brain.api.models.GoalStatus
import com.corelearnly.brain.api.models.GoalUpdate
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.domain.Periods
import com.corelearnly.brain.feature.comments.CommentThread
import com.corelearnly.brain.outbox.CommentTarget
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.components.Field
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.Select
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

/** A new goal (`goal` null, preset period) or an existing one with its comment thread. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalSheet(goal: Goal?, goals: List<Goal>, preset: GoalDraft?, onClose: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = state, containerColor = Brain.c.bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(if (goal == null) "New goal" else "Edit goal", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            GoalForm(goal, goals, preset ?: GoalDraft(), onClose)
            if (goal != null) {
                Spacer(Modifier.padding(8.dp))
                HDivider()
                CommentThread(CommentTarget(goalId = goal.id))
            }
        }
    }
}

@Composable
private fun GoalForm(goal: Goal?, goals: List<Goal>, preset: GoalDraft, onDone: () -> Unit) {
    val ui = LocalUi.current
    val today = clock().today
    var d by remember { mutableStateOf(if (goal != null) GoalDraft.of(goal) else preset.copy(period = preset.period ?: Periods.monthOf(today))) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val parents = GoalTree.parentOptions(goals, d.period, goal?.id)
    val fail: (Throwable) -> Unit = { e -> busy = false; err = Errors.message(e, "Couldn’t save.") }

    fun status(s: GoalStatus, msg: String) {
        val g = goal ?: return
        busy = true
        ui.act(ok = msg, onError = fail) { ui.repo.updateGoal(g.id, GoalUpdate(status = s)); onDone() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Field("Goal") {
            OutlinedTextField(
                d.title, { if (it.length <= 500) d = d.copy(title = it) },
                placeholder = { Text("Start the iOS contract job hunt") }, modifier = Modifier.fillMaxWidth(),
            )
        }
        Field("For") {
            val options = GoalTree.periodOptions(today, goal?.period) + ""
            Select(d.period ?: "", options, { if (it.isEmpty()) "No period (open-ended)" else Periods.label(it) }) {
                d = d.copy(period = it.ifEmpty { null }, parentId = null)
            }
        }
        if (parents.isNotEmpty()) {
            Field("Rolls up into") {
                Select(d.parentId ?: "", listOf("") + parents.map { it.id }, { id -> if (id.isEmpty()) "Nothing" else parents.firstOrNull { it.id == id }?.title ?: "A goal" }) {
                    d = d.copy(parentId = it.ifEmpty { null })
                }
            }
        }
        CountFields(d, done = goal?.doneCount) { d = it }
        if (err != null) Banner(err!!, BannerTone.Danger)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (goal != null && goal.status == GoalStatus.active) {
                TextButton(enabled = !busy, onClick = { status(GoalStatus.abandoned, "Let go. It no longer counts.") }) { Text("Let it go", color = Brain.c.muted) }
            } else if (goal != null) {
                TextButton(enabled = !busy, onClick = { status(GoalStatus.active, "Reopened.") }) { Text("Reopen") }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDone) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            if (goal == null) {
                Button(enabled = d.canCreate && !busy, onClick = {
                    val n = d.toNew() ?: return@Button
                    err = null
                    busy = true
                    ui.act(ok = "Goal set.", onError = fail) { ui.repo.createGoal(n); onDone() }
                }) { Text("Set goal") }
            } else {
                Button(enabled = !busy && !d.targetBad, onClick = {
                    val u = d.changes(goal) ?: return@Button
                    if (u == GoalUpdate()) { onDone(); return@Button }
                    err = null
                    busy = true
                    ui.act(ok = "Saved.", onError = fail) { ui.repo.updateGoal(goal.id, u); onDone() }
                }) { Text("Save") }
            }
        }
    }
}

/**
 * "Count it": opt-in. A count goal has circles to fill (6 reels, 12 runs).
 * It counts things, never money, so the field is a plain whole number.
 */
@Composable
private fun CountFields(d: GoalDraft, done: Int?, onChange: (GoalDraft) -> Unit) {
    Column(Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(d.count, { onChange(d.copy(count = it, target = d.target.ifEmpty { "6" })) })
            Text("Count it", style = MaterialTheme.typography.bodyLarge)
            Sub(" · fill a circle each time")
        }
        if (d.count) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
                OutlinedTextField(
                    d.target, { v -> if (v.length <= 4 && v.all(Char::isDigit)) onChange(d.copy(target = v)) },
                    singleLine = true, isError = d.targetBad,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(100.dp),
                )
                Spacer(Modifier.width(10.dp))
                Sub("times" + if (done != null && done > 0) " · $done filled" else "")
            }
            if (d.targetBad) Sub("A whole number from 1 to 1,000.", Modifier.padding(start = 12.dp, top = 4.dp), color = Brain.c.danger)
        }
    }
}
