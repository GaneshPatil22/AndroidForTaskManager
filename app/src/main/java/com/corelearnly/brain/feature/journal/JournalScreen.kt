package com.corelearnly.brain.feature.journal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.JournalEntry
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.BrainCard
import com.corelearnly.brain.ui.components.DayPickerDialog
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.PageTitle
import com.corelearnly.brain.ui.components.QueryProblem
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Skeleton
import com.corelearnly.brain.ui.theme.Brain

/**
 * One entry a day, newest first. Not an item: it never ranks or blocks.
 * Today's on top; earlier entries page back 90 days at a time; any past day
 * can be written for.
 */
@Composable
fun JournalScreen() {
    val today = clock().today
    var windows by rememberSaveable { mutableIntStateOf(1) }
    var other by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item { PageTitle("Journal", "A few lines a day. Only you read this.") }
        item(key = "today:$today") {
            BrainCard {
                Text(Days.long(today), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                DayEntry(today, "today’s entry")
            }
        }
        item {
            Column(Modifier.padding(top = 20.dp, bottom = 4.dp)) {
                SectionHead("Earlier") { TextButton(onClick = { picking = true }) { Text("Write for a day…") } }
            }
        }
        other?.let { d ->
            item(key = "other:$d") {
                BrainCard(Modifier.padding(bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Days.long(d), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { other = null }) { Text("Close") }
                    }
                    DayEntry(d, "that day’s entry") { other = null }
                }
            }
        }
        for (i in 0 until windows) {
            item(key = "window:$today:$i") { Window(today, i) }
        }
        item {
            OutlinedButton(onClick = { windows++ }, modifier = Modifier.padding(top = 16.dp)) { Text("Show earlier") }
        }
        item { Spacer(Modifier.padding(48.dp)) }
    }

    if (picking) {
        DayPickerDialog(
            initial = other ?: Days.addDays(today, -1), max = Days.addDays(today, -1), confirm = "Write",
            onDismiss = { picking = false },
            onPick = { d -> picking = false; other = d },
        )
    }
}

/** One day's editor: today's, or a day picked to write for. */
@Composable
private fun DayEntry(day: DayKey, what: String, onSaved: (() -> Unit)? = null) {
    val ui = LocalUi.current
    val q = remember(day) { ui.repo.journal(day, day) }
    val s = q.collect()
    when {
        s.data == null && s.error != null -> QueryProblem(s.error, what) { q.refetch() }
        s.data == null -> Skeleton(1)
        else -> JournalEditor(day, s.data!!.firstOrNull(), onSaved = onSaved)
    }
}

/** One 90-day window of earlier entries, newest first. */
@Composable
private fun Window(today: DayKey, i: Int) {
    val ui = LocalUi.current
    val (from, through) = JournalWindows.window(today, i)
    val q = remember(from, through) { ui.repo.journal(from, through) }
    val s = q.collect()
    val rows = s.data
    Column(Modifier.fillMaxWidth()) {
        when {
            rows == null && s.error != null -> QueryProblem(s.error, "the journal") { q.refetch() }
            rows == null -> Skeleton(3)
            rows.isEmpty() -> EmptyText("No entries between ${Days.short(from)} and ${Days.short(through)}.")
            else -> rows.asReversed().forEach { e -> key(e.day) { Entry(e); HDivider() } }
        }
    }
}

/** A past entry; tap it to edit. */
@Composable
private fun Entry(e: JournalEntry) {
    var editing by remember(e.day) { mutableStateOf(false) }
    val c = Brain.c
    val (day, year) = JournalWindows.heading(e.day)
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(day, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = c.ink)
            Spacer(Modifier.width(6.dp))
            Text(year, style = MaterialTheme.typography.labelSmall, color = c.faint)
        }
        if (editing) {
            Column(Modifier.padding(top = 6.dp)) {
                JournalEditor(e.day, e, onSaved = { editing = false })
                TextButton(onClick = { editing = false }) { Text("Close") }
            }
        } else {
            Text(
                e.body, style = MaterialTheme.typography.bodyMedium, color = c.ink,
                modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Edit") { editing = true }.padding(top = 4.dp),
            )
        }
    }
}
