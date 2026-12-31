package dev.involvex

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dev.involvex.data.remote.GitHubWorkflowJobsResponseDto
import dev.involvex.data.repository.WorkflowJobsMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowJobsParseTest {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun parsesJobsAndFailedStepsFromSampleJson() {
        val json = """
            {
              "total_count": 2,
              "jobs": [
                {
                  "id": 11,
                  "name": "unit",
                  "status": "completed",
                  "conclusion": "success",
                  "html_url": "https://github.com/square/okhttp/actions/runs/1/job/11",
                  "steps": [
                    { "name": "Set up job", "status": "completed", "conclusion": "success", "number": 1 }
                  ]
                },
                {
                  "id": 12,
                  "name": "lint",
                  "status": "completed",
                  "conclusion": "failure",
                  "html_url": "https://github.com/square/okhttp/actions/runs/1/job/12",
                  "steps": [
                    { "name": "Checkout", "status": "completed", "conclusion": "success", "number": 1 },
                    { "name": "Run lint", "status": "completed", "conclusion": "failure", "number": 2 }
                  ]
                }
              ]
            }
        """.trimIndent()

        val dto = moshi.adapter(GitHubWorkflowJobsResponseDto::class.java).fromJson(json)
        requireNotNull(dto)
        assertEquals(2, dto.totalCount)
        assertEquals("lint", dto.jobs[1].name)
        assertEquals("failure", dto.jobs[1].steps[1].conclusion)

        val summary = WorkflowJobsMapper.fromResponse(dto)
        assertEquals(2, summary.totalJobs)
        assertEquals(1, summary.failedJobCount)
        assertEquals(1, summary.failedStepCount)
        assertEquals("lint", summary.jobs.first().name)
        assertEquals("Run lint", summary.jobs.first().steps.first().name)
        assertTrue(summary.jobs.first().steps.first().isFailed)
    }
}
