package com.corelearnly.brain.feature.capture

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.api.models.CaptureSource
import com.corelearnly.brain.domain.MAX_CAPTURE_CHARS
import com.corelearnly.brain.domain.Split
import com.corelearnly.brain.feature.voice.MicButton
import com.corelearnly.brain.feature.voice.VoiceStatus
import com.corelearnly.brain.feature.voice.rememberVoice
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.theme.Brain

private const val DRAFT = "capture-draft"
private fun drafts(ctx: Context) = ctx.getSharedPreferences("brain-capture", Context.MODE_PRIVATE)

/**
 * The front door. Takes a long dump: paste a whole list, or think out loud.
 * Every capture reaches the device's outbox before the network, so it works
 * offline and nothing typed here is lost. The unsent draft is kept too.
 * A shared page is always one capture (BRIEF §4.2).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureSheet(initial: String?, source: CaptureSource, autoListen: Boolean = false, onClose: () -> Unit) {
    val ui = LocalUi.current
    val ctx = LocalContext.current
    val shared = source == CaptureSource.share
    var text by remember { mutableStateOf(initial ?: drafts(ctx).getString(DRAFT, "") ?: "") }
    var split by remember { mutableStateOf(!shared) }
    var saving by remember { mutableStateOf(false) }
    fun keepDraft(v: String) {
        if (shared) return
        drafts(ctx).edit().apply { if (v.isEmpty()) remove(DRAFT) else putString(DRAFT, v) }.apply()
    }
    var spoke by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    // Spoken text is added to the box, tidied, for the user to review and edit.
    val voice = rememberVoice { said ->
        spoke = true
        split = true
        text = listOf(text.trimEnd(), said).filter { it.isNotBlank() }.joinToString("\n")
        keepDraft(text)
    }
    LaunchedEffect(Unit) { if (autoListen) voice.start() else runCatching { focus.requestFocus() } }

    val lines = Split.lines(text)
    val splitting = split && Split.canSplit(text)
    val parts = if (splitting) lines else listOfNotNull(text.trim().takeIf { it.isNotEmpty() })
    val tooLong = parts.any { it.codePointCount(0, it.length) > MAX_CAPTURE_CHARS }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Brain.c.bg) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding()) {
            Text(if (shared) "Share into Brain" else "Capture", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.padding(4.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; keepDraft(it) },
                placeholder = { Text("Dump anything. One thought or a whole list:\ncall CA about advance tax kal\nrent 22k on the 4th\nidea: reels on graph algorithms") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 360.dp).focusRequester(focus),
            )
            VoiceStatus(voice)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (Split.canSplit(text)) {
                    Checkbox(split, { split = it })
                    Text("One capture per line (${lines.size})", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                } else Sub("Saved on this device first, so it works offline.", Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                if (!shared) { MicButton(voice); Spacer(Modifier.width(8.dp)) }
                Button(enabled = parts.isNotEmpty() && !tooLong && !saving, onClick = {
                    saving = true
                    ui.act(onError = { saving = false; ui.say("Couldn’t keep that on this device.") }) {
                        // In order, so captures keep the order they were written in.
                        for (p in parts) ui.app.captureOutbox.enqueue(p, if (spoke && source == CaptureSource.text) CaptureSource.voice else source)
                        ui.app.queued()
                        keepDraft("")
                        text = ""
                        ui.say(if (parts.size == 1) "Captured. Brain is organising it." else "Captured ${parts.size} things. Brain is organising them.")
                        onClose()
                    }
                }) { Text(if (parts.size > 1) "Capture ${parts.size}" else "Capture") }
            }
            if (tooLong) Banner("One capture can be at most 20,000 characters. Split it up.", BannerTone.Danger)
        }
    }
}
