package com.corelearnly.brain.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.corelearnly.brain.AppContainer
import com.corelearnly.brain.BrainApp
import com.corelearnly.brain.api.models.Commitment
import com.corelearnly.brain.api.models.Occurrence
import com.corelearnly.brain.auth.AuthManager
import com.corelearnly.brain.core.BrainJson
import com.corelearnly.brain.data.ReminderPrefs
import com.corelearnly.brain.domain.Days
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import java.time.Instant
import java.util.concurrent.TimeUnit

/** The server's occurrences and commitments the reminders were last built from. */
@Serializable
data class ReminderInputs(val tz: String, val occurrences: List<Occurrence>, val commitments: List<Commitment>)

/**
 * What the alarms need with the app closed, read synchronously: a copy of
 * the reminder prefs, the last inputs, which alarms are armed, and which
 * reminders were shown (also kept in DeviceStore via `markShown`).
 */
class ReminderStore(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("brain-notify", Context.MODE_PRIVATE)
    private val strings = ListSerializer(String.serializer())

    var prefs: ReminderPrefs
        get() = sp.getString("prefs", null)?.let { runCatching { BrainJson.decodeFromString(ReminderPrefs.serializer(), it) }.getOrNull() } ?: ReminderPrefs()
        set(v) = sp.edit { putString("prefs", BrainJson.encodeToString(ReminderPrefs.serializer(), v)) }

    var inputs: ReminderInputs?
        get() = sp.getString("inputs", null)?.let { runCatching { BrainJson.decodeFromString(ReminderInputs.serializer(), it) }.getOrNull() }
        set(v) = sp.edit { if (v == null) remove("inputs") else putString("inputs", BrainJson.encodeToString(ReminderInputs.serializer(), v)) }

    var armed: List<String>
        get() = list("armed")
        set(v) = sp.edit { putString("armed", BrainJson.encodeToString(strings, v)) }

    val shown: Set<String> get() = list("shown").toSet()
    fun markShown(ids: List<String>) = sp.edit { putString("shown", BrainJson.encodeToString(strings, (list("shown") + ids).takeLast(200))) }

    /** Whether the app already asked for notifications by itself (a timer started). */
    var askedPermission: Boolean
        get() = sp.getBoolean("askedPermission", false)
        set(v) = sp.edit { putBoolean("askedPermission", v) }

    private fun list(key: String): List<String> =
        sp.getString(key, null)?.let { runCatching { BrainJson.decodeFromString(strings, it) }.getOrNull() } ?: emptyList()
}

/** Turns the stored inputs into alarms; shows what is already due today. */
object ReminderScheduler {
    @Synchronized
    fun apply(context: Context, now: Instant = Instant.now()) {
        val store = ReminderStore(context)
        for (id in store.armed) Notify.cancelAlarm(context, fireIntent(context, id, null))
        store.armed = emptyList()
        val prefs = store.prefs
        val inputs = store.inputs
        if (!prefs.enabled || inputs == null) return
        val today = Days.today(inputs.tz, now)
        val list = buildReminders(today, inputs.occurrences, inputs.commitments, prefs)
        val plan = ReminderTiming.plan(list, inputs.tz, now, store.shown)
        for (r in plan.showNow) show(context, r)
        for ((r, at) in plan.arm) Notify.alarmAt(context, at, fireIntent(context, r.id, r))
        store.armed = plan.arm.map { it.first.id }
    }

    /** Shows a reminder once. */
    fun show(context: Context, r: Reminder) {
        val store = ReminderStore(context)
        val device = (context.applicationContext as? BrainApp)?.containerOrNull?.device
        if (r.id in store.shown || device?.remindersShown?.value?.contains(r.id) == true) return
        store.markShown(listOf(r.id))
        device?.markShown(listOf(r.id))
        post(context, r.id, r.title, r.body)
    }

