package com.corelearnly.brain.feature.commitments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corelearnly.brain.api.models.CommitmentKind
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.DayPickerDialog
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.SchedBox
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

fun kindIcon(k: CommitmentKind): ImageVector = when (k) {
    CommitmentKind.habit -> Icons.Outlined.Repeat
    CommitmentKind.ritual -> Icons.Outlined.AutoMode
    CommitmentKind.payment -> Icons.Outlined.AccountBalanceWallet
    CommitmentKind.block -> Icons.Outlined.Schedule
}

/**
 * One scheduled commitment on one day. A checkbox, never a rank: decided
 * once, by you. No "missed" here; a day left alone becomes a miss once it
 * passes, and the review is where that shows.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OccurrenceRow(o: OccurrenceView, today: DayKey, compact: Boolean = false) {
    val ui = LocalUi.current
    val c = Brain.c
    val cm = o.commitment
    var moving by remember { mutableStateOf(false) }
    val movedIn = o.place != o.day && !o.carried
    val movedAway = o.state == OccurrenceState.moved && !movedIn
    val done = o.state == OccurrenceState.done
    val skipped = o.state == OccurrenceState.skipped
    val future = o.place > today
    val quiet = movedAway || skipped

    fun run(state: OccurrenceState?, movedTo: DayKey? = null, msg: String? = null) {
        val r = occurrenceRequest(o, state, movedTo)
        ui.act(ok = msg) { ui.repo.setOccurrence(r.id, r.day, r.state, r.movedTo) }
    }
    // Undoing "done" on something moved here keeps it here.
    val toggle = { if (done) { if (movedIn) run(OccurrenceState.moved, o.place) else run(null) } else run(OccurrenceState.done) }

    Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 6.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
        SchedBox(checked = done, enabled = !future && !quiet, onClick = toggle)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    cm.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (done || quiet) c.muted else c.ink,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (cm.note != null) { Spacer(Modifier.width(6.dp)); Pill(cm.note!!) }
            }
            if (!compact) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center, modifier = Modifier.padding(top = 2.dp)) {
                    Icon(kindIcon(cm.kind), null, Modifier.size(14.dp).align(Alignment.CenterVertically), tint = c.muted)
                    if (cm.minutes > 0) Sub(Days.fmtMinutes(cm.minutes))
                    if (o.carried) Text(lateText(o), fontSize = 12.sp, color = c.danger, fontWeight = FontWeight.SemiBold)
                    if (cm.kind == CommitmentKind.habit && cm.streak > 1) Sub("${cm.streak}-day streak")
                    if (movedIn) Sub("moved from ${Days.short(o.day)}")
                    if (movedAway && o.movedTo != null) Sub("moved to ${Days.short(o.movedTo)}")
                    if (skipped) Sub("skipped")
                }
            }
        }
        when {
            quiet -> TextButton(onClick = { run(null, msg = "Back on.") }) { Text("Undo") }
            !done && !compact -> IconButton(onClick = { moving = true }) { Icon(Icons.Outlined.MoreHoriz, "Move or skip: ${cm.title}", tint = c.muted) }
        }
    }

    if (moving) MoveDialog(o, today, onDismiss = { moving = false }) { state, to ->
        moving = false
        run(
            state, to,
            if (state == OccurrenceState.skipped) {
                if (o.carried) "Let go. The ${Days.short(o.day)} one won’t follow you any more." else "Skipped for this day. No debt carries over."
            } else "Moved to ${Days.short(to!!)}.",
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveDialog(o: OccurrenceView, today: DayKey, onDismiss: () -> Unit, onPick: (OccurrenceState, DayKey?) -> Unit) {
    val base = if (o.place > today) o.place else today
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(o.commitment.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (o.carried) "This one was due ${Days.short(o.day)}. Unpaid payments and missed rituals follow you for 15 days, then wait in the Archive. Skipping it lets it go; moving it gives it a new day."
                    else "Skipping or moving one day changes nothing else. A missed day only resets a streak; the weekly review is where patterns show.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onPick(OccurrenceState.moved, Days.addDays(base, 1)) }) { Text("Move to tomorrow") }
                    OutlinedButton(onClick = { onPick(OccurrenceState.skipped, null) }) { Text(if (o.carried) "Let it go" else "Skip this day") }
                    OutlinedButton(onClick = { picking = true }) { Text("Move to a day…") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    if (picking) {
        DayPickerDialog(initial = Days.addDays(base, 1), min = today, confirm = "Move", onDismiss = { picking = false }) { d ->
            picking = false
            if (d != o.day) onPick(OccurrenceState.moved, d)
        }
    }
}
