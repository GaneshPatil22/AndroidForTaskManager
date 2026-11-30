package com.corelearnly.brain.feature.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corelearnly.brain.data.Countdown
import com.corelearnly.brain.data.TimerMode
import com.corelearnly.brain.data.TimerState
import com.corelearnly.brain.notify.TimerNotifier
import com.corelearnly.brain.notify.TimerText
import com.corelearnly.brain.ui.LocalUi
import com.corelearnly.brain.ui.clock
import com.corelearnly.brain.ui.components.Sub
import com.corelearnly.brain.ui.prefs
import com.corelearnly.brain.ui.theme.Brain
import kotlinx.coroutines.delay

/**
 * Focus, break and quick timers, on this device only (website
 * features/timer/Timer.tsx). They run in parallel; the tabs only choose
 * which one you look at.
 */

/** "mm:ss". */
fun clockText(sec: Int): String = "%02d:%02d".format(sec / 60, sec % 60)

private val TAB = mapOf(TimerMode.Focus to "Focus 25", TimerMode.Break to "Break 5", TimerMode.Quick to "Quick")
private val PRESETS = listOf(5, 10, 15, 30, 45)

/** Countdowns started and not finished: running, or paused part-way. */
fun activeTimers(s: TimerState): List<TimerMode> =
    TimerMode.entries.filter { s[it].running || s[it].leftSec < s[it].totalSec }

/** Epoch ms, ticking every second while `on`. */
@Composable
private fun rememberNow(on: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(on) {
        while (on) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
        now = System.currentTimeMillis()
    }
    return now
}

private val Tnum = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerSheet(onClose: () -> Unit) {
    val ui = LocalUi.current
    val s by ui.app.device.timers.collectAsStateWithLifecycle()
    val now = rememberNow(s.running().isNotEmpty())
    val mode = s.viewMode
    val c = s[mode]
    val left = c.secondsLeft(now)
    val today = clock().today
    val focused = s.focusMinutes[today] ?: 0

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Brain.c.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Timers", style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())

            // Every timer you started, each with its own clock and controls.
            val active = activeTimers(s)
            if (active.isNotEmpty()) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (m in active) TimerRow(m, s[m], now, selected = m == mode)
            }

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TimerMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = m == mode, onClick = { ui.app.timers.view(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, TimerMode.entries.size),
                        icon = {},
                    ) {
                        val run = s[m].running
                        Text(TAB.getValue(m) + if (run) " " + clockText(s[m].secondsLeft(now)) else "", maxLines = 1, style = Tnum)
                    }
                }
            }

            Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { if (c.totalSec > 0) left.toFloat() / c.totalSec else 0f },
                    modifier = Modifier.size(200.dp), strokeWidth = 8.dp,
                    color = Brain.c.rank, trackColor = Brain.c.line,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 160.dp)) {
                    Text(clockText(left), style = MaterialTheme.typography.displayMedium.merge(Tnum), fontWeight = FontWeight.Bold)
                    Text(c.label, color = Brain.c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { if (c.running) ui.app.timers.pause(mode) else ui.app.timers.start(mode) },
                    colors = ButtonDefaults.buttonColors(containerColor = Brain.c.rank, contentColor = Brain.c.onFill),
                ) {
                    Icon(if (c.running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (c.running) "Pause" else if (left < c.totalSec) "Resume" else "Start")
                }
                OutlinedButton(onClick = { ui.app.timers.reset(mode) }) { Text("Reset") }
            }

            Sub("${if (focused > 0) "$focused min" else "No"} focus today · on this device", Modifier.fillMaxWidth().padding(horizontal = 8.dp))
            if (mode == TimerMode.Quick) QuickSetup(s.quick)
        }
    }
}

@Composable
private fun TimerRow(m: TimerMode, c: Countdown, now: Long, selected: Boolean) {
    val ui = LocalUi.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (selected) Brain.c.rankSoft else Brain.c.surface)
            .clickable { ui.app.timers.view(m) }.padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(clockText(c.secondsLeft(now)), fontWeight = FontWeight.Bold, style = Tnum, color = if (c.running) Brain.c.ink else Brain.c.muted)
        Spacer(Modifier.width(10.dp))
        Text(c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), color = if (c.running) Brain.c.ink else Brain.c.muted)
        IconButton(onClick = { if (c.running) ui.app.timers.pause(m) else ui.app.timers.start(m) }) {
            Icon(if (c.running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "${if (c.running) "Pause" else "Resume"} ${c.label}")
        }
        IconButton(onClick = { ui.app.timers.reset(m) }) { Icon(Icons.Outlined.Close, "Stop ${c.label}") }
    }
}

@Composable
private fun QuickSetup(q: Countdown) {
    val ui = LocalUi.current
    val locked = q.running
    var label by remember { mutableStateOf(if (q.label == "Quick timer") "" else q.label) }
    var minutes by remember { mutableStateOf((q.totalSec / 60).toString()) }
    fun apply(l: String, m: String) = ui.app.timers.setQuick(l, m.toIntOrNull() ?: 1)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                label, { label = it; apply(it, minutes) }, enabled = !locked, singleLine = true,
                placeholder = { Text("Turn off the gas") }, label = { Text("Label") }, modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                minutes, { v -> minutes = v.filter(Char::isDigit).take(3); if (minutes.isNotEmpty()) apply(label, minutes) },
                enabled = !locked, singleLine = true, label = { Text("Minutes") }, modifier = Modifier.width(100.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        if (locked) Sub("Running. Pause or reset it to change it.")
        else LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(PRESETS) { m ->
                FilterChip(selected = q.totalSec == m * 60, onClick = { minutes = "$m"; apply(label, "$m") }, label = { Text("$m min") })
            }
        }
    }
}

/**
 * The top bar's timer: while any runs, the soonest-ending one's label and
 * countdown, every second. With the timer on in Settings and nothing
 * running, just the timer icon, so the sheet is one tap away. Also ends
 * timers on time while the app is open (the alarm does it when closed).
 */
@Composable
fun TimerPill() {
    val ui = LocalUi.current
    val context = LocalContext.current
    val s by ui.app.device.timers.collectAsStateWithLifecycle()
    val running = s.running()
    val now = rememberNow(running.isNotEmpty())

    LaunchedEffect(now, running.size) {
        if (running.any { s[it].secondsLeft(now) == 0 }) {
            val done = ui.app.timers.completeDue()
            TimerNotifier.finished(context, done)
            done.forEach { ui.say(TimerText.toast(it)) }
        }
    }

    val first = running.firstOrNull()
    if (first == null) {
        if (prefs().timer) IconButton(onClick = ui.openTimers) { Icon(Icons.Outlined.Timer, "Open timers", tint = Brain.c.muted) }
        return
    }
    val c = s[first]
    Row(
        Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).background(Brain.c.rankSoft)
            .clickable(onClick = ui.openTimers).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Timer, null, Modifier.size(16.dp), tint = Brain.c.rankInk)
        Spacer(Modifier.width(6.dp))
        Text(clockText(c.secondsLeft(now)), fontWeight = FontWeight.Bold, color = Brain.c.rankInk, style = Tnum)
        Spacer(Modifier.width(6.dp))
        Text(c.label, color = Brain.c.rankInk, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp), style = MaterialTheme.typography.bodySmall)
    }
}
