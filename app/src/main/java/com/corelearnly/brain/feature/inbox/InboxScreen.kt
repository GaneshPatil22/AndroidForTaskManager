package com.corelearnly.brain.feature.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.api.models.Capture
import com.corelearnly.brain.api.models.CaptureStatus
import com.corelearnly.brain.api.models.Edge
import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.Labels
import com.corelearnly.brain.feature.items.itemMeta
import com.corelearnly.brain.feature.questions.InboxQuestions
import com.corelearnly.brain.outbox.EntryState
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.ChipTone
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.PageTitle
import com.corelearnly.brain.ui.components.Pill
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain
import kotlinx.coroutines.launch

/**
 * Everything you dumped, newest first, with what Brain made of it.
 * Captures are never edited or deleted. Suggested links and questions
 * appear only when there are some; there is no empty card for either.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen() {
    val ui = LocalUi.current
    val caps = ui.repo.captures.collect()
    val items = ui.repo.items.collect()
    val clk = clock()
    val byCapture = remember(items.data) { InboxLogic.byCapture(items.data ?: emptyList()) }
    val groups = remember(caps.data, clk.tz) { caps.data?.let { InboxLogic.groups(it, clk.tz) } }
    PullToRefreshBox(
        isRefreshing = caps.loading && caps.data != null,
        onRefresh = { ui.repo.captures.refetch(); ui.repo.items.refetch(); ui.repo.edges.refetch(); ui.repo.questions.refetch() },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                PageTitle("Inbox", "What you captured and what Brain made of it. Nothing here is ever lost.") {
                    Button(onClick = ui.openCapture) {
                        Icon(Icons.Filled.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Capture")
                    }
                }
            }
            item { OnThisDevice() }
            item { SuggestedLinks() }
            item { Column { InboxQuestions() } }
            when {
                caps.data == null && caps.error != null -> item { QueryProblem(caps.error, "your captures") { ui.repo.captures.refetch() } }
                groups == null -> item { Skeleton(4) }
                groups.isEmpty() -> item { EmptyText("Nothing captured yet. Tap Capture and dump what’s on your mind.") }
                else -> captureGroups(groups, byCapture, clk.today)
            }
            item { Spacer(Modifier.padding(48.dp)) }
        }
    }
}

private fun LazyListScope.captureGroups(groups: List<Pair<String, List<Capture>>>, byCapture: Map<String, Item>, today: String) {
    for ((day, rows) in groups) {
        item(key = "day:$day") {
            Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) { SectionHead(InboxLogic.dayHeading(day, today)) }
        }
        items(rows, key = { it.id }) { c ->
            Column { CaptureRow(c, byCapture[c.id]); HDivider() }
        }
    }
}

/** Captures still on this device: unsent, or refused by the server. */
@Composable
private fun OnThisDevice() {
    val ui = LocalUi.current
    val outbox = ui.app.captureOutbox
    val rows by outbox.entries.collectAsStateWithLifecycle()
    if (rows.isEmpty()) return
    BrainCard(Modifier.padding(bottom = 12.dp)) {
        SectionHead("On this device") {
            if (rows.any { it.state == EntryState.Pending }) TextButton(onClick = { outbox.retryNow() }) { Text("Send now") }
        }
        rows.forEachIndexed { i, r ->
            if (i > 0) HDivider()
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(r.payload.text, style = MaterialTheme.typography.bodyLarge, maxLines = 6)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (r.state == EntryState.Rejected) {
                        Sub(InboxLogic.outboxText(r), Modifier.weight(1f), color = Brain.c.danger)
                        TextButton(onClick = { ui.scope.launch { outbox.discard(r.id) } }) { Text("Discard") }
                    } else {
                        CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                        Spacer(Modifier.width(8.dp))
                        Sub(InboxLogic.outboxText(r))
                    }
                }
            }
        }
    }
}

/** Brain's suggested links. They count only once you confirm them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestedLinks() {
    val ui = LocalUi.current
    val edges = ui.repo.edges.collect().data ?: return
    val items = ui.repo.items.collect().data ?: return
    val byId = remember(items) { items.associateBy { it.id } }
    val rows = remember(edges, byId) { InboxLogic.suggestions(edges, byId.keys) }
    if (rows.isEmpty()) return
    val c = Brain.c
    BrainCard(Modifier.padding(bottom = 12.dp)) {
        SectionHead("Brain noticed", sub = "Links count only once you confirm them.")
        rows.forEachIndexed { i, e ->
            if (i > 0) HDivider()
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(byId[e.from]!!.title) }
                    withStyle(SpanStyle(color = c.muted)) { append(" ${InboxLogic.edgePhrase(e.kind)} ") }
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(byId[e.to]!!.title) }
                }, style = MaterialTheme.typography.bodyMedium)
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
                    Pill(Labels.confidenceWord(e.confidence), ChipTone.Guess, modifier = Modifier.align(Alignment.CenterVertically))
                    OutlinedButton(onClick = { confirm(ui, e) }) { Text("Confirm") }
                    TextButton(onClick = { ui.act("Couldn’t dismiss that.") { ui.repo.rejectEdge(e.id) } }) { Text("Dismiss") }
                }
            }
        }
    }
}

private fun confirm(ui: com.corelearnly.brain.ui.Ui, e: Edge) = ui.act { ui.repo.confirmEdge(e.id) }

@Composable
private fun CaptureRow(c: Capture, item: Item?) {
    val ui = LocalUi.current
    Column(
        Modifier.fillMaxWidth().let { m -> if (item != null) m.clickable { ui.openItem(item.id) } else m }.padding(vertical = 10.dp),
    ) {
        Text(c.text, style = MaterialTheme.typography.bodyLarge, color = Brain.c.ink)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                item != null -> Became(item)
                InboxLogic.pending(c) -> {
                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                    Spacer(Modifier.width(8.dp))
                    Sub(InboxLogic.statusText(c.status))
                }
                else -> Sub(InboxLogic.statusText(c.status), color = if (c.status == CaptureStatus.failed) Brain.c.proposal else Brain.c.muted)
            }
        }
    }
}

/** What the capture became: tap the row to open it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Became(item: Item) {
    val c = Brain.c
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(14.dp).align(Alignment.CenterVertically), tint = c.rank)
            Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = c.rankInk, modifier = Modifier.align(Alignment.CenterVertically))
            item.type.`value`?.let { Pill(Labels.TYPE[it]!!, modifier = Modifier.align(Alignment.CenterVertically)) }
        }
        itemMeta(item)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 2.dp)) }
    }
}
