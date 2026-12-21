package dev.involvex.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "repopulse_prefs")

data class RateLimitInfo(
    val remaining: Int = 60,
    val limit: Int = 60,
    val resetEpochSeconds: Long = 0L
)

data class AppPreferences(
    val hasToken: Boolean = false,
    val tokenUsername: String = "",
    val pollIntervalMinutes: Int = 30, // 0 = Off, 15, 30, 60, 240
    val notifyCiFailures: Boolean = true,
    val notifyCiRecoveries: Boolean = true,
    val notifyNewReleases: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.OLED_DARK,
    val lastGlobalSyncAt: Long = 0L,
    val rateLimit: RateLimitInfo = RateLimitInfo()
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val TOKEN_CIPHER = stringPreferencesKey("token_cipher")
        val TOKEN_IV = stringPreferencesKey("token_iv")
        val TOKEN_USERNAME = stringPreferencesKey("token_username")
        val POLL_INTERVAL_MINUTES = intPreferencesKey("poll_interval_minutes")
        val NOTIFY_CI_FAILURES = booleanPreferencesKey("notify_ci_failures")
        val NOTIFY_CI_RECOVERIES = booleanPreferencesKey("notify_ci_recoveries")
        val NOTIFY_NEW_RELEASES = booleanPreferencesKey("notify_new_releases")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_GLOBAL_SYNC_AT = longPreferencesKey("last_global_sync_at")
        val RATE_LIMIT_REMAINING = intPreferencesKey("rate_limit_remaining")
        val RATE_LIMIT_LIMIT = intPreferencesKey("rate_limit_limit")
        val RATE_LIMIT_RESET = longPreferencesKey("rate_limit_reset")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.OLED_DARK.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.OLED_DARK)
        AppPreferences(
            hasToken = !prefs[Keys.TOKEN_CIPHER].isNullOrBlank() && !prefs[Keys.TOKEN_IV].isNullOrBlank(),
            tokenUsername = prefs[Keys.TOKEN_USERNAME].orEmpty(),
            pollIntervalMinutes = prefs[Keys.POLL_INTERVAL_MINUTES] ?: 30,
            notifyCiFailures = prefs[Keys.NOTIFY_CI_FAILURES] ?: true,
            notifyCiRecoveries = prefs[Keys.NOTIFY_CI_RECOVERIES] ?: true,
            notifyNewReleases = prefs[Keys.NOTIFY_NEW_RELEASES] ?: true,
            themeMode = themeMode,
            lastGlobalSyncAt = prefs[Keys.LAST_GLOBAL_SYNC_AT] ?: 0L,
            rateLimit = RateLimitInfo(
                remaining = prefs[Keys.RATE_LIMIT_REMAINING] ?: 60,
                limit = prefs[Keys.RATE_LIMIT_LIMIT] ?: 60,
                resetEpochSeconds = prefs[Keys.RATE_LIMIT_RESET] ?: 0L
            )
        )
    }

    suspend fun getDecryptedToken(): String? = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val cipher = prefs[Keys.TOKEN_CIPHER]
        val iv = prefs[Keys.TOKEN_IV]
        if (cipher.isNullOrBlank() || iv.isNullOrBlank()) null
        else TokenCrypto.decrypt(cipher, iv)
    }

    suspend fun saveToken(rawToken: String, username: String) = withContext(Dispatchers.IO) {
        val (cipher, iv) = TokenCrypto.encrypt(rawToken.trim())
        context.dataStore.edit { prefs ->
            prefs[Keys.TOKEN_CIPHER] = cipher
            prefs[Keys.TOKEN_IV] = iv
            prefs[Keys.TOKEN_USERNAME] = username
        }
    }

    suspend fun clearToken() = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.TOKEN_CIPHER)
            prefs.remove(Keys.TOKEN_IV)
            prefs.remove(Keys.TOKEN_USERNAME)
            prefs[Keys.RATE_LIMIT_LIMIT] = 60
        }
    }

    suspend fun setPollIntervalMinutes(minutes: Int) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.POLL_INTERVAL_MINUTES] = minutes }
    }

    suspend fun setNotifyCiFailures(enabled: Boolean) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.NOTIFY_CI_FAILURES] = enabled }
    }

    suspend fun setNotifyCiRecoveries(enabled: Boolean) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.NOTIFY_CI_RECOVERIES] = enabled }
    }

    suspend fun setNotifyNewReleases(enabled: Boolean) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.NOTIFY_NEW_RELEASES] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLastGlobalSyncAt(epochMs: Long) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.LAST_GLOBAL_SYNC_AT] = epochMs }
    }

    suspend fun updateRateLimit(remaining: Int, limit: Int, resetEpochSeconds: Long) =
        withContext(Dispatchers.IO) {
            context.dataStore.edit { prefs ->
                prefs[Keys.RATE_LIMIT_REMAINING] = remaining
                prefs[Keys.RATE_LIMIT_LIMIT] = limit
                prefs[Keys.RATE_LIMIT_RESET] = resetEpochSeconds
            }
        }
}
