package com.corelearnly.brain.data

import com.corelearnly.brain.api.models.Item
import com.corelearnly.brain.domain.DayKey
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.outbox.OutboxDao
import com.corelearnly.brain.outbox.Planning
import com.corelearnly.brain.outbox.PlannedRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Things added with a plan (quick add, Plan tomorrow), waiting to become
 * items. There is no "create item" endpoint: everything enters as a capture
 * and Brain makes the item a moment later. The chosen day or week is kept
 * here by capture id, and sent as `plannedDay`/`plannedWeek` once the item
 * exists. Never `dueAt` (BRIEF §4.5): that would be a correction of a guess
 * Brain never made.
 */
class PlannedStore(private val dao: OutboxDao, private val scope: CoroutineScope) {
    val entries: StateFlow<List<PlannedRow>> = dao.planned().stateIn(scope, SharingStarted.Eagerly, emptyList())

    suspend fun add(captureId: String, day: DayKey?, week: String?, text: String, today: DayKey) =
        dao.putPlanned(PlannedRow(captureId, day, if (day != null) null else week, text, today))

    suspend fun done(captureId: String) = dao.deletePlanned(captureId)

    /** A capture that never became an item within two weeks is not waited for. */
    suspend fun prune(today: DayKey) = dao.prunePlanned(Days.addDays(today, -GIVE_UP_DAYS))

    companion object {
        const val GIVE_UP_DAYS = 14

        data class Change(val entry: PlannedRow, val item: Item, val planning: Planning)

        /** What to send for each entry whose item exists. An item already planned that way needs nothing. */
        fun changes(entries: List<PlannedRow>, items: List<Item>): List<Change> = entries.mapNotNull { e ->
            val item = items.firstOrNull { it.captureId == e.captureId } ?: return@mapNotNull null
            when {
                e.day != null -> if (item.plannedDay == e.day) null else Change(e, item, Planning(plannedDay = e.day))
                e.week != null -> if (item.plannedWeek == e.week) null else Change(e, item, Planning(plannedWeek = e.week))
                else -> null
            }
        }
    }

    /** Plans each waiting entry once its item exists (website PlannedRunner). */
    fun startRunner(repo: Repo) {
        val inFlight = mutableSetOf<String>()
        scope.launch {
            combine(entries, repo.items.state) { e, i -> e to (i.data ?: emptyList()) }.collect { (es, items) ->
                // Done entries: the item is already planned the way the entry wants.
                for (e in es) {
                    val item = items.firstOrNull { it.captureId == e.captureId } ?: continue
                    if ((e.day != null && item.plannedDay == e.day) || (e.day == null && e.week != null && item.plannedWeek == e.week)) done(e.captureId)
                }
                for (c in changes(es, items)) {
                    if (!inFlight.add(c.entry.captureId)) continue
                    scope.launch {
                        try {
                            repo.planItem(c.item.id, c.item.title, c.planning)
                            done(c.entry.captureId)
                        } finally {
                            inFlight.remove(c.entry.captureId)
                        }
                    }
                }
            }
        }
        scope.launch { repo.clock.collect { prune(it.today) } }
    }
}
