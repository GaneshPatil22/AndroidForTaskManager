package com.corelearnly.brain.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.corelearnly.brain.ui.theme.Brain

/** A labelled field, with an optional "who decided" chip beside the label. */
@Composable
fun Field(label: String, modifier: Modifier = Modifier, who: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = Brain.c.muted)
            if (who != null) { Spacer(Modifier.width(8.dp)); who() }
        }
        content()
    }
}

/** A select: shows the current choice, opens a menu of options. */
@Composable
fun <T> Select(
    value: T?,
    options: List<T>,
    label: (T) -> String,
    placeholder: String = "Choose…",
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onChange: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().clip(shape).border(1.dp, Brain.c.lineStrong, shape)
                .clickable(enabled = enabled) { open = true }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value?.let(label) ?: placeholder, color = if (value == null || !enabled) Brain.c.muted else Brain.c.ink, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, null, tint = Brain.c.muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (o in options) {
                DropdownMenuItem(
                    text = { Text(label(o), fontWeight = if (o == value) FontWeight.Bold else null) },
                    onClick = { open = false; onChange(o) },
                )
            }
        }
    }
}

/** A field-like button (date, time): shows text, does something on tap. */
@Composable
fun FieldButton(text: String, placeholder: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Text(
        text,
        color = if (placeholder) Brain.c.muted else Brain.c.ink,
        modifier = modifier.clip(shape).border(1.dp, Brain.c.lineStrong, shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
    )
}
