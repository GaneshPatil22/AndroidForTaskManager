package com.corelearnly.brain.widget

import com.corelearnly.brain.api.models.CommitmentKind

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.fillMaxSize
import com.corelearnly.brain.AppContainer
import com.corelearnly.brain.auth.AuthManager

/**
 * Rituals & payments: what is still owed (an earlier day's first, marked on
 * that day), what is coming up this month by date, and what is done. A note
 * like "22k" is shown as written, never added up.
 */
class RitualsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = containerOf(context)
        provideContent { RitualsContent(app) }
    }
}

class RitualsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RitualsWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); WidgetSync.placedChanged(context) }
    override fun onDisabled(context: Context) { super.onDisabled(context); WidgetSync.placedChanged(context) }
}

@Composable
private fun RitualsContent(app: AppContainer) {
    val auth by app.auth.state.collectAsState()
    val prefs by app.device.prefs.collectAsState()
    val clock by app.repo.clock.collectAsState()
    val today = clock.today
    val (from, through) = monthRange(today)
    val occQuery = remember(from, through) { app.repo.occurrences(from, through) }
    val occ by occQuery.state.collectAsState()
    val plan by app.repo.plan.state.collectAsState()
    val commitments by app.repo.commitments.state.collectAsState()
    val pending by WidgetStatus.occurrences.collectAsState()
    val problems by WidgetStatus.problems.collectAsState()
    val signedIn = auth is AuthManager.State.SignedIn
    LaunchedEffect(signedIn, from) {
        if (signedIn) { occQuery.ensureFresh(); app.repo.plan.ensureFresh(); app.repo.commitments.ensureFresh() }
    }
    val c = WColors(prefs.theme)
    val o = occ.data
    val cs = commitments.data
    val failed = occ.error != null || plan.error != null
    WidgetFrame(
        c, WidgetKind.Rituals,
        title = "Rituals & payments",
        status = if (auth == AuthManager.State.SignedOut) null else updatedText(minOf(occ.updatedAt, plan.updatedAt), clock.tz, failed),
        problem = problems[WidgetKind.Rituals],
    ) {
        when {
            auth == AuthManager.State.SignedOut -> SignedOut(c)
            (o == null || cs == null) && plan.data == null ->
                Message(c, if (failed) "Couldn’t reach Brain." else "Loading…", if (failed) "Tap to try again." else null, refresh(WidgetKind.Rituals))
            else -> {
                val rows = ritualRows(plan.data, cs.orEmpty(), o.orEmpty(), today, pending)
                if (rows.empty) Message(c, "Nothing due this month.")
                else LazyColumn(GlanceModifier.fillMaxSize()) {
                    if (rows.today.isNotEmpty()) {
                        item(rowId("h", "today")) { SectionLabel(c, "Today", c.schedInk) }
                        items(rows.today, { rowId("t", it.view.commitment.id + it.view.day) }) { r -> DueLine(c, r, checked = false, subColor = c.schedInk) }
                    }
                    if (rows.all.isNotEmpty()) {
                        item(rowId("h", "all")) { SectionLabel(c, "This month") }
                        items(rows.all, { rowId("a", it.view.commitment.id + it.view.day) }) { r ->
                            DueLine(c, r, checked = false, subColor = if (r.view.carried) c.danger else c.muted)
                        }
                    }
                    if (rows.done.isNotEmpty()) {
                        item(rowId("h", "done")) { SectionLabel(c, "Done") }
                        items(rows.done, { rowId("d", it.view.commitment.id + it.view.day) }) { r -> DueLine(c, r, checked = true, subColor = c.faint) }
                    }
                }
            }
        }
    }
}

/** "Rent" over "4 days late · 22k": the note is plain text. */
@Composable
private fun DueLine(c: WColors, r: DueRow, checked: Boolean, subColor: androidx.glance.unit.ColorProvider) {
    val note = r.view.commitment.note?.takeIf { it.isNotBlank() }
    TickRow(
        c, r.view.commitment.title, checked,
        tick = tickOccurrence(WidgetKind.Rituals, r.view, done = !checked),
        sub = listOfNotNull(if (r.view.commitment.kind == CommitmentKind.payment) "Payment" else "Ritual", r.whenText, note).joinToString(" · "),
        subColor = subColor,
    )
}
