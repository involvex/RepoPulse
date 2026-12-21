package com.example.work

import android.content.Context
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
import com.example.RepoPulseApp
import com.example.widget.RepoPulsePulseWidget
import com.example.widget.RepoPulseStackWidget
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as RepoPulseApp
        val prefs = app.preferencesManager.preferences.first()
        val syncResult = app.repository.syncAllWatched(emitAlerts = true)

        if (syncResult.newAlerts.isNotEmpty()) {
            NotificationHelper.postAlerts(
                context = applicationContext,
                alerts = syncResult.newAlerts,
                notifyFailures = prefs.notifyCiFailures,
                notifyRecoveries = prefs.notifyCiRecoveries,
                notifyReleases = prefs.notifyNewReleases
            )
        }

        runCatching {
            RepoPulsePulseWidget().updateAll(applicationContext)
            RepoPulseStackWidget().updateAll(applicationContext)
        }

        return if (syncResult.offline) Result.retry() else Result.success()
    }
}

object SyncScheduler {
    private const val PERIODIC_WORK_NAME = "repopulse_periodic_sync"
    private const val ONE_TIME_WORK_NAME = "repopulse_manual_sync"

    fun schedulePeriodic(context: Context, intervalMinutes: Int) {
        val wm = WorkManager.getInstance(context)
        if (intervalMinutes <= 0) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }
        val clampedMinutes = intervalMinutes.coerceAtLeast(15).toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<SyncWorker>(clampedMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun enqueueOneTime(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONE_TIME_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
