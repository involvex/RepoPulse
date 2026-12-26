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

    private const val GROUP_CI = "dev.involvex.repopulse.GROUP_CI"
    private const val GROUP_RELEASES = "dev.involvex.repopulse.GROUP_RELEASES"
    private const val SUMMARY_ID_CI = 10001
    private const val SUMMARY_ID_RELEASES = 10002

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
                NotificationManager.IMPORTANCE_DEFAULT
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

        val postedReleases = mutableListOf<AlertEventEntity>()
        val postedCi = mutableListOf<AlertEventEntity>()

        alerts.forEachIndexed { idx, alert ->
            val type = runCatching { AlertType.valueOf(alert.alertType) }.getOrNull() ?: return@forEachIndexed
            val shouldPost = when (type) {
                AlertType.CI_FAILURE -> notifyFailures
                AlertType.CI_RECOVERY -> notifyRecoveries
                AlertType.NEW_RELEASE -> notifyReleases
                AlertType.TOPIC_UPDATE -> notifyReleases
            }
            if (!shouldPost) return@forEachIndexed

            val isRelease = type == AlertType.NEW_RELEASE || type == AlertType.TOPIC_UPDATE
            val channelId = if (isRelease) CHANNEL_RELEASES else CHANNEL_CI
            val groupKey = if (isRelease) GROUP_RELEASES else GROUP_CI
            val titlePrefix = when (type) {
                AlertType.CI_FAILURE -> "CI Failed"
                AlertType.CI_RECOVERY -> "CI Recovered"
                AlertType.NEW_RELEASE -> "New Release"
                AlertType.TOPIC_UPDATE -> "Topic Update"
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_ITEM_ID, alert.watchedItemId)
            }
            val notificationId = (alert.watchedItemId.hashCode() * 31) + type.ordinal
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId + idx,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_pulse)
                .setContentTitle("$titlePrefix · ${alert.itemTitle}")
                .setContentText(alert.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
                .setGroup(groupKey)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(
                    if (type == AlertType.CI_FAILURE) NotificationCompat.PRIORITY_HIGH
                    else NotificationCompat.PRIORITY_DEFAULT
                )
                .build()

            try {
                manager.notify(notificationId, notification)
                if (isRelease) postedReleases.add(alert) else postedCi.add(alert)
            } catch (_: SecurityException) {
                // Permission revoked mid-flight; inbox still retains alert
            }
        }

        if (postedReleases.size >= 2) {
            postSummary(
                context = context,
                manager = manager,
                channelId = CHANNEL_RELEASES,
                groupKey = GROUP_RELEASES,
                summaryId = SUMMARY_ID_RELEASES,
                title = "${postedReleases.size} new releases",
                lines = postedReleases.map { "${it.itemTitle}: ${it.message}" }
            )
        }
        if (postedCi.size >= 2) {
            postSummary(
                context = context,
                manager = manager,
                channelId = CHANNEL_CI,
                groupKey = GROUP_CI,
                summaryId = SUMMARY_ID_CI,
                title = "${postedCi.size} CI status updates",
                lines = postedCi.map { "${it.itemTitle}: ${it.message}" }
            )
        }
    }

    private fun postSummary(
        context: Context,
        manager: NotificationManagerCompat,
        channelId: String,
        groupKey: String,
        summaryId: Int,
        title: String,
        lines: List<String>
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            summaryId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val inbox = NotificationCompat.InboxStyle().setSummaryText("RepoPulse")
        lines.take(5).forEach { inbox.addLine(it) }

        val summary = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle(title)
            .setContentText(lines.firstOrNull().orEmpty())
            .setStyle(inbox)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            manager.notify(summaryId, summary)
        } catch (_: SecurityException) {
            // Permission revoked mid-flight
        }
    }
}
