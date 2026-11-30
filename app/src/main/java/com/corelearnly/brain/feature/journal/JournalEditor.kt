package com.corelearnly.brain.feature.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.JournalEntry
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.ui.LocalUi

/**
 * One entry per day; three lines is plenty. Not an item: never ranked, no
 * status. Saving replaces the day's text; saving empty deletes it.
 */
@Composable
fun JournalEditor(day: DayKey, entry: JournalEntry?, placeholder: String? = null, onSaved: (() -> Unit)? = null) {
    val ui = LocalUi.current
    var body by remember(entry?.body, day) { mutableStateOf(entry?.body ?: "") }
    var busy by remember { mutableStateOf(false) }
    val dirty = body.trim() != (entry?.body ?: "").trim()
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = body, onValueChange = { if (it.length <= 2000) body = it },
            placeholder = { Text(placeholder ?: "Three lines about today. What happened, how it felt, one thing for tomorrow.") },
            minLines = 3, modifier = Modifier.fillMaxWidth(),
        )
        if (dirty) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                if (entry != null) TextButton(onClick = { body = entry.body }) { Text("Cancel") }
                Button(enabled = !busy, onClick = {
                    val text = body.trim()
                    if (text.isEmpty() && entry == null) return@Button
                    busy = true
                    ui.act("Couldn’t save the entry.", onError = { e -> busy = false; ui.say(com.corelearnly.brain.domain.Errors.message(e, "Couldn’t save the entry.")) }) {
                        ui.repo.writeJournal(day, text.ifEmpty { null })
                        busy = false
                        ui.say(if (text.isNotEmpty()) "Saved to your journal." else "Entry deleted.")
                        onSaved?.invoke()
                    }
                }) { Text(if (body.isNotBlank()) "Save" else "Delete entry") }
            }
        }
    }
}
