package dev.involvex.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.involvex.MainActivity
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.RepoPulseDatabase
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.data.repository.TimeFormatting
import dev.involvex.work.SyncScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val WidgetBg = Color(0xFF0D1117)
private val WidgetSurface = Color(0xFF161B22)
private val WidgetTextPrimary = Color(0xFFE6EDF3)
private val WidgetTextMuted = Color(0xFF8B949E)
private val WidgetEmerald = Color(0xFF2EE59D)
private val WidgetCyan = Color(0xFF4CC9F0)
private val WidgetCoral = Color(0xFFFF5C72)
private val WidgetAmber = Color(0xFFF5B73B)

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        SyncScheduler.enqueueOneTime(context)
    }
}

class RepoPulsePulseWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val items = withContext(Dispatchers.IO) {
            RepoPulseDatabase.getInstance(context).watchedItemDao().getAll()
        }
        provideContent {
            PulseContent(items)
        }
    }

    @Composable
    private fun PulseContent(items: List<WatchedItemEntity>) {
        val counts = WidgetWatchPresentation.pulseCounts(items)
        val passing = counts.passing
        val failing = counts.failing
        val running = counts.running
        val lastSync = items.maxOfOrNull { it.lastSyncedAt } ?: 0L

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(WidgetBg)
                .cornerRadius(16.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Top,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RepoPulse",
                    style = TextStyle(
                        color = ColorProvider(WidgetEmerald),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = "Sync",
                    modifier = GlanceModifier
                        .background(WidgetSurface)
                        .cornerRadius(8.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    style = TextStyle(
                        color = ColorProvider(WidgetCyan),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            Spacer(modifier = GlanceModifier.height(10.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                StatChip("Pass", passing, WidgetEmerald, GlanceModifier.defaultWeight())
                Spacer(modifier = GlanceModifier.width(6.dp))
                StatChip("Fail", failing, WidgetCoral, GlanceModifier.defaultWeight())
            }
            Spacer(modifier = GlanceModifier.height(6.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$running active · ${counts.watchedCount} watched",
                    style = TextStyle(
                        color = ColorProvider(WidgetTextMuted),
                        fontSize = 10.sp
                    )
                )
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = "Updated ${TimeFormatting.relativeTime(lastSync)}",
                style = TextStyle(
                    color = ColorProvider(WidgetTextMuted),
                    fontSize = 10.sp
                )
            )
        }
    }

    @Composable
    private fun StatChip(label: String, count: Int, accent: Color, modifier: GlanceModifier) {
        Column(
            modifier = modifier
                .background(WidgetSurface)
                .cornerRadius(10.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = count.toString(),
                style = TextStyle(
                    color = ColorProvider(accent),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = label,
                style = TextStyle(
                    color = ColorProvider(WidgetTextMuted),
                    fontSize = 10.sp
                )
            )
        }
    }
}

class RepoPulseStackWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val items = withContext(Dispatchers.IO) {
            RepoPulseDatabase.getInstance(context).watchedItemDao().getAll().take(4)
        }
        provideContent {
            StackContent(items)
        }
    }

    @Composable
    private fun StackContent(items: List<WatchedItemEntity>) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(WidgetBg)
                .cornerRadius(16.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RepoPulse Watchlist",
                    style = TextStyle(
                        color = ColorProvider(WidgetTextPrimary),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = "Refresh",
                    modifier = GlanceModifier
                        .background(WidgetSurface)
                        .cornerRadius(8.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    style = TextStyle(
                        color = ColorProvider(WidgetEmerald),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            Spacer(modifier = GlanceModifier.height(8.dp))
            if (items.isEmpty()) {
                Box(
                    modifier = GlanceModifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Open RepoPulse to add repos, topics, or npm packages",
                        style = TextStyle(color = ColorProvider(WidgetTextMuted), fontSize = 11.sp)
                    )
                }
            } else {
                items.forEach { item ->
                    val row = WidgetWatchPresentation.stackRow(item)
                    val statusColor = if (!row.usesCiColor) {
                        if (item.sourceType == "TOPIC") WidgetAmber else WidgetTextMuted
                    } else {
                        when (item.ciStatus) {
                            CiStatus.PASSING.name -> WidgetEmerald
                            CiStatus.FAILING.name -> WidgetCoral
                            CiStatus.RUNNING.name -> WidgetCyan
                            CiStatus.QUEUED.name -> WidgetAmber
                            else -> WidgetTextMuted
                        }
                    }
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .background(WidgetSurface)
                            .cornerRadius(8.dp)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "●",
                            style = TextStyle(color = ColorProvider(statusColor), fontSize = 10.sp)
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = row.title,
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = ColorProvider(WidgetTextPrimary),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = row.trailing,
                            style = TextStyle(color = ColorProvider(WidgetTextMuted), fontSize = 10.sp)
                        )
                    }
                }
            }
        }
    }
}

class RepoPulsePulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RepoPulsePulseWidget()
}

class RepoPulseStackWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RepoPulseStackWidget()
}
