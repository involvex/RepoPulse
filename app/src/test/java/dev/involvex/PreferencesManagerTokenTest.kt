package dev.involvex

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import dev.involvex.data.local.PreferencesManager
import dev.involvex.data.local.dataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PreferencesManagerTokenTest {

    private lateinit var context: Context
    private lateinit var preferencesManager: PreferencesManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferencesManager = PreferencesManager(context)
        runBlocking { context.dataStore.edit { it.clear() } }
    }

    @After
    fun tearDown() {
        runBlocking { context.dataStore.edit { it.clear() } }
    }

    @Test
    fun missingTokenReportsHasTokenFalse() = runBlocking {
        val prefs = preferencesManager.preferences.first()
        assertFalse(prefs.hasToken)
        assertNull(preferencesManager.getDecryptedToken())
    }

    @Test
    fun undecryptableRestoredTokenIsClearedOnRead() = runBlocking {
        context.dataStore.edit { prefs ->
            prefs[stringPreferencesKey("token_cipher")] = "cmVzdG9yZWQtY2lwaGVy"
            prefs[stringPreferencesKey("token_iv")] = "cmVzdG9yZWQtaXY="
            prefs[stringPreferencesKey("token_username")] = "octocat"
        }

        val prefs = preferencesManager.preferences.first { !it.hasToken }
        assertFalse(prefs.hasToken)
        assertEquals("", prefs.tokenUsername)
        assertNull(preferencesManager.getDecryptedToken())

        val stored = context.dataStore.data.first()
        assertNull(stored[stringPreferencesKey("token_cipher")])
        assertNull(stored[stringPreferencesKey("token_iv")])
        assertNull(stored[stringPreferencesKey("token_username")])
    }
}
