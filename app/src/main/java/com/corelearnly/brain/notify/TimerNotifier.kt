package com.corelearnly.brain.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.corelearnly.brain.BrainApp
import com.corelearnly.brain.data.TimerLogic
import com.corelearnly.brain.data.TimerMode
import com.corelearnly.brain.data.TimerState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What a finished timer says, in the app and in its notification (website Timer.tsx). */
object TimerText {
    data class Done(val title: String, val body: String)

    fun done(f: TimerLogic.Finished): Done = when (f.mode) {
        TimerMode.Focus -> Done("Focus session done", "Take 5 minutes. Your break is ready.")
        TimerMode.Break -> Done("Break over", "Ready when you are.")
        TimerMode.Quick -> Done("${f.label}: time is up.", "${f.minutes} min timer finished.")
    }

    /** The in-app sentence. */
    fun toast(f: TimerLogic.Finished): String = when (f.mode) {
        TimerMode.Focus -> "Focus session done. Take 5 minutes."
        TimerMode.Break -> "Break over. Ready when you are."
        TimerMode.Quick -> "${f.label}: time is up."
    }

    /** Which countdowns need an alarm, and when. Pure. */
    fun alarms(s: TimerState): Map<TimerMode, Long> =
        TimerMode.entries.mapNotNull { m -> s[m].endsAt?.let { m to it } }.toMap()
}

/**
 * Keeps Android in step with the timers: one ongoing notification per running
 * countdown (a chronometer counting down to its end, with Pause), and an
 * alarm at its end so it finishes with the app closed.
 */
object TimerNotifier {
    private const val ONGOING_ID = 1100
    private const val DONE_ID = 1200
    private const val ALARM_RC = 1300
    private const val PAUSE_RC = 1400

    @Synchronized
    fun sync(context: Context, s: TimerState) {
        val due = TimerText.alarms(s)
        for (m in TimerMode.entries) {
            val endsAt = due[m]
            if (endsAt == null) {
                Notify.cancel(context, ONGOING_ID + m.ordinal)
                Notify.cancelAlarm(context, alarmIntent(context, m, 0))
            } else {
                Notify.alarmAt(context, endsAt, alarmIntent(context, m, endsAt))
                Notify.post(context, ONGOING_ID + m.ordinal, ongoing(context, m, s[m].label, endsAt))
            }
        }
    }

    private fun ongoing(context: Context, m: TimerMode, label: String, endsAt: Long) =
        NotificationCompat.Builder(context, Notify.CH_TIMER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(label)
            .setContentText("${m.label} timer · on this device")
            .setWhen(endsAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(Notify.openApp(context, ONGOING_ID + m.ordinal))
            .addAction(0, "Pause", PendingIntent.getBroadcast(
                context, PAUSE_RC + m.ordinal,
                Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_PAUSE).putExtra(TimerReceiver.EXTRA_MODE, m.name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ))
            .build()

    private fun alarmIntent(context: Context, m: TimerMode, endsAt: Long): PendingIntent = PendingIntent.getBroadcast(
        context, ALARM_RC + m.ordinal,
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_DUE)
            .putExtra(TimerReceiver.EXTRA_MODE, m.name).putExtra(TimerReceiver.EXTRA_ENDS_AT, endsAt),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** "Time's up" for each finished timer. */
    fun finished(context: Context, done: List<TimerLogic.Finished>) {
        for (f in done) {
            val t = TimerText.done(f)
            Notify.post(context, DONE_ID + f.mode.ordinal, NotificationCompat.Builder(context, Notify.CH_TIMER_DONE)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(t.title)
                .setContentText(t.body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(Notify.openApp(context, DONE_ID + f.mode.ordinal))
                .build())
        }
    }
}

/** The end-of-timer alarm and the notification's Pause button. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = (context.applicationContext as BrainApp).container
        val mode = TimerMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: return
        val pending = goAsync()
        app.scope.launch {
            try {
                when (intent.action) {
                    ACTION_DUE -> {
                        val endsAt = intent.getLongExtra(EXTRA_ENDS_AT, 0)
                        // A cold start reads the saved timers first; a stale alarm finds no match.
                        val live = withTimeoutOrNull(3_000) { app.device.timers.first { it[mode].endsAt == endsAt } }
                        if (live != null || app.timers.current()[mode].endsAt == endsAt) {
                            TimerNotifier.finished(context, app.timers.completeDue())
                        }
                    }
                    ACTION_PAUSE -> {
                        withTimeoutOrNull(3_000) { app.device.timers.first { it[mode].running } }
                        if (app.timers.current()[mode].running) app.timers.pause(mode)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DUE = "com.corelearnly.brain.TIMER_DUE"
        const val ACTION_PAUSE = "com.corelearnly.brain.TIMER_PAUSE"
        const val EXTRA_MODE = "mode"
        const val EXTRA_ENDS_AT = "endsAt"
    }
}
