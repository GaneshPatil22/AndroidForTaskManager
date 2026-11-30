package com.corelearnly.brain.feature.questions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.ItemType
import com.corelearnly.brain.api.models.Question
import com.corelearnly.brain.core.ApiError
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.Routes
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.prefs
import com.corelearnly.brain.ui.theme.Brain

/** The option's label. Options are the server's; an unfamiliar one shows as sent. */
private fun optionLabel(q: Question, o: String) =
    if (q.field == "type") ItemType.entries.firstOrNull { it.value == o }?.let { Labels.TYPE[it] } ?: o else o

/**
 * Brain's question (tier T3): asked when it can't tell what kind of thing a
 * capture is, rather than guessing. One tap answers; the answer is yours.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionCard(q: Question, onHide: (() -> Unit)? = null, more: Int = 0, compact: Boolean = false) {
    val ui = LocalUi.current
    val c = Brain.c
    fun pick(option: String) = ui.act(onError = { e ->
        when {
            e is ApiError && e.code == "already_answered" -> ui.say(Errors.message(e), "Edit item") { ui.openItem(q.itemId) }
            e is ApiError && e.status == 404 -> Unit
            else -> ui.say(Errors.message(e, "Couldn’t save the answer."))
        }
    }) {
        ui.repo.answerQuestion(q, option)
        ui.say("Saved as ${optionLabel(q, option).lowercase()}.")
    }
    BrainCard(container = c.proposalSoft, dashed = c.proposalLine, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(14.dp), tint = c.proposal)
            Spacer(Modifier.width(6.dp))
            Text("Brain has a question", color = c.proposal, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
            if (more > 0) TextButton(onClick = { ui.navigate(Routes.INBOX) }) { Text("+$more more", color = c.proposal) }
            Spacer(Modifier.weight(1f))
            if (onHide != null) IconButton(onClick = onHide, modifier = Modifier.size(32.dp)) { Icon(Icons.Outlined.Close, "Hide this question", tint = c.proposal) }
        }
        Text(q.prompt, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (o in q.options) OutlinedButton(onClick = { pick(o) }) { Text(optionLabel(q, o)) }
        }
        if (!compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Sub("Brain couldn’t tell, so it left this blank instead of guessing.", Modifier.weight(1f))
                TextButton(onClick = { ui.openItem(q.itemId) }) { Text("Open item") }
            }
        }
    }
}

/** Today: one question at a time, hideable on this device (hiding never answers one). */
@Composable
fun TodayQuestion() {
    val ui = LocalUi.current
    val qs = ui.repo.questions.collect().data ?: return
    if (prefs().questionsHidden || qs.isEmpty()) return
    QuestionCard(qs.first(), onHide = {
        ui.app.device.updatePrefs { it.copy(questionsHidden = true) }
        ui.say("Hidden on Today. Questions stay in the Inbox.", "Undo") { ui.app.device.updatePrefs { p -> p.copy(questionsHidden = false) } }
    }, more = qs.size - 1, compact = true)
}

/** Inbox: all of them, newest first, as the server sends them. */
@Composable
fun InboxQuestions() {
    val ui = LocalUi.current
    val qs = ui.repo.questions.collect().data
    if (qs.isNullOrEmpty()) return
    SectionHead("Brain asks", sub = "One tap each. Skip any; nothing waits on them.")
    Spacer(Modifier.padding(4.dp))
    for (q in qs) {
        QuestionCard(q)
        Spacer(Modifier.padding(4.dp))
    }
}
