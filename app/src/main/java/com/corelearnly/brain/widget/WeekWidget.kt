package com.corelearnly.brain.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.fillMaxSize
import com.corelearnly.brain.AppContainer
import com.corelearnly.brain.auth.AuthManager
import com.corelearnly.brain.feature.items.ageText

/**
 * This week: planned for today, the rest of the week (oldest first, with
 * the server's age), and the week's done tasks. Planned by you, so teal and
 * unnumbered, never mixed with Brain's ranking.
 */
class WeekWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = containerOf(context)
        provideContent { WeekContent(app) }
    }
}

class WeekWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); WidgetSync.placedChanged(context) }
    override fun onDisabled(context: Context) { super.onDisabled(context); WidgetSync.placedChanged(context) }
}

@Composable
private fun WeekContent(app: AppContainer) {
    val context = LocalContext.current
    val auth by app.auth.state.collectAsState()
    val prefs by app.device.prefs.collectAsState()
    val plan by app.repo.plan.state.collectAsState()
    val items by app.repo.items.state.collectAsState()
    val clock by app.repo.clock.collectAsState()
    val pending by WidgetStatus.items.collectAsState()
    val problems by WidgetStatus.problems.collectAsState()
    val signedIn = auth is AuthManager.State.SignedIn
    // What is held shows at once; a fresh copy follows.
    LaunchedEffect(signedIn) {
        if (signedIn) { app.repo.plan.ensureFresh(); app.repo.items.ensureFresh() }
    }
    val c = WColors(prefs.theme)
    val p = plan.data
    WidgetFrame(
        c, WidgetKind.Week,
        title = p?.let(::weekTitle) ?: "This week",
        status = if (auth == AuthManager.State.SignedOut) null else updatedText(plan.updatedAt, clock.tz, plan.error != null),
        problem = problems[WidgetKind.Week],
        adds = if (auth == AuthManager.State.SignedOut) null else quickAdd(context, voice = false) to quickAdd(context, voice = true),
    ) {
        when {
            auth == AuthManager.State.SignedOut -> SignedOut(c)
            p == null -> Message(c, if (plan.error != null) "Couldn’t reach Brain." else "Loading…", if (plan.error != null) "Tap to try again." else null, refresh(WidgetKind.Week))
            else -> {
                val rows = weekRows(p, items.data, pending)
                if (rows.empty) Message(c, "Nothing planned this week.", "Tap + to add something.")
                else LazyColumn(GlanceModifier.fillMaxSize()) {
                    if (rows.today.isNotEmpty()) {
                        item(rowId("h", "today")) { SectionLabel(c, "Today", c.schedInk) }
                        items(rows.today, { rowId("t", it.id) }) { TickRow(c, it.title, false, tickItem(it.id, done = true)) }
                    }
                    if (rows.week.isNotEmpty()) {
                        item(rowId("h", "week")) { SectionLabel(c, "This week") }
                        items(rows.week, { rowId("w", it.item.id) }) { t ->
                            TickRow(
                                c, t.item.title, false, tickItem(t.item.id, done = true),
                                sub = ageText(t.weeksOld), subColor = if (t.weeksOld >= 2) c.danger else c.proposal,
                            )
                        }
                    }
                    if (rows.done.isNotEmpty()) {
                        item(rowId("h", "done")) { SectionLabel(c, "Done") }
                        items(rows.done, { rowId("d", it.id) }) { TickRow(c, it.title, true, tickItem(it.id, done = false)) }
                    }
                }
            }
        }
    }
}
