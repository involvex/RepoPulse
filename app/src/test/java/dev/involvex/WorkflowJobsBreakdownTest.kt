package dev.involvex

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import dev.involvex.data.local.ThemeMode
import dev.involvex.data.repository.WorkflowJob
import dev.involvex.data.repository.WorkflowJobStep
import dev.involvex.data.repository.WorkflowJobsSummary
import dev.involvex.data.repository.WorkflowJobsUiState
import dev.involvex.ui.screens.WorkflowJobsBreakdown
import dev.involvex.ui.theme.RepoPulseTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class WorkflowJobsBreakdownTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsFailedStepsAndCountsBeforeSuccessfulJobs() {
        val summary = WorkflowJobsSummary(
            jobs = listOf(
                WorkflowJob(
                    id = 12,
                    name = "lint",
                    status = "completed",
                    conclusion = "failure",
                    htmlUrl = null,
                    steps = listOf(
                        WorkflowJobStep("Run lint", "completed", "failure", 2),
                        WorkflowJobStep("Checkout", "completed", "success", 1)
                    )
                ),
                WorkflowJob(
                    id = 11,
                    name = "unit",
                    status = "completed",
                    conclusion = "success",
                    htmlUrl = null,
                    steps = listOf(
                        WorkflowJobStep("Set up job", "completed", "success", 1)
                    )
                )
            ),
            totalJobs = 2,
            failedJobCount = 1,
            failedStepCount = 1
        )

        composeRule.setContent {
            RepoPulseTheme(themeMode = ThemeMode.OLED_DARK) {
                WorkflowJobsBreakdown(
                    runId = 99L,
                    jobsState = WorkflowJobsUiState.Ready(99L, summary)
                )
            }
        }

        composeRule.onNodeWithTag("run_sheet_jobs").assertIsDisplayed()
        composeRule.onNodeWithTag("run_sheet_jobs_summary").assertIsDisplayed()
        composeRule.onNodeWithText("2 jobs · 1 failed · 1 failed step").assertIsDisplayed()
        composeRule.onNodeWithTag("run_sheet_failed_step").assertIsDisplayed()
        composeRule.onNodeWithText("Failed: Run lint").assertIsDisplayed()
        composeRule.onNodeWithText("lint").assertIsDisplayed()
    }

    @Test
    fun showsRateLimitErrorWithoutHidingTheJobsSection() {
        composeRule.setContent {
            RepoPulseTheme(themeMode = ThemeMode.OLED_DARK) {
                WorkflowJobsBreakdown(
                    runId = 7L,
                    jobsState = WorkflowJobsUiState.Failed(
                        runId = 7L,
                        message = "GitHub rate limit reached. Add a personal token in Settings for 5,000 req/hr."
                    )
                )
            }
        }

        composeRule.onNodeWithTag("run_sheet_jobs").assertIsDisplayed()
        composeRule.onNodeWithTag("run_sheet_jobs_error").assertIsDisplayed()
        composeRule.onNodeWithText(
            "GitHub rate limit reached. Add a personal token in Settings for 5,000 req/hr."
        ).assertIsDisplayed()
    }
}
