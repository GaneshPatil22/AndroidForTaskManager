package com.corelearnly.brain.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.corelearnly.brain.AppContainer
import com.corelearnly.brain.BrainApp
import com.corelearnly.brain.api.models.ItemStatus
import com.corelearnly.brain.api.models.OccurrenceState
import com.corelearnly.brain.core.ApiError
import com.corelearnly.brain.domain.Days
import com.corelearnly.brain.domain.Errors
import com.corelearnly.brain.notify.Notify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Which widget a message belongs to. */
enum class WidgetKind { Week, Habits, Rituals }

/**
 * What the widgets know beyond the server's data, in memory only: ticks on
 * their way (shown at once), and the last problem per widget. Ticks are
 * plain requests, never queued (BRIEF §4.13): on failure the tick is undone
 * and the problem shown.
 */
object WidgetStatus {
    private val _items = MutableStateFlow<Map<String, ItemStatus>>(emptyMap())
    val items: StateFlow<Map<String, ItemStatus>> = _items
    private val _occurrences = MutableStateFlow<Map<OccKey, OccurrenceState?>>(emptyMap())
    val occurrences: StateFlow<Map<OccKey, OccurrenceState?>> = _occurrences
    private val _problems = MutableStateFlow<Map<WidgetKind, String>>(emptyMap())
    val problems: StateFlow<Map<WidgetKind, String>> = _problems

    fun pend(id: String, s: ItemStatus) = _items.update { it + (id to s) }
    fun unpend(id: String) = _items.update { it - id }
    fun pend(k: OccKey, s: OccurrenceState?) = _occurrences.update { it + (k to s) }
    fun unpend(k: OccKey) = _occurrences.update { it - k }
    fun problem(kind: WidgetKind, text: String?) = _problems.update { if (text == null) it - kind else it + (kind to text) }

    /** One line: offline is the common case. */
    fun message(e: Throwable): String =
        if (e is ApiError && e.kind == ApiError.Kind.Unavailable && e.status == 0) "Couldn’t reach Brain — try again."
        else Errors.message(e)
}

/**
 * Keeps the widgets current: redraws when the app's data changes, every 30
 * minutes (WorkManager) and at the user's midnight. Started once from
 * AppContainer; does nothing while no widget is on the home screen.
 */
object WidgetSync {
    private val placed = MutableStateFlow(false)
    private val receivers = listOf(WeekWidgetReceiver::class.java, HabitsWidgetReceiver::class.java, RitualsWidgetReceiver::class.java)

    fun anyPlaced(context: Context): Boolean = runCatching {
        val m = AppWidgetManager.getInstance(context)
        receivers.any { m.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
    }.getOrDefault(false)

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start(c: AppContainer) {
        placedChanged(c.context)
        c.scope.launch {
            placed.flatMapLatest { on ->
                if (!on) emptyFlow()
                else {
                    val repo = c.repo
                    // This month's occurrences are observed, so a tick in the app refetches them.
                    val occ = repo.clock.map { monthRange(it.today) }.distinctUntilChanged()
                        .flatMapLatest { (from, through) -> repo.occurrences(from, through).state.map { it.data } }
                    // Only real changes: a refetch that brings the same data redraws nothing.
                    merge(
                        repo.plan.state.map { it.data to (it.error != null) }.distinctUntilChanged(),
                        repo.items.state.map { it.data }.distinctUntilChanged(),
                        repo.commitments.state.map { it.data }.distinctUntilChanged(),
                        occ.distinctUntilChanged(),
                        repo.clock.map { it.today }.distinctUntilChanged(),
                        c.auth.state,
                        c.device.prefs.map { it.theme }.distinctUntilChanged(),
                    ).map { Any() }
                }
            }.debounce(800).collect { updateAll(c.context) }
        }
    }

    /** A widget was added or removed: start or stop the background work. */
    fun placedChanged(context: Context) {
        val on = anyPlaced(context)
        placed.value = on
        if (on) {
            WidgetWorker.schedule(context)
            armMidnight(context)
        } else {
            WidgetWorker.cancel(context)
            Notify.cancelAlarm(context, midnightIntent(context))
        }
    }

    suspend fun updateAll(context: Context) {
        runCatching { WeekWidget().updateAll(context) }
        runCatching { HabitsWidget().updateAll(context) }
        runCatching { RitualsWidget().updateAll(context) }
    }

    /** Fetches what the widgets show. Keeps the old copy on failure. */
    suspend fun refresh(c: AppContainer) {
        if (c.auth.token() == null) return
        withTimeoutOrNull(60_000) {
            val (from, through) = monthRange(c.repo.clock.value.today)
            c.repo.plan.await()
            c.repo.items.await()
            c.repo.commitments.await()
            c.repo.occurrences(from, through).await()
        }
    }

    /** One minute past the user's next midnight, so the clock has rolled over. */
    fun armMidnight(context: Context) {
        val c = (context.applicationContext as? BrainApp)?.containerOrNull
        val tz = c?.repo?.timezone() ?: java.time.ZoneId.systemDefault().id
        val tomorrow = Days.addDays(Days.today(tz), 1)
        Notify.alarmAt(context, Days.instantAt(tomorrow, 0, 1, tz).toEpochMilli(), midnightIntent(context))
    }

    private fun midnightIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, MidnightReceiver::class.java).setAction(MidnightReceiver.ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** The user's day rolled over: redraw, fetch the new day, arm the next one. */
class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val pending = goAsync()
        val c = (context.applicationContext as BrainApp).container
        c.scope.launch {
            try {
                WidgetSync.updateAll(context)
                WidgetWorker.refreshNow(context)
                WidgetSync.armMidnight(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.corelearnly.brain.WIDGET_MIDNIGHT"
    }
}

/** Every 30 minutes with a network (and once at midnight): fetch, then redraw. */
class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!WidgetSync.anyPlaced(applicationContext)) return Result.success()
        val c = (applicationContext as BrainApp).container
        WidgetSync.refresh(c)
        WidgetSync.updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "brain-widgets"
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<WidgetWorker>(30, TimeUnit.MINUTES).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun refreshNow(context: Context) {
            val req = OneTimeWorkRequestBuilder<WidgetWorker>().setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniqueWork("$PERIODIC-now", ExistingWorkPolicy.REPLACE, req)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
    }
}
