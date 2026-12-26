package dev.involvex.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import dev.involvex.data.local.AlertEventEntity
import dev.involvex.data.local.AlertType
import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.DiscoverCacheEntity
import dev.involvex.data.local.RepoPulseDatabase
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.WatchedItemEntity
import dev.involvex.data.repository.RepoPulseRepository
import dev.involvex.data.repository.TimeFormatting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val BgObsidian = Color(0xFF0D1117)
private val CardSlate = Color(0xFF161B22)
private val TextPrimary = Color(0xFFE6EDF3)
private val TextMuted = Color(0xFF8B949E)
private val Emerald = Color(0xFF2EE59D)
private val Cyan = Color(0xFF4CC9F0)
private val Coral = Color(0xFFFF5C72)
private val Amber = Color(0xFFF5B73B)

/**
 * Quick-glance widget displaying daily trending npm packages from the local Room cache.
 */
class TrendingNpmWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val packages = withContext(Dispatchers.IO) {
            val dao = RepoPulseDatabase.getInstance(context).discoverCacheDao()
            dao.getByCacheKey(RepoPulseRepository.DAILY_TRENDING_NPM_KEY)
                .ifEmpty { dao.getLatestBySource(SourceType.NPM.name, 4) }
                .take(4)
        }
        provideContent {
            TrendingNpmContent(packages)
        }
    }

    @Composable
    private fun TrendingNpmContent(packages: List<DiscoverCacheEntity>) {
        val lastCached = packages.maxOfOrNull { it.cachedAt } ?: 0L
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(BgObsidian)
                .cornerRadius(16.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trending npm",
                    style = TextStyle(
                        color = ColorProvider(Cyan),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = "Sync",
                    modifier = GlanceModifier
                        .background(CardSlate)
                        .cornerRadius(8.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    style = TextStyle(
                        color = ColorProvider(Emerald),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            Spacer(modifier = GlanceModifier.height(6.dp))
            if (packages.isEmpty()) {
                Box(
                    modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Open Discover or tap Sync to cache trending npm packages",
                        style = TextStyle(color = ColorProvider(TextMuted), fontSize = 11.sp)
                    )
                }
            } else {
                packages.forEach { pkg ->
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .background(CardSlate)
                            .cornerRadius(8.dp)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "◆",
                            style = TextStyle(color = ColorProvider(Cyan), fontSize = 9.sp)
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = pkg.fullName,
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = ColorProvider(TextPrimary),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = "v${pkg.latestVersion.take(7)}",
                            style = TextStyle(color = ColorProvider(TextMuted), fontSize = 9.sp)
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = "${TimeFormatting.formatCompactCount(pkg.starsOrDownloads)}/wk",
                            style = TextStyle(
                                color = ColorProvider(Emerald),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.defaultWeight())
            }
            Text(
                text = if (lastCached > 0L) "Offline cache · ${TimeFormatting.relativeTime(lastCached)}"
                else "Offline cache ready",
                style = TextStyle(color = ColorProvider(TextMuted), fontSize = 9.sp)
            )
        }
    }
}

private data class RepoUpdateRow(
    val title: String,
    val subtitle: String,
    val timestampLabel: String,
    val accent: Color
)

/**
 * Quick-glance widget showing recent repository updates, releases, and CI transitions.
 */
class RepoUpdatesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val (rows, failingCount, totalWatched) = withContext(Dispatchers.IO) {
            val db = RepoPulseDatabase.getInstance(context)
            val alerts: List<AlertEventEntity> = db.alertEventDao().getRecent(4)
            val watched: List<WatchedItemEntity> = db.watchedItemDao().getAll()
            val mapped = if (alerts.isNotEmpty()) {
                alerts.map { alert ->
                    val type = runCatching { AlertType.valueOf(alert.alertType) }.getOrNull()
                    val (label, color) = when (type) {
                        AlertType.CI_FAILURE -> "CI FAIL" to Coral
                        AlertType.CI_RECOVERY -> "CI PASS" to Emerald
                        AlertType.NEW_RELEASE -> "RELEASE" to Cyan
                        AlertType.TOPIC_UPDATE -> "TOPIC" to Amber
                        null -> "UPDATE" to TextMuted
                    }
                    RepoUpdateRow(
                        title = alert.itemTitle,
                        subtitle = label,
                        timestampLabel = TimeFormatting.relativeTime(alert.createdAt),
                        accent = color
                    )
                }
            } else {
                watched.take(4).map { item ->
                    val (label, color) = when (item.ciStatus) {
                        CiStatus.FAILING.name -> "FAIL" to Coral
                        CiStatus.PASSING.name -> "PASS" to Emerald
                        CiStatus.RUNNING.name -> "RUN" to Cyan
                        CiStatus.QUEUED.name -> "QUEUE" to Amber
                        else -> item.latestVersion.take(8) to TextMuted
                    }
                    RepoUpdateRow(
                        title = item.fullName,
                        subtitle = label,
                        timestampLabel = TimeFormatting.relativeTime(item.lastSyncedAt),
                        accent = color
                    )
                }
            }
            Triple(mapped, watched.count { it.ciStatus == CiStatus.FAILING.name }, watched.size)
        }
        provideContent {
            RepoUpdatesContent(rows, failingCount, totalWatched)
        }
    }

    @Composable
    private fun RepoUpdatesContent(
        rows: List<RepoUpdateRow>,
        failingCount: Int,
        totalWatched: Int
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(BgObsidian)
                .cornerRadius(16.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Repo Updates",
                    style = TextStyle(
                        color = ColorProvider(Emerald),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = "Sync",
                    modifier = GlanceModifier
                        .background(CardSlate)
                        .cornerRadius(8.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    style = TextStyle(
                        color = ColorProvider(Cyan),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            Spacer(modifier = GlanceModifier.height(6.dp))
            if (rows.isEmpty()) {
                Box(
                    modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Watch repositories to track CI and release updates here",
                        style = TextStyle(color = ColorProvider(TextMuted), fontSize = 11.sp)
                    )
                }
            } else {
                rows.forEach { row ->
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .background(CardSlate)
                            .cornerRadius(8.dp)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "●",
                            style = TextStyle(color = ColorProvider(row.accent), fontSize = 9.sp)
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = row.title,
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = ColorProvider(TextPrimary),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = row.subtitle,
                            style = TextStyle(
                                color = ColorProvider(row.accent),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = row.timestampLabel,
                            style = TextStyle(color = ColorProvider(TextMuted), fontSize = 9.sp)
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.defaultWeight())
            }
            val footerColor = if (failingCount > 0) Coral else TextMuted
            Text(
                text = if (failingCount > 0) "$totalWatched watched · $failingCount failing CI"
                else "$totalWatched watched · all synced locally",
                style = TextStyle(color = ColorProvider(footerColor), fontSize = 9.sp)
            )
        }
    }
}

class TrendingNpmWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TrendingNpmWidget()
}

class RepoUpdatesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RepoUpdatesWidget()
}
