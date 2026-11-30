package com.corelearnly.brain.feature.week

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.api.models.CaptureSource
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.MAX_CAPTURE_CHARS
import com.corelearnly.brain.domain.WeekKey
import com.corelearnly.brain.domain.Weeks
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.components.Select
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

/**
 * One row: type, Add. The new thing is planned into `week` (or onto `day`)
 * without another tap. It still enters as a capture, the only way in; the
 * planned runner sends the week or day once Brain has made the item. The
 * type is never set here (that would be a correction of a guess Brain never
 * made), and neither is `dueAt`.
 */
@Composable
fun QuickAdd(
    week: WeekKey,
    today: DayKey,
    days: Boolean = false,
    fixedDay: DayKey? = null,
    placeholder: String = "Book train tickets",
) {
    val ui = LocalUi.current
    var text by remember { mutableStateOf("") }
    var day by remember { mutableStateOf<DayKey?>(null) }
    var saving by remember { mutableStateOf(false) }
    val planned by ui.app.planned.entries.collectAsStateWithLifecycle()
    val weekDays = Weeks.days(week)
    val waiting = planned.filter { e ->
        if (fixedDay != null) e.day == fixedDay else e.week == week || (e.day != null && e.day in weekDays)
    }
    val open = weekDays.filter { it >= today }

    fun add() {
        val t = text.trim()
        if (t.isEmpty() || saving) return
        saving = true
        val target = fixedDay ?: day
        ui.act(onError = { saving = false; ui.say("Couldn’t keep that on this device.") }) {
            val entry = ui.app.captureOutbox.enqueue(t, CaptureSource.text)
            ui.app.planned.add(entry.id, target, if (target == null) week else null, t, today)
            ui.app.queued()
            text = ""
            saving = false
            ui.say(
                when {
                    fixedDay != null && fixedDay == Days.addDays(today, 1) -> "Added for tomorrow."
                    target != null -> "Added for ${Days.D3[Days.weekday(target)]} ${Days.dayOfMonth(target)}."
                    else -> "Added to the week."
                },
            )
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text, onValueChange = { if (it.length <= MAX_CAPTURE_CHARS) text = it },
                placeholder = { Text(placeholder) }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(enabled = text.isNotBlank() && !saving, onClick = { add() }) {
                Icon(Icons.Filled.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Add")
            }
        }
        if (days && fixedDay == null && open.isNotEmpty()) {
            Select(
                day, listOf<DayKey?>(null) + open,
                { d -> if (d == null) "Any day" else if (d == today) "Today" else "${Days.D3[Days.weekday(d)]} ${Days.dayOfMonth(d)}" },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) { day = it }
        }
        for (w in waiting) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = Brain.c.sched)
                Spacer(Modifier.width(8.dp))
                Text(w.text, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Sub("Brain is organising this…")
            }
        }
    }
}
