package com.example

import android.app.Application
import com.example.data.local.PreferencesManager
import com.example.data.local.RepoPulseDatabase
import com.example.data.remote.ApiClientFactory
import com.example.data.remote.NetworkMonitor
import com.example.data.repository.RepoPulseRepository
import com.example.work.NotificationHelper
import com.example.work.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    }
}
