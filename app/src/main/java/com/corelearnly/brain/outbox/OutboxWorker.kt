package com.corelearnly.brain.outbox

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.corelearnly.brain.BrainApp
import java.util.concurrent.TimeUnit

/**
 * Sends what the outboxes hold when the app is closed (BRIEF §4.2). Runs
 * when there is a network; asks to run again while anything is pending.
 * Signed out, it does nothing: sending resumes after sign-in.
 */
class OutboxWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as BrainApp).container
        if (c.auth.token() == null) return Result.success()
        for (o in c.outboxes) {
            o.resume()
            o.flush(force = true)
        }
        val pending = c.outboxes.any { it.pendingCount > 0 }
        return if (pending && c.outboxes.none { it.paused }) Result.retry() else Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val req = OneTimeWorkRequestBuilder<OutboxWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("brain-outbox", ExistingWorkPolicy.KEEP, req)
        }
    }
}
