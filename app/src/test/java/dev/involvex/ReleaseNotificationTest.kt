package dev.involvex

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.involvex.work.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReleaseNotificationTest {

    @Test
    fun createChannelsRegistersCiAndReleaseChannelsWithDefaultImportance() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        NotificationHelper.createChannels(context)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ciChannel = nm.getNotificationChannel(NotificationHelper.CHANNEL_CI)
        val releaseChannel = nm.getNotificationChannel(NotificationHelper.CHANNEL_RELEASES)

        assertNotNull("CI channel should exist", ciChannel)
        assertNotNull("Release channel should exist", releaseChannel)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, ciChannel.importance)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, releaseChannel.importance)
    }
}
