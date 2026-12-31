package dev.involvex

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.involvex.data.local.ThemeMode
import dev.involvex.data.repository.StarterStack
import dev.involvex.ui.screens.WatchlistScreen
import dev.involvex.ui.theme.RepoPulseTheme
import dev.involvex.ui.viewmodel.WatchlistUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class WatchlistEmptyStateTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyWatchlistShowsWelcomeCopyAndAddAction() {
        var addClicked = false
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
                    onAddClick = { addClicked = true },
                    onStarterStackClick = {},
                    onItemClick = {},
                    onTogglePin = {},
                    onToggleMute = {},
                    onRemovePending = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("Track repos, packages & CI").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_add_button").assertIsDisplayed()
        composeRule.onNodeWithTag("starter_stack_android_kotlin").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_add_button").performClick()
        assertTrue(addClicked)
    }
}
