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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext

internal val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "repopulse_prefs")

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
    val rateLimit: RateLimitInfo = RateLimitInfo(),
    val showCiTab: Boolean = true,
    val githubUsername: String = "",
    val starsViewMode: String = "stars",
    val selectedStarListId: String = ""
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
        val SHOW_CI_TAB = booleanPreferencesKey("show_ci_tab")
        val GITHUB_USERNAME = stringPreferencesKey("github_username")
        val STARS_VIEW_MODE = stringPreferencesKey("stars_view_mode")
        val SELECTED_STAR_LIST_ID = stringPreferencesKey("selected_star_list_id")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data
        .onEach { prefs -> clearUndecryptableToken(prefs) }
        .map { prefs ->
            val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.OLED_DARK.name
            val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.OLED_DARK)
            val tokenReadable = readableToken(prefs) != null
            AppPreferences(
                hasToken = tokenReadable,
                tokenUsername = if (tokenReadable) prefs[Keys.TOKEN_USERNAME].orEmpty() else "",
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
                ),
                showCiTab = prefs[Keys.SHOW_CI_TAB] ?: true,
                githubUsername = prefs[Keys.GITHUB_USERNAME].orEmpty().ifBlank {
                    if (tokenReadable) prefs[Keys.TOKEN_USERNAME].orEmpty() else ""
                },
                starsViewMode = prefs[Keys.STARS_VIEW_MODE] ?: "stars",
                selectedStarListId = prefs[Keys.SELECTED_STAR_LIST_ID].orEmpty()
            )
        }

    suspend fun getDecryptedToken(): String? = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val token = readableToken(prefs)
        if (token == null && hasStoredToken(prefs)) {
            clearToken()
        }
        token
    }

    suspend fun saveToken(rawToken: String, username: String) = withContext(Dispatchers.IO) {
        val (cipher, iv) = TokenCrypto.encrypt(rawToken.trim())
        context.dataStore.edit { prefs ->
            prefs[Keys.TOKEN_CIPHER] = cipher
            prefs[Keys.TOKEN_IV] = iv
            prefs[Keys.TOKEN_USERNAME] = username
            if (prefs[Keys.GITHUB_USERNAME].isNullOrBlank()) {
                prefs[Keys.GITHUB_USERNAME] = username
            }
        }
    }

    suspend fun setShowCiTab(enabled: Boolean) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.SHOW_CI_TAB] = enabled }
    }

    suspend fun setGithubUsername(username: String) = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            val cleaned = username.trim().removePrefix("@")
            if (cleaned.isBlank()) prefs.remove(Keys.GITHUB_USERNAME)
            else prefs[Keys.GITHUB_USERNAME] = cleaned
        }
    }

    suspend fun setStarsViewMode(mode: String) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.STARS_VIEW_MODE] = mode }
    }

    suspend fun setSelectedStarListId(listId: String) = withContext(Dispatchers.IO) {
        context.dataStore.edit { it[Keys.SELECTED_STAR_LIST_ID] = listId }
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

    private fun hasStoredToken(prefs: Preferences): Boolean {
        return !prefs[Keys.TOKEN_CIPHER].isNullOrBlank() && !prefs[Keys.TOKEN_IV].isNullOrBlank()
    }

    private fun readableToken(prefs: Preferences): String? {
        val cipher = prefs[Keys.TOKEN_CIPHER]
        val iv = prefs[Keys.TOKEN_IV]
        if (cipher.isNullOrBlank() || iv.isNullOrBlank()) return null
        return TokenCrypto.decrypt(cipher, iv)
    }

    private suspend fun clearUndecryptableToken(prefs: Preferences) {
        if (hasStoredToken(prefs) && readableToken(prefs) == null) {
            clearToken()
        }
    }
}
