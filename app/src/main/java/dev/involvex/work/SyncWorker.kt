package dev.involvex.work

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.involvex.RepoPulseApp
import dev.involvex.widget.RepoPulsePulseWidget
import dev.involvex.widget.RepoPulseStackWidget
import dev.involvex.widget.RepoUpdatesWidget
import dev.involvex.widget.TrendingNpmWidget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as RepoPulseApp
        val prefs = app.preferencesManager.preferences.first()
        val syncResult = app.repository.syncAllWatched(emitAlerts = true)

        // Keep daily trending npm cache warm for offline browsing & home-screen widget
        app.repository.refreshTrendingNpmCache()

        if (!syncResult.offline && (prefs.hasToken || prefs.githubUsername.isNotBlank())) {
            runCatching { app.repository.refreshStarredNews() }
        }

        if (syncResult.newAlerts.isNotEmpty()) {
            NotificationHelper.postAlerts(
                context = applicationContext,
                alerts = syncResult.newAlerts,
                notifyFailures = prefs.notifyCiFailures,
                notifyRecoveries = prefs.notifyCiRecoveries,
                notifyReleases = prefs.notifyNewReleases
            )
        }

        updateAllWidgets(applicationContext)

        return when {
            (syncResult.offline || syncResult.rateLimited) && runAttemptCount < MAX_RETRY_ATTEMPTS ->
                Result.retry()
            syncResult.offline -> Result.failure()
            else -> Result.success()
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3

        suspend fun updateAllWidgets(context: Context) {
            runCatching { RepoPulsePulseWidget().updateAll(context) }
            runCatching { RepoPulseStackWidget().updateAll(context) }
            runCatching { TrendingNpmWidget().updateAll(context) }
            runCatching { RepoUpdatesWidget().updateAll(context) }
        }
    }
}

object SyncScheduler {
    const val PERIODIC_WORK_NAME = "repopulse_periodic_sync"
    const val ONE_TIME_WORK_NAME = "repopulse_manual_sync"
    const val TAG_RELEASE_SYNC = "repopulse_release_sync"

    fun schedulePeriodic(context: Context, intervalMinutes: Int) {
        val wm = WorkManager.getInstance(context)
        if (intervalMinutes <= 0) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }
        val clampedMinutes = intervalMinutes.coerceAtLeast(15).toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<SyncWorker>(clampedMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .addTag(TAG_RELEASE_SYNC)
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
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .addTag(TAG_RELEASE_SYNC)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONE_TIME_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun observeSyncState(context: Context): Flow<String> {
        return WorkManager.getInstance(context)
            .getWorkInfosByTagFlow(TAG_RELEASE_SYNC)
            .map { infos ->
                when {
                    infos.any { it.state == WorkInfo.State.RUNNING } -> "Syncing now…"
                    infos.any { it.state == WorkInfo.State.ENQUEUED } -> "Scheduled"
                    infos.any { it.state == WorkInfo.State.BLOCKED } -> "Waiting for network"
                    infos.any { it.state == WorkInfo.State.SUCCEEDED } -> "Up to date"
                    else -> "Paused"
                }
            }
    }
}
