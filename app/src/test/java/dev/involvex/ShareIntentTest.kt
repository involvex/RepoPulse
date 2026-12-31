package dev.involvex

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import dev.involvex.data.local.SourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareIntentTest {

    @Test
    fun actionSendPlainTextResolvesToMainActivityAndPrefillsDraft() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://github.com/square/okhttp")
        }

        val resolved = context.packageManager.queryIntentActivities(
            intent,
            PackageManager.MATCH_DEFAULT_ONLY
        )
        assertTrue(resolved.any { it.activityInfo.name == MainActivity::class.java.name })

        val action = LaunchIntentParser.parse(intent)
        require(action is LaunchAction.ShareWatch)
        assertEquals(SourceType.GITHUB, action.draft.source)
        assertEquals("square/okhttp", action.draft.input)
    }

    @Test
    fun unmatchedShareTextDoesNotOpenAddDialog() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "hello there")
        }
        assertNull(LaunchIntentParser.parse(intent))
    }

    @Test
    fun shortcutActionsParseWithoutSharePayload() {
        assertEquals(
            LaunchAction.SyncAll,
            LaunchIntentParser.parse(Intent(LaunchIntentParser.ACTION_SYNC_ALL))
        )
        assertEquals(
            LaunchAction.OpenDiscover,
            LaunchIntentParser.parse(Intent(LaunchIntentParser.ACTION_OPEN_DISCOVER))
        )
    }
}
