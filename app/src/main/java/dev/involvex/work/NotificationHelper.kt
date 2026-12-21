package dev.involvex.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.involvex.MainActivity
import dev.involvex.R
import dev.involvex.data.local.AlertEventEntity
import dev.involvex.data.local.AlertType

object NotificationHelper {
    const val CHANNEL_CI = "ci_alerts"
    const val CHANNEL_RELEASES = "release_alerts"
    const val EXTRA_ITEM_ID = "extra_item_id"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ciChannel = NotificationChannel(
                CHANNEL_CI,
                context.getString(R.string.channel_ci_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_ci_desc)
            }
            val releaseChannel = NotificationChannel(
                CHANNEL_RELEASES,
                context.getString(R.string.channel_release_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_release_desc)
            }
            manager.createNotificationChannel(ciChannel)
            manager.createNotificationChannel(releaseChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun postAlerts(
        context: Context,
        alerts: List<AlertEventEntity>,
        notifyFailures: Boolean,
        notifyRecoveries: Boolean,
        notifyReleases: Boolean
    ) {
        if (alerts.isEmpty() || !hasNotificationPermission(context)) return
        val manager = NotificationManagerCompat.from(context)

        alerts.forEachIndexed { idx, alert ->
            val type = runCatching { AlertType.valueOf(alert.alertType) }.getOrNull() ?: return@forEachIndexed
            val shouldPost = when (type) {
                AlertType.CI_FAILURE -> notifyFailures
                AlertType.CI_RECOVERY -> notifyRecoveries
                AlertType.NEW_RELEASE -> notifyReleases
            }
            if (!shouldPost) return@forEachIndexed

            val channelId = if (type == AlertType.NEW_RELEASE) CHANNEL_RELEASES else CHANNEL_CI
            val titlePrefix = when (type) {
                AlertType.CI_FAILURE -> "CI Failed"
                AlertType.CI_RECOVERY -> "CI Recovered"
                AlertType.NEW_RELEASE -> "New Release"
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_ITEM_ID, alert.watchedItemId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                (alert.watchedItemId.hashCode() + idx),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_pulse)
                .setContentTitle("$titlePrefix · ${alert.itemTitle}")
                .setContentText(alert.message)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(
                    if (type == AlertType.CI_FAILURE) NotificationCompat.PRIORITY_HIGH
                    else NotificationCompat.PRIORITY_DEFAULT
                )
                .build()

            try {
                manager.notify((System.currentTimeMillis() % 100000).toInt() + idx, notification)
            } catch (_: SecurityException) {
                // Permission revoked mid-flight; inbox still retains alert
            }
        }
    }
}
