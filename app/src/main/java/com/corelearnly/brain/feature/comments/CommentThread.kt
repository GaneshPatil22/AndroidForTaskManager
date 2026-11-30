package com.corelearnly.brain.feature.comments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.api.models.Comment
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.MAX_COMMENT_CHARS
import com.corelearnly.brain.outbox.CommentTarget
import com.corelearnly.brain.outbox.EntryState
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

/**
 * The user's own notes on an item, goal or commitment, oldest first. Brain
 * never reads them; they are never sent to a model. A new one goes through
 * the comment outbox, so it is not lost offline (BRIEF §4.10).
 */
@Composable
fun CommentThread(
    target: CommentTarget,
    title: String = "Comments",
    placeholder: String = "Add a note for yourself…",
    empty: String? = null,
    big: Boolean = false,
) {
    val ui = LocalUi.current
    val q = remember(target) { ui.repo.comments(target) }
    val list = q.collect()
    val outbox by ui.app.commentOutbox.entries.collectAsStateWithLifecycle()
    val shown = list.data ?: emptyList()
    val waiting = outbox.filter { it.payload.target == target && shown.none { c -> c.id == it.id } }
    val count = shown.size + waiting.size
    var text by rememberSaveable(target.key) { mutableStateOf("") }
    val tooLong = text.codePointCount(0, text.length) > MAX_COMMENT_CHARS

    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Brain.c.ink)
            if (count > 0) { Spacer(Modifier.width(8.dp)); Pill("$count") }
        }
        Sub("Only you see these. Brain never reads them.", Modifier.padding(bottom = 6.dp))
        if (list.error != null) QueryProblem(list.error, title.lowercase()) { q.refetch() }
        when {
            list.data == null && list.error == null && waiting.isEmpty() -> Skeleton(1)
            count > 0 -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (c in shown) CommentRow(c, target)
                for (p in waiting) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(p.payload.body, style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            if (p.state == EntryState.Rejected) {
                                Pill("Not saved: ${p.lastError ?: "refused"}", ChipTone.Danger)
                                TextButton(onClick = { ui.scope.launch { ui.app.commentOutbox.discard(p.id) } }) { Text("Discard") }
                            } else Sub("Saved on this device, sending…")
                        }
                    }
                }
            }
            empty != null -> Sub(empty, Modifier.padding(vertical = 6.dp))
        }
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            placeholder = { Text(placeholder) },
            minLines = if (big) 3 else 2,
            isError = tooLong,
            supportingText = if (tooLong) ({ Text("At most 2,000 characters.") }) else null,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
            Button(enabled = text.isNotBlank() && !tooLong, onClick = {
                val body = text.trim()
                text = ""
                ui.act("Couldn’t keep that comment.") {
                    ui.app.commentOutbox.enqueue(target, body)
                    ui.app.queued()
                }
            }) { Text("Add") }
        }
    }
}

@Composable
private fun CommentRow(c: Comment, target: CommentTarget) {
    val ui = LocalUi.current
    val clk = clock()
    var editing by remember { mutableStateOf(false) }
    var draft by remember(c.body) { mutableStateOf(c.body) }
    var confirming by remember { mutableStateOf(false) }
    val at = Days.parseInstant(c.createdAt)
    val whenText = at?.let {
        val day = Days.dayKey(it, clk.tz)
        val d = if (kotlin.math.abs(Days.between(day, clk.today)) <= 1) Days.relative(day, clk.today) else Days.short(day)
        "$d, ${it.atZone(Days.zone(clk.tz)).format(DateTimeFormatter.ofPattern("HH:mm"))}"
    } ?: ""

    if (editing) {
        Column(Modifier.padding(vertical = 6.dp)) {
            OutlinedTextField(draft, { draft = it }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { draft = c.body; editing = false }) { Text("Cancel") }
                Button(enabled = draft.isNotBlank() && draft.length <= MAX_COMMENT_CHARS, onClick = {
                    val body = draft.trim()
                    if (body == c.body) { editing = false; return@Button }
                    ui.act { ui.repo.updateComment(target, c.id, body); editing = false }
                }) { Text("Save") }
            }
        }
        return
    }
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(c.body, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sub(whenText + if (c.updatedAt != c.createdAt) " · edited" else "", Modifier.weight(1f))
            if (confirming) {
                TextButton(onClick = { ui.act { ui.repo.deleteComment(target, c.id) } }) { Text("Delete", color = Brain.c.danger, fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = { confirming = false }) { Text("Keep") }
            } else {
                IconButton(onClick = { editing = true }) { Icon(Icons.Outlined.Edit, "Edit comment", Modifier.size(18.dp), tint = Brain.c.muted) }
                IconButton(onClick = { confirming = true }) { Icon(Icons.Outlined.DeleteOutline, "Delete comment", Modifier.size(18.dp), tint = Brain.c.muted) }
            }
        }
    }
}
