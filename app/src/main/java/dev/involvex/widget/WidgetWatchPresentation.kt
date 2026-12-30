package dev.involvex.widget

import dev.involvex.data.local.CiStatus
import dev.involvex.data.local.SourceType
import dev.involvex.data.local.WatchedItemEntity

data class PulseCiCounts(
    val passing: Int,
    val failing: Int,
    val running: Int,
    val watchedCount: Int
)

data class StackRowPresentation(
    val title: String,
    val trailing: String,
    val usesCiColor: Boolean
)

object WidgetWatchPresentation {
    fun pulseCounts(items: List<WatchedItemEntity>): PulseCiCounts {
        val ciItems = items.filter { it.sourceType == SourceType.GITHUB.name }
        return PulseCiCounts(
            passing = ciItems.count { it.ciStatus == CiStatus.PASSING.name },
            failing = ciItems.count { it.ciStatus == CiStatus.FAILING.name },
            running = ciItems.count {
                it.ciStatus == CiStatus.RUNNING.name || it.ciStatus == CiStatus.QUEUED.name
            },
            watchedCount = items.size
        )
    }

    fun stackRow(item: WatchedItemEntity): StackRowPresentation {
        val isTopic = item.sourceType == SourceType.TOPIC.name
        return StackRowPresentation(
            title = if (isTopic) "#${item.fullName}" else item.fullName,
            trailing = if (isTopic) {
                item.latestVersion.ifBlank { "topic" }.take(10)
            } else {
                item.latestVersion.take(10)
            },
            usesCiColor = item.sourceType == SourceType.GITHUB.name
        )
    }
}
