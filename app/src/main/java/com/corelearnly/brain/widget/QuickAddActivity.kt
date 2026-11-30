package com.corelearnly.brain.widget

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.AppContainer
import com.corelearnly.brain.BrainApp
import com.corelearnly.brain.MainActivity
import com.corelearnly.brain.api.models.CaptureSource
import com.corelearnly.brain.auth.AuthManager
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.MAX_CAPTURE_CHARS
import com.corelearnly.brain.domain.Split
import com.corelearnly.brain.feature.voice.MicButton
import com.corelearnly.brain.feature.voice.VoiceStatus
import com.corelearnly.brain.feature.voice.rememberVoice
import com.corelearnly.brain.ui.components.DayPickerDialog
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain
import com.corelearnly.brain.ui.theme.BrainTheme
import kotlinx.coroutines.launch

/**
 * The widgets' quick add: a small pop-up over the home screen. It does
 * exactly what the Week screen's QuickAdd does: a capture (the only way in),
 * plus a planned entry with the chosen day or this week, sent by the planned
 * runner once Brain has made the item. Never a type, never `dueAt`. Only
 * writes to the device, so it works offline.
 */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = (application as BrainApp).container
        val startVoice = savedInstanceState == null && intent.getBooleanExtra(EXTRA_START_VOICE, false)
        setContent {
            val prefs by app.device.prefs.collectAsStateWithLifecycle()
            val auth by app.auth.state.collectAsStateWithLifecycle()
            BrainTheme(prefs.theme) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() }
                        .systemBarsPadding().imePadding().padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp), color = Brain.c.bg,
                        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            when (auth) {
                                AuthManager.State.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                                AuthManager.State.SignedOut -> SignedOutCard()
                                is AuthManager.State.SignedIn -> QuickAddForm(app, startVoice)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SignedOutCard() {
        Text("Sign in to Brain", style = MaterialTheme.typography.titleLarge)
        Sub("Open the app to sign in, then add from here.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { finish() }) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                startActivity(Intent(this@QuickAddActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }) { Text("Open Brain") }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun QuickAddForm(app: AppContainer, startVoice: Boolean) {
        val clock by app.repo.clock.collectAsStateWithLifecycle()
        val today = clock.today
        var text by rememberSaveable { mutableStateOf("") }
        var spoke by rememberSaveable { mutableStateOf(false) }
        var choice by remember { mutableStateOf<DayChoice>(DayChoice.AnyDay) }
        var picking by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val focus = remember { FocusRequester() }
        // Spoken words land in the box, tidied, for the user to review.
        val voice = rememberVoice { said ->
            spoke = true
            text = listOf(text.trimEnd(), said).filter { it.isNotBlank() }.joinToString("\n")
        }
        LaunchedEffect(Unit) { if (startVoice) voice.start() else runCatching { focus.requestFocus() } }

        // A spoken or typed list becomes one task per line, each planned the same way.
        val parts = if (Split.canSplit(text)) Split.lines(text) else listOfNotNull(text.trim().takeIf { it.isNotEmpty() })
        val tooLong = parts.any { it.codePointCount(0, it.length) > MAX_CAPTURE_CHARS }

        fun add() {
            if (parts.isEmpty() || tooLong || saving) return
            saving = true
            val (day, week) = quickAddTarget(choice, today)
            scope.launch {
                try {
                    for (p in parts) {
                        val entry = app.captureOutbox.enqueue(p, if (spoke) CaptureSource.voice else CaptureSource.text)
                        app.planned.add(entry.id, day, week, p, today)
                    }
                    app.queued()
                    val where = if (day == null) "this week" else whenLabel(day, today).let { if (it == "Today" || it == "Tomorrow") it.lowercase() else it }
                    Toast.makeText(this@QuickAddActivity, if (parts.size == 1) "Added for $where." else "Added ${parts.size} for $where.", Toast.LENGTH_SHORT).show()
                    finish()
                } catch (e: Exception) {
                    saving = false
                    Toast.makeText(this@QuickAddActivity, "Couldn’t keep that on this device.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        Text("Add to your week", style = MaterialTheme.typography.titleLarge)
        Sub("Planned by you. Saved on this phone first, so it works offline.", Modifier.padding(top = 2.dp, bottom = 10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text("Book train tickets") },
            minLines = 2, maxLines = 6,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        VoiceStatus(voice)
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val picked = (choice as? DayChoice.Picked)?.day
            DayChip("Any day this week", choice == DayChoice.AnyDay) { choice = DayChoice.AnyDay }
            DayChip("Today", choice == DayChoice.Today) { choice = DayChoice.Today }
            DayChip("Tomorrow", choice == DayChoice.Tomorrow) { choice = DayChoice.Tomorrow }
            DayChip(picked?.let { Days.short(it) } ?: "Pick a day…", picked != null) { picking = true }
        }
        if (parts.size > 1) Sub("${parts.size} tasks, one per line.", Modifier.padding(top = 4.dp))
        if (tooLong) Sub("One task can be at most 20,000 characters.", Modifier.padding(top = 4.dp), color = Brain.c.danger)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            MicButton(voice)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { finish() }) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button(enabled = parts.isNotEmpty() && !tooLong && !saving && !voice.listening && !voice.tidying, onClick = { add() }) {
                Text(if (parts.size > 1) "Add ${parts.size}" else "Add")
            }
        }
        if (picking) {
            DayPickerDialog(
                initial = (choice as? DayChoice.Picked)?.day ?: today,
                min = today, max = quickAddMaxDay(today),
                onDismiss = { picking = false },
            ) { d: DayKey ->
                choice = when (d) {
                    today -> DayChoice.Today
                    Days.addDays(today, 1) -> DayChoice.Tomorrow
                    else -> DayChoice.Picked(d)
                }
                picking = false
            }
        }
    }

    @Composable
    private fun DayChip(label: String, selected: Boolean, onClick: () -> Unit) {
        FilterChip(
            selected = selected, onClick = onClick, label = { Text(label) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = Brain.c.schedSoft, selectedLabelColor = Brain.c.schedInk,
            ),
        )
    }

    companion object {
        const val ACTION_ADD = "com.corelearnly.brain.WIDGET_ADD"
        const val ACTION_SPEAK = "com.corelearnly.brain.WIDGET_SPEAK"
        /** Open with the mic already listening. */
        const val EXTRA_START_VOICE = "start_voice"
    }
}
