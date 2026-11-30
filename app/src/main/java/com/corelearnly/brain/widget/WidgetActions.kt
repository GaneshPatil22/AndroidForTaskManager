package com.corelearnly.brain.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.ItemUpdate
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.feature.commitments.OccurrenceView
import com.corelearnly.brain.feature.commitments.occurrenceRequest
import kotlinx.coroutines.launch

/*
 * Ticks from a widget are plain requests (BRIEF §4.13): shown at once, sent
 * now, never queued. On failure the tick is undone and the widget says why.
 * The request runs on the app's scope so the broadcast that carried the tap
 * returns at once.
 */

fun tickItem(id: String, done: Boolean) =
    actionRunCallback<TickItemAction>(actionParametersOf(WidgetKeys.id to id, WidgetKeys.done to done))

/** Always on the occurrence's own day: a carried row's `originalDay`, never today. */
fun tickOccurrence(kind: WidgetKind, view: OccurrenceView, done: Boolean) =
    occurrenceRequest(view, if (done) OccurrenceState.done else null).let { r ->
        actionRunCallback<TickOccurrenceAction>(
            actionParametersOf(WidgetKeys.kind to kind.name, WidgetKeys.id to r.id, WidgetKeys.day to r.day, WidgetKeys.done to done),
        )
    }

/** Done or reopened: only `status` is sent, never the type or `dueAt`. */
class TickItemAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[WidgetKeys.id] ?: return
        val status = if (parameters[WidgetKeys.done] == true) ItemStatus.done else ItemStatus.`open`
        val c = containerOf(context)
        WidgetStatus.problem(WidgetKind.Week, null)
        WidgetStatus.pend(id, status)
        WidgetSync.updateAll(context)
        c.scope.launch {
            try {
                c.repo.updateItem(id, ItemUpdate(status = status))
                c.repo.plan.await()
                c.repo.items.await()
            } catch (e: Throwable) {
                WidgetStatus.problem(WidgetKind.Week, WidgetStatus.message(e))
            } finally {
                WidgetStatus.unpend(id)
                WidgetSync.updateAll(context)
            }
        }
    }
}

/** Marks an occurrence done on its day, or clears it (state null). */
class TickOccurrenceAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val kind = parameters[WidgetKeys.kind]?.let { runCatching { WidgetKind.valueOf(it) }.getOrNull() } ?: return
        val id = parameters[WidgetKeys.id] ?: return
        val day = parameters[WidgetKeys.day] ?: return
        val state = if (parameters[WidgetKeys.done] == true) OccurrenceState.done else null
        val c = containerOf(context)
        val key = OccKey(id, day)
        WidgetStatus.problem(kind, null)
        WidgetStatus.pend(key, state)
        WidgetSync.updateAll(context)
        c.scope.launch {
            try {
                c.repo.setOccurrence(id, day, state)
                val (from, through) = monthRange(c.repo.clock.value.today)
                c.repo.occurrences(from, through).await()
                c.repo.plan.await()
            } catch (e: Throwable) {
                WidgetStatus.problem(kind, WidgetStatus.message(e))
            } finally {
                WidgetStatus.unpend(key)
                WidgetSync.updateAll(context)
            }
        }
    }
}

/** Tap on "Updated 10:42" or a problem: clear it and fetch again. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val kind = parameters[WidgetKeys.kind]?.let { runCatching { WidgetKind.valueOf(it) }.getOrNull() }
        if (kind != null) WidgetStatus.problem(kind, null)
        val c = containerOf(context)
        WidgetSync.updateAll(context)
        c.scope.launch {
            WidgetSync.refresh(c)
            WidgetSync.updateAll(context)
        }
    }
}
