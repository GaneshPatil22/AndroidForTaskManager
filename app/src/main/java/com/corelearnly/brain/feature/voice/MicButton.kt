package com.corelearnly.brain.feature.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.ui.components.Banner
import com.corelearnly.brain.ui.components.BannerTone
import com.corelearnly.brain.ui.theme.Brain

/** The mic: soft indigo when idle, soft red with a stop square while listening. */
@Composable
fun MicButton(voice: VoiceState, modifier: Modifier = Modifier) {
    val c = Brain.c
    FilledTonalIconButton(
        onClick = { voice.toggle() },
        enabled = !voice.tidying,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (voice.listening) c.dangerSoft else c.rankSoft,
            contentColor = if (voice.listening) c.danger else c.rankInk,
        ),
        modifier = modifier,
    ) {
        Icon(if (voice.listening) Icons.Filled.Stop else Icons.Filled.Mic, if (voice.listening) "Stop listening" else "Speak")
    }
}

/** What the mic is doing, under the text box: live words, tidying, or a problem. */
@Composable
fun VoiceStatus(voice: VoiceState) {
    val c = Brain.c
    when {
        voice.listening -> Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(c.surface2).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.layout.Box(Modifier.size(8.dp).clip(CircleShape).background(c.danger))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Listening… tap stop when you’re done", style = MaterialTheme.typography.labelMedium, color = c.muted)
                val live = listOf(voice.heard, voice.partial).filter(String::isNotBlank).joinToString(" ")
                if (live.isNotBlank()) Text(live, style = MaterialTheme.typography.bodyMedium, color = c.ink)
            }
        }
        voice.tidying -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Tidying on this phone…", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        voice.error != null -> Banner(voice.error!!, BannerTone.Warn, modifier = Modifier.padding(top = 8.dp))
    }
}
