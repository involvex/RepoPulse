package dev.involvex

import android.app.Application
import dev.involvex.data.local.PreferencesManager
import dev.involvex.data.local.RepoPulseDatabase
import dev.involvex.data.remote.ApiClientFactory
import dev.involvex.data.remote.NetworkMonitor
import dev.involvex.data.repository.RepoPulseRepository
import dev.involvex.work.NotificationHelper
import dev.involvex.work.SyncScheduler
import dev.involvex.work.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

class RepoPulseApp : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: RepoPulseDatabase
        private set
    lateinit var preferencesManager: PreferencesManager
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var repository: RepoPulseRepository
        private set

    private val cachedTokenRef = AtomicReference<String?>(null)

    override fun onCreate() {
        super.onCreate()
        database = RepoPulseDatabase.getInstance(this)
        preferencesManager = PreferencesManager(this)
        networkMonitor = NetworkMonitor(this)

        val apiFactory = ApiClientFactory(
            tokenProvider = { cachedTokenRef.get() },
            onRateLimitUpdated = { remaining, limit, reset ->
                applicationScope.launch {
                    preferencesManager.updateRateLimit(remaining, limit, reset)
                }
            }
        )

        repository = RepoPulseRepository(
            context = this,
            database = database,
            preferencesManager = preferencesManager,
            apiFactory = apiFactory,
            networkMonitor = networkMonitor,
            cachedTokenRef = cachedTokenRef
        )

        NotificationHelper.createChannels(this)

        applicationScope.launch {
            cachedTokenRef.set(preferencesManager.getDecryptedToken())
            val prefs = preferencesManager.preferences.first()
            SyncScheduler.schedulePeriodic(this@RepoPulseApp, prefs.pollIntervalMinutes)
        }

        // Automatically flush any offline-queued watchlist items when connectivity returns
        applicationScope.launch {
            networkMonitor.isOnline
                .distinctUntilChanged()
                .filter { it }
                .collect {
                    val resolved = repository.syncPendingQueue()
                    if (resolved > 0) {
                        SyncWorker.updateAllWidgets(this@RepoPulseApp)
                    }
                }
        }
    }
}
