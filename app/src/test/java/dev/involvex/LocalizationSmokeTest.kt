package dev.involvex

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import dev.involvex.data.local.ThemeMode
import dev.involvex.data.repository.StarterStack
import dev.involvex.ui.screens.WatchlistScreen
import dev.involvex.ui.theme.RepoPulseTheme
import dev.involvex.ui.viewmodel.WatchlistUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class LocalizationSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun defaultLocaleKeepsEnglishWatchlistWelcomeCopy() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Track repos, packages & CI", context.getString(R.string.watchlist_welcome_title))
        assertEquals("GitHub Token & Rate Limit", context.getString(R.string.settings_token_title))
        assertEquals("Add to Watchlist", context.getString(R.string.add_dialog_title))
    }

    @Test
    @Config(qualifiers = "de")
    fun germanLocaleLoadsTranslatedWatchlistAndSettingsCopy() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Repos, Pakete & CI beobachten", context.getString(R.string.watchlist_welcome_title))
        assertEquals("GitHub-Token & Kontingent", context.getString(R.string.settings_token_title))
        assertEquals("Zur Merkliste hinzufügen", context.getString(R.string.add_dialog_title))

        composeRule.setContent {
            RepoPulseTheme(themeMode = ThemeMode.OLED_DARK) {
                WatchlistScreen(
                    state = WatchlistUiState(),
                    pendingWatches = emptyList(),
                    starterStacks = listOf(
                        StarterStack(
                            id = "android_kotlin",
                            title = "Android & Kotlin",
                            subtitle = "Compose and OkHttp",
                            githubRepos = listOf("square/okhttp"),
                            npmPackages = emptyList()
                        )
                    ),
                    onRefresh = {},
                    onQueryChange = {},
                    onSourceFilterChange = {},
                    onCiFilterChange = {},
                    onSortChange = {},
                    onApplySavedFilter = {},
                    onSaveFilter = {},
                    onDeleteSavedFilter = {},
                    onAddClick = {},
                    onStarterStackClick = {},
                    onItemClick = {},
                    onTogglePin = {},
                    onToggleMute = {},
                    onRemovePending = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("Repos, Pakete & CI beobachten").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_add_button").assertIsDisplayed()
    }
}