    fun post(context: Context, tag: String, title: String, body: String) {
        Notify.post(context, NOTIFICATION_ID, NotificationCompat.Builder(context, Notify.CH_REMINDERS)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(Notify.openApp(context, NOTIFICATION_ID))
            .build(), tag)
    }

    /** Each reminder is its own alarm, told apart by its data URI. */
    private fun fireIntent(context: Context, id: String, r: Reminder?): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .setData(("brain-reminder://r/" + Uri.encode(id)).toUri())
        if (r != null) i.putExtra(ReminderReceiver.EXTRA_REMINDER, BrainJson.encodeToString(Reminder.serializer(), r))
        return PendingIntent.getBroadcast(context, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private const val NOTIFICATION_ID = 2100
}

/** A reminder's alarm went off. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val json = intent.getStringExtra(EXTRA_REMINDER) ?: return
        val r = runCatching { BrainJson.decodeFromString(Reminder.serializer(), json) }.getOrNull() ?: return
        ReminderScheduler.show(context, r)
        ReminderStore(context).let { s -> s.armed = s.armed - r.id }
    }

    companion object {
        const val ACTION_FIRE = "com.corelearnly.brain.REMINDER"
        const val EXTRA_REMINDER = "reminder"
    }
}

/** Alarms don't survive a restart: arm them again (the app's start re-arms timers too). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        ReminderScheduler.apply(context)
        ReminderWorker.schedule(context)
    }
}

/** Once a day, with a network: refetch the next week's occurrences and re-arm. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as BrainApp).container
        if (!ReminderStore(applicationContext).prefs.enabled || c.auth.token() == null) return Result.success()
        ReminderSync.refresh(c)
        ReminderScheduler.apply(applicationContext)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("brain-reminders", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

/**
 * While the app runs: keeps the reminders in step with the prefs, the
 * user's day and timezone, and the server's occurrences and commitments.
 */
object ReminderSync {
    /** Fetches what the reminders are built from. Keeps the old copy on failure. */
    suspend fun refresh(c: AppContainer): Boolean {
        val tz = c.repo.me.await()?.timezone ?: return false
        val today = Days.today(tz)
        val occ = c.repo.occurrences(today, Days.addDays(today, HORIZON_DAYS))
        val o = occ.await().takeIf { occ.state.value.error == null } ?: return false
        val cs = c.repo.commitments.await() ?: return false
        ReminderStore(c.context).inputs = ReminderInputs(tz, o, cs)
        return true
    }

    fun start(c: AppContainer) {
        val store = ReminderStore(c.context)
        val signedIn = c.auth.state.map {
            when (it) {
                is AuthManager.State.SignedIn -> true
                AuthManager.State.SignedOut -> false
                AuthManager.State.Loading -> null
            }
        }.distinctUntilChanged()
        val day = c.repo.clock.map { it.today to it.tz }.distinctUntilChanged()
        val prefs = c.device.prefs.map { it.reminders }.distinctUntilChanged()
        c.scope.launch {
            combine(prefs, day, signedIn) { p, d, s -> Triple(p, d, s) }.collectLatest { (p, d, s) ->
                if (s == null) return@collectLatest
                store.prefs = p
                if (!s) store.inputs = null
                if (!s || !p.enabled) {
                    ReminderScheduler.apply(c.context)
                    return@collectLatest
                }
                val (today, tz) = d
                val occ = c.repo.occurrences(today, Days.addDays(today, HORIZON_DAYS))
                occ.ensureFresh()
                c.repo.commitments.ensureFresh()
                // Observing keeps them fresh: a ticked or edited commitment rebuilds the reminders.
                combine(occ.state, c.repo.commitments.state) { o, cs -> o.data to cs.data }.collect { (o, cs) ->
                    if (o != null && cs != null) store.inputs = ReminderInputs(tz, o, cs)
                    ReminderScheduler.apply(c.context)
                }
            }
        }
    }
}
