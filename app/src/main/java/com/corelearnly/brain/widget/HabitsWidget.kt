package com.corelearnly.brain.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import com.corelearnly.brain.AppContainer
import com.corelearnly.brain.R
import com.corelearnly.brain.auth.AuthManager
import com.corelearnly.brain.domain.Days

/**
 * Habits: each habit with today's tick box and a dot for every day it falls
 * on this month (from the server's occurrences). Ticked today: "Done today".
 */
class HabitsWidget : GlanceAppWidget() {
    // The dot rows wrap to the widget's width.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = containerOf(context)
        provideContent { HabitsContent(app) }
    }
}

class HabitsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitsWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); WidgetSync.placedChanged(context) }
    override fun onDisabled(context: Context) { super.onDisabled(context); WidgetSync.placedChanged(context) }
}

@Composable
private fun HabitsContent(app: AppContainer) {
    val auth by app.auth.state.collectAsState()
    val prefs by app.device.prefs.collectAsState()
    val clock by app.repo.clock.collectAsState()
    val today = clock.today
    val (from, through) = monthRange(today)
    val occQuery = remember(from, through) { app.repo.occurrences(from, through) }
    val occ by occQuery.state.collectAsState()
    val commitments by app.repo.commitments.state.collectAsState()
    val pending by WidgetStatus.occurrences.collectAsState()
    val problems by WidgetStatus.problems.collectAsState()
    val signedIn = auth is AuthManager.State.SignedIn
    LaunchedEffect(signedIn, from) {
        if (signedIn) { occQuery.ensureFresh(); app.repo.commitments.ensureFresh() }
    }
    val c = WColors(prefs.theme)
    val month = Days.MONTHS[Days.parse(today).monthValue - 1]
    val o = occ.data
    val cs = commitments.data
    val failed = occ.error != null || commitments.error != null
    WidgetFrame(
        c, WidgetKind.Habits,
        title = "Habits · $month",
        status = if (auth == AuthManager.State.SignedOut) null else updatedText(minOf(occ.updatedAt, commitments.updatedAt), clock.tz, failed),
        problem = problems[WidgetKind.Habits],
    ) {
        when {
            auth == AuthManager.State.SignedOut -> SignedOut(c)
            o == null || cs == null -> Message(c, if (failed) "Couldn’t reach Brain." else "Loading…", if (failed) "Tap to try again." else null, refresh(WidgetKind.Habits))
            else -> {
                val rows = habitRows(cs, o, today, from, through, pending)
                // Tick box (40) + gap (8) + the frame's padding (28); each dot takes 12dp.
                val perLine = ((LocalSize.current.width.value - 76f) / 12f).toInt().coerceAtLeast(7)
                if (rows.empty) Message(c, "No habits this month.", "Add one under Commitments in the app.")
                else LazyColumn(GlanceModifier.fillMaxSize()) {
                    if (rows.open.isNotEmpty()) {
                        items(rows.open, { rowId("o", it.commitment.id) }) { HabitLine(c, it, perLine) }
                    }
                    if (rows.doneToday.isNotEmpty()) {
                        item(rowId("h", "done")) { SectionLabel(c, "Done today") }
                        items(rows.doneToday, { rowId("d", it.commitment.id) }) { HabitLine(c, it, perLine) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitLine(c: WColors, h: HabitRow, perLine: Int) {
    TickRow(
        c, h.commitment.title, h.doneToday,
        tick = h.today?.let { tickOccurrence(WidgetKind.Habits, it, done = !h.doneToday) },
        sub = if (h.today == null) "Not today" else null,
        subColor = c.faint,
        extra = { Dots(c, h.dots.map { it.second }, perLine) },
    )
}

/** This month's days, wrapped to the width; a Glance row holds at most 10 children, so each line is rows of 10. */
@Composable
private fun Dots(c: WColors, dots: List<Dot>, perLine: Int) {
    Column(GlanceModifier.padding(top = 3.dp, bottom = 2.dp)) {
        for (line in dots.chunked(perLine).take(10)) {
            Row {
                for (group in line.chunked(10).take(10)) {
                    Row { for (d in group) DotImage(c, d) }
                }
            }
        }
    }
}

@Composable
private fun DotImage(c: WColors, d: Dot) {
    val (res, color) = when (d) {
        Dot.Done -> R.drawable.widget_dot to c.sched
        Dot.Past -> R.drawable.widget_ring to c.faint
        Dot.Today -> R.drawable.widget_ring_today to c.sched
        Dot.Future -> R.drawable.widget_dot to c.line
    }
    Image(ImageProvider(res), contentDescription = null, modifier = GlanceModifier.size(12.dp).padding(1.5.dp), colorFilter = ColorFilter.tint(color))
}
