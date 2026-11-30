package com.corelearnly.brain.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.corelearnly.brain.MainActivity

/** Notification channels, permission and small helpers shared by timers and reminders. */
object Notify {
    const val CH_TIMER = "timer-running"
    const val CH_TIMER_DONE = "timer-done"
    const val CH_REMINDERS = "reminders"

    /** Called once when the app starts. Creating an existing channel is a no-op. */
    fun channels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_TIMER, "Running timers", NotificationManager.IMPORTANCE_LOW).apply {
                description = "A timer while it counts down."
                setShowBadge(false)
            },
            NotificationChannel(CH_TIMER_DONE, "Timer finished", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "When a focus, break or quick timer ends."
            },
            NotificationChannel(CH_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "The morning note of the day’s commitments, and the evening before a payment."
            },
        ))
    }

    fun permissionGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Allowed and not switched off in Android's settings. */
    fun canPost(context: Context): Boolean =
        permissionGranted(context) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Android's notification settings for this app. */
    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Tapping a notification opens the app. */
    fun openApp(context: Context, requestCode: Int = 0): PendingIntent =
        PendingIntent.getActivity(
            context, requestCode,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Exact when Android allows it, otherwise as close as it lets us. Fires in Doze too. */
    fun alarmAt(context: Context, atMs: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        }
    }

    fun cancelAlarm(context: Context, pi: PendingIntent) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pi)
        pi.cancel()
    }

    /** Posting without permission does nothing; never crash for it. */
    fun post(context: Context, id: Int, n: android.app.Notification, tag: String? = null) {
        if (!canPost(context)) return
        try { NotificationManagerCompat.from(context).notify(tag, id, n) } catch (_: SecurityException) {}
    }

    fun cancel(context: Context, id: Int, tag: String? = null) = NotificationManagerCompat.from(context).cancel(tag, id)
}
