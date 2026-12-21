package dev.involvex.data.repository

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object TimeFormatting {
    private val isoFormats = listOf(
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX"
    )

    fun parseIsoToEpochMs(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        for (pattern in isoFormats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val parsed = sdf.parse(iso)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return 0L
    }

    fun formatDateDaysAgo(daysAgo: Int): String {
        val millis = System.currentTimeMillis() - (daysAgo.toLong() * 24L * 60L * 60L * 1000L)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    fun relativeTime(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs <= 0L) return "Never"
        val diffSec = abs(nowMs - epochMs) / 1000L
        return when {
            diffSec < 45L -> "just now"
            diffSec < 3600L -> "${diffSec / 60L}m ago"
            diffSec < 86400L -> "${diffSec / 3600L}h ago"
            diffSec < 604800L -> "${diffSec / 86400L}d ago"
            else -> {
                val sdf = SimpleDateFormat("MMM d", Locale.US)
                sdf.format(Date(epochMs))
            }
        }
    }

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return "—"
        val mins = seconds / 60L
        val secs = seconds % 60L
        return when {
            mins >= 60L -> "${mins / 60L}h ${mins % 60L}m"
            mins > 0L -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun formatCompactCount(value: Long): String {
        return when {
            value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
            value >= 1_000L -> String.format(Locale.US, "%.1fk", value / 1_000.0)
            else -> value.toString()
        }
    }

    fun encodeTrend(values: List<Long>): String =
        values.joinToString(prefix = "[", postfix = "]", separator = ",")

    fun decodeTrend(json: String): List<Long> {
        val cleaned = json.trim().removePrefix("[").removeSuffix("]")
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split(",").mapNotNull { it.trim().toLongOrNull() }
    }
}
