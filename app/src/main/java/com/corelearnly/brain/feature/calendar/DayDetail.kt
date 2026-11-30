package com.corelearnly.brain.feature.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.core.collect
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.feature.commitments.OccurrenceRow
import com.corelearnly.brain.feature.items.ItemRow
import com.corelearnly.brain.feature.journal.JournalEditor
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.Routes
import com.corelearnly.brain.ui.components.EmptyText
import com.corelearnly.brain.ui.components.HDivider
import com.corelearnly.brain.ui.components.SectionHead
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

/** One day in full: its big task, every commitment, what's due, and the journal (website DayDetail). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailSheet(d: DayData, today: DayKey, onClose: () -> Unit) {
    val ui = LocalUi.current
    val items = ui.repo.items.collect().data
    val big = d.bigTask?.let { b -> items?.firstOrNull { it.id == b.itemId } }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Brain.c.bg) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) {
            item {
                Text(Days.long(d.day), style = MaterialTheme.typography.titleLarge, color = Brain.c.ink)
                Sub(Days.relative(d.day, today), Modifier.padding(top = 2.dp, bottom = 12.dp))
            }
            d.bigTask?.let { b ->
                item {
                    Section("Big task")
                    Text(
                        big?.title ?: "An item",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Brain.c.ink,
                        modifier = Modifier.fillMaxWidth().clickable(enabled = big != null) { ui.openItem(b.itemId) }.padding(vertical = 8.dp),
                    )
                    if (b.swapped) Sub("Swapped from Brain’s pick")
                }
            }
            item { Section("Committed") }
            if (d.occurrences.isEmpty()) item { EmptyText("Nothing scheduled.") }
            d.occurrences.forEachIndexed { i, o ->
                item(key = "o|${o.commitment.id}|${o.day}|${o.place}") {
                    if (i > 0) HDivider()
                    OccurrenceRow(o, today)
                }
            }
            if (d.due.isNotEmpty()) {
                item { Section("Due") }
                d.due.forEachIndexed { i, it ->
                    item(key = "d|${it.id}") { if (i > 0) HDivider(); ItemRow(it) }
                }
            }
            item {
                Section("Journal")
                if (d.day <= today) JournalEditor(d.day, d.journal, placeholder = "Three lines about this day.")
                else Column {
                    Sub("You can write once the day comes.")
                    TextButton(onClick = { onClose(); ui.navigate(Routes.JOURNAL) }) { Text("Journal") }
                }
            }
            item { Column(Modifier.padding(bottom = 24.dp)) {} }
        }
    }
}

@Composable
private fun Section(title: String) {
    Column(Modifier.padding(top = 16.dp, bottom = 2.dp)) { SectionHead(title) }
}
