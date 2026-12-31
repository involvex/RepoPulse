package dev.involvex

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.involvex.data.local.AppPreferences
import dev.involvex.data.local.ThemeMode
import dev.involvex.ui.screens.SettingsScreen
import dev.involvex.ui.theme.RepoPulseTheme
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
class SettingsThemeSwitchTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun themeChipsReflectCurrentModeAndReportAChange() {
        var selectedMode = ThemeMode.OLED_DARK
        composeRule.setContent {
            RepoPulseTheme(themeMode = selectedMode) {
                SettingsScreen(
                    preferences = AppPreferences(themeMode = selectedMode),
                    watchedItems = emptyList(),
                    trendingNpm = emptyList(),
                    recentAlerts = emptyList(),
                    hasNotificationPermission = true,
                    syncWorkStatus = "Idle",
                    isVerifyingToken = false,
                    tokenFeedback = null,
                    cacheSizeLabel = "0 B",
                    exportJson = null,
                    onSaveToken = {},
                    onClearToken = {},
                    onRequestNotificationPermission = {},
                    onPollIntervalChange = {},
                    onRunSyncNow = {},
                    onNotifyCiFailuresChange = {},
                    onNotifyCiRecoveriesChange = {},
                    onNotifyNewReleasesChange = {},
                    onShowCiTabChange = {},
                    onGithubUsernameSave = {},
                    onThemeModeChange = { selectedMode = it },
                    onClearCache = {},
                    onExportWatchlist = {},
                    onDismissExport = {},
                    onImportWatchlist = {}
                )
            }
        }

        composeRule.onNodeWithTag("theme_mode_oled_dark").performScrollTo().assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("theme_mode_system").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.SYSTEM, selectedMode)
    }
}
