package dev.involvex

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.ThemeMode
import dev.involvex.ui.components.AddItemDialog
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
class AddItemDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun confirmStaysDisabledUntilInputIsEnteredThenSubmitsGitHubSlug() {
        var submittedSource: SourceType? = null
        var submittedInput: String? = null

        composeRule.setContent {
            RepoPulseTheme(themeMode = ThemeMode.OLED_DARK) {
                AddItemDialog(
                    isSubmitting = false,
                    errorMessage = null,
                    onDismiss = {},
                    onSubmit = { source, input ->
                        submittedSource = source
                        submittedInput = input
                    }
                )
            }
        }

        composeRule.onNodeWithText("Add to Watchlist").assertIsDisplayed()
        composeRule.onNodeWithTag("add_item_confirm").assertIsNotEnabled()
        composeRule.onNodeWithTag("add_item_input").performTextInput("square/okhttp")
        composeRule.onNodeWithTag("add_item_confirm").assertIsEnabled()
        composeRule.onNodeWithTag("add_item_confirm").performClick()

        assertEquals(SourceType.GITHUB, submittedSource)
        assertEquals("square/okhttp", submittedInput)
    }

    @Test
    fun cancelDismissesWithoutSubmitting() {
        var dismissed = false
        var submitted = false

        composeRule.setContent {
            RepoPulseTheme(themeMode = ThemeMode.OLED_DARK) {
                AddItemDialog(
                    isSubmitting = false,
                    errorMessage = null,
                    onDismiss = { dismissed = true },
                    onSubmit = { _, _ -> submitted = true }
                )
            }
        }

        composeRule.onNodeWithTag("add_item_cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(true, dismissed)
        assertEquals(false, submitted)
    }
}
