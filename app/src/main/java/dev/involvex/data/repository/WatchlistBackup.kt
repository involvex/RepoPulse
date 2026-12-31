package dev.involvex.data.repository

import dev.involvex.data.local.AppPreferences
import dev.involvex.data.local.SavedFilterEntity
import dev.involvex.data.local.ThemeMode
import dev.involvex.data.local.WatchedItemEntity
import org.json.JSONArray
import org.json.JSONObject

internal data class BackupWatchItem(
    val sourceType: String,
    val fullName: String,
    val isPinned: Boolean,
    val notificationsEnabled: Boolean
)

internal data class BackupSavedFilter(
    val label: String,
    val sourceFilter: String,
    val ciFilter: String,
    val sortOrder: String,
    val query: String
) {
    fun matches(entity: SavedFilterEntity): Boolean {
        return entity.label == label &&
            entity.sourceFilter == sourceFilter &&
            entity.ciFilter == ciFilter &&
            entity.sortOrder == sortOrder &&
            entity.query == query
    }
}

internal data class BackupPreferences(
    val pollIntervalMinutes: Int? = null,
    val notifyCiFailures: Boolean? = null,
    val notifyCiRecoveries: Boolean? = null,
    val notifyNewReleases: Boolean? = null,
    val themeMode: ThemeMode? = null,
    val showCiTab: Boolean? = null,
    val githubUsername: String? = null,
    val starsViewMode: String? = null,
    val selectedStarListId: String? = null
)

internal data class ParsedBackup(
    val version: Int,
    val items: List<BackupWatchItem>,
    val savedFilters: List<BackupSavedFilter>,
    val preferences: BackupPreferences?
)

internal class UnsupportedBackupVersionException(val version: Int) : Exception(
    "Unsupported backup version $version."
)

internal object WatchlistBackup {
    const val CURRENT_VERSION = 2

    fun encode(
        items: List<WatchedItemEntity>,
        savedFilters: List<SavedFilterEntity>,
        preferences: AppPreferences,
        exportedAtEpochMs: Long
    ): String {
        val itemArray = JSONArray()
        items.forEach { item ->
            itemArray.put(
                JSONObject()
                    .put("sourceType", item.sourceType)
                    .put("fullName", item.fullName)
                    .put("isPinned", item.isPinned)
                    .put("notificationsEnabled", item.notificationsEnabled)
            )
        }
        val filterArray = JSONArray()
        savedFilters.forEach { filter ->
            filterArray.put(
                JSONObject()
                    .put("label", filter.label)
                    .put("sourceFilter", filter.sourceFilter)
                    .put("ciFilter", filter.ciFilter)
                    .put("sortOrder", filter.sortOrder)
                    .put("query", filter.query)
            )
        }
        val prefsJson = JSONObject()
            .put("pollIntervalMinutes", preferences.pollIntervalMinutes)
            .put("notifyCiFailures", preferences.notifyCiFailures)
            .put("notifyCiRecoveries", preferences.notifyCiRecoveries)
            .put("notifyNewReleases", preferences.notifyNewReleases)
            .put("themeMode", preferences.themeMode.name)
            .put("showCiTab", preferences.showCiTab)
            .put("githubUsername", preferences.githubUsername)
            .put("starsViewMode", preferences.starsViewMode)
            .put("selectedStarListId", preferences.selectedStarListId)
        return JSONObject()
            .put("version", CURRENT_VERSION)
            .put("app", "RepoPulse")
            .put("exportedAtEpochMs", exportedAtEpochMs)
            .put("items", itemArray)
            .put("savedFilters", filterArray)
            .put("preferences", prefsJson)
            .toString(2)
    }

    fun parse(json: String): ParsedBackup {
        val root = JSONObject(json)
        val version = root.optInt("version", 1)
        if (version > CURRENT_VERSION) {
            throw UnsupportedBackupVersionException(version)
        }
        val itemsJson = root.optJSONArray("items")
            ?: throw IllegalArgumentException("Backup is missing items.")
        val items = buildList {
            for (i in 0 until itemsJson.length()) {
                val obj = itemsJson.getJSONObject(i)
                add(
                    BackupWatchItem(
                        sourceType = obj.optString("sourceType"),
                        fullName = obj.optString("fullName"),
                        isPinned = obj.optBoolean("isPinned", false),
                        notificationsEnabled = obj.optBoolean("notificationsEnabled", true)
                    )
                )
            }
        }
        if (version < CURRENT_VERSION) {
            return ParsedBackup(version = version, items = items, savedFilters = emptyList(), preferences = null)
        }
        val filters = if (root.has("savedFilters") && !root.isNull("savedFilters")) {
            val filterJson = root.optJSONArray("savedFilters")
                ?: throw IllegalArgumentException("Backup savedFilters must be an array.")
            buildList {
                for (i in 0 until filterJson.length()) {
                    val obj = filterJson.getJSONObject(i)
                    val label = obj.optString("label").trim()
                    if (label.isBlank()) continue
                    add(
                        BackupSavedFilter(
                            label = label,
                            sourceFilter = obj.optString("sourceFilter"),
                            ciFilter = obj.optString("ciFilter"),
                            sortOrder = obj.optString("sortOrder"),
                            query = obj.optString("query")
                        )
                    )
                }
            }
        } else {
            emptyList()
        }
        val preferences = if (root.has("preferences") && !root.isNull("preferences")) {
            val prefsJson = root.optJSONObject("preferences")
                ?: throw IllegalArgumentException("Backup preferences must be an object.")
            parsePreferences(prefsJson)
        } else {
            null
        }
        return ParsedBackup(
            version = version,
            items = items,
            savedFilters = filters,
            preferences = preferences
        )
    }

    private fun parsePreferences(prefsJson: JSONObject): BackupPreferences {
        val themeMode = if (prefsJson.has("themeMode") && !prefsJson.isNull("themeMode")) {
            runCatching { ThemeMode.valueOf(prefsJson.optString("themeMode")) }.getOrNull()
        } else {
            null
        }
        return BackupPreferences(
            pollIntervalMinutes = prefsJson.optionalInt("pollIntervalMinutes"),
            notifyCiFailures = prefsJson.optionalBoolean("notifyCiFailures"),
            notifyCiRecoveries = prefsJson.optionalBoolean("notifyCiRecoveries"),
            notifyNewReleases = prefsJson.optionalBoolean("notifyNewReleases"),
            themeMode = themeMode,
            showCiTab = prefsJson.optionalBoolean("showCiTab"),
            githubUsername = prefsJson.optionalString("githubUsername"),
            starsViewMode = prefsJson.optionalString("starsViewMode"),
            selectedStarListId = prefsJson.optionalString("selectedStarListId")
        )
    }

    private fun JSONObject.optionalInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return optInt(key)
    }

    private fun JSONObject.optionalBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        return optBoolean(key)
    }

    private fun JSONObject.optionalString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key)
    }
}
