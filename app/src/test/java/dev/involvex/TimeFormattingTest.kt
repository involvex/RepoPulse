package dev.involvex

import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.WorkflowRunEntity
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.ui.screens.toCiStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeFormattingTest {
    @Test
    fun compactCountFormatsCorrectly() {
        assertEquals("42", TimeFormatting.formatCompactCount(42))
        assertEquals("1.5k", TimeFormatting.formatCompactCount(1500))
        assertEquals("2.3M", TimeFormatting.formatCompactCount(2_340_000))
    }

    @Test
    fun durationFormatsCorrectly() {
        assertEquals("—", TimeFormatting.formatDuration(0))
        assertEquals("45s", TimeFormatting.formatDuration(45))
        assertEquals("2m 5s", TimeFormatting.formatDuration(125))
        assertEquals("1h 2m", TimeFormatting.formatDuration(3720))
    }

    @Test
    fun trendRoundTripsCleanly() {
        val values = listOf(100L, 250L, 190L, 420L)
        val encoded = TimeFormatting.encodeTrend(values)
        assertEquals(values, TimeFormatting.decodeTrend(encoded))
    }

    @Test
    fun isoParsesUtcTimestamp() {
        val epoch = TimeFormatting.parseIsoToEpochMs("2026-01-15T12:30:00Z")
        assertTrue(epoch > 0L)
    }

    @Test
    fun workflowRunMapsToCiStatus() {
        val base = WorkflowRunEntity(
            runId = 1L,
            watchedItemId = "gh:a/b",
            repoFullName = "a/b",
            workflowName = "CI",
            displayTitle = "Build",
            branch = "main",
            commitSha = "abc1234",
            status = "completed",
            conclusion = "success",
            durationSeconds = 60,
            actorLogin = "dev",
            event = "push",
            runUrl = "https://github.com/a/b",
            updatedAt = "",
            updatedEpochMs = 0L
        )
        assertEquals(CiStatus.PASSING, base.toCiStatus())
        assertEquals(CiStatus.FAILING, base.copy(conclusion = "failure").toCiStatus())
        assertEquals(CiStatus.RUNNING, base.copy(status = "in_progress", conclusion = null).toCiStatus())
        assertEquals(CiStatus.QUEUED, base.copy(status = "queued", conclusion = null).toCiStatus())
    }
}
