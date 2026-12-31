package dev.involvex.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchedItemDao {
    @Query("SELECT * FROM watched_items ORDER BY isPinned DESC, lastSyncedAt DESC")
    fun observeAll(): Flow<List<WatchedItemEntity>>

    @Query("SELECT * FROM watched_items ORDER BY isPinned DESC, lastSyncedAt DESC")
    suspend fun getAll(): List<WatchedItemEntity>

    @Query("SELECT * FROM watched_items WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<WatchedItemEntity?>

    @Query("SELECT * FROM watched_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WatchedItemEntity?

    @Query("SELECT id FROM watched_items")
    fun observeWatchedIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchedItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WatchedItemEntity>)

    @Update
    suspend fun update(item: WatchedItemEntity)

    @Query("UPDATE watched_items SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE watched_items SET notificationsEnabled = :enabled WHERE id = :id")
    suspend fun setNotificationsEnabled(id: String, enabled: Boolean)

    @Query("UPDATE watched_items SET ciStatus = :status WHERE id = :id")
    suspend fun updateCiStatus(id: String, status: String)

    @Query("DELETE FROM watched_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM watched_items")
    suspend fun count(): Int
}

@Dao
interface WorkflowRunDao {
    @Query("SELECT * FROM workflow_runs ORDER BY updatedEpochMs DESC")
    fun observeAllRuns(): Flow<List<WorkflowRunEntity>>

    @Query("SELECT * FROM workflow_runs ORDER BY updatedEpochMs DESC")
    suspend fun getAllRuns(): List<WorkflowRunEntity>

    @Query("SELECT * FROM workflow_runs WHERE watchedItemId = :itemId ORDER BY updatedEpochMs DESC")
    fun observeRunsForItem(itemId: String): Flow<List<WorkflowRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(runs: List<WorkflowRunEntity>)

    @Query("DELETE FROM workflow_runs WHERE watchedItemId = :itemId")
    suspend fun deleteForItem(itemId: String)

    @Query("DELETE FROM workflow_runs")
    suspend fun clearAll()
}

@Dao
interface AlertEventDao {
    @Query("SELECT * FROM alert_events ORDER BY createdAt DESC LIMIT 200")
    fun observeAll(): Flow<List<AlertEventEntity>>

    @Query("SELECT * FROM alert_events ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 5): List<AlertEventEntity>

    @Query("SELECT COUNT(*) FROM alert_events WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: AlertEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<AlertEventEntity>)

    @Query("UPDATE alert_events SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE alert_events SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM alert_events")
    suspend fun clearAll()
}

@Dao
interface SavedFilterDao {
    @Query("SELECT * FROM saved_filters ORDER BY id DESC")
    fun observeAll(): Flow<List<SavedFilterEntity>>

    @Query("SELECT * FROM saved_filters ORDER BY id DESC")
    suspend fun getAll(): List<SavedFilterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(filter: SavedFilterEntity)

    @Query("DELETE FROM saved_filters WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DiscoverCacheDao {
    @Query("SELECT * FROM discover_cache WHERE cacheKey = :cacheKey ORDER BY starsOrDownloads DESC")
    fun observeByCacheKey(cacheKey: String): Flow<List<DiscoverCacheEntity>>

    @Query("SELECT * FROM discover_cache WHERE cacheKey = :cacheKey ORDER BY starsOrDownloads DESC")
    suspend fun getByCacheKey(cacheKey: String): List<DiscoverCacheEntity>

    @Query("SELECT * FROM discover_cache WHERE cacheKey = :cacheKey ORDER BY cachedAt DESC")
    fun observeByCacheKeyRecent(cacheKey: String): Flow<List<DiscoverCacheEntity>>

    @Query("SELECT * FROM discover_cache WHERE cacheKey = :cacheKey ORDER BY cachedAt DESC")
    suspend fun getByCacheKeyRecent(cacheKey: String): List<DiscoverCacheEntity>

    @Query("SELECT * FROM discover_cache WHERE sourceType = :sourceType ORDER BY cachedAt DESC, starsOrDownloads DESC LIMIT :limit")
    suspend fun getLatestBySource(sourceType: String, limit: Int = 10): List<DiscoverCacheEntity>

    @Query("SELECT * FROM discover_cache WHERE sourceType = :sourceType ORDER BY cachedAt DESC, starsOrDownloads DESC LIMIT :limit")
    fun observeLatestBySource(sourceType: String, limit: Int = 10): Flow<List<DiscoverCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DiscoverCacheEntity>)

    @Query("DELETE FROM discover_cache WHERE cacheKey = :cacheKey")
    suspend fun deleteByCacheKey(cacheKey: String)

    @Query("SELECT * FROM discover_cache WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<DiscoverCacheEntity?>

    @Query("SELECT * FROM discover_cache WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DiscoverCacheEntity?

    @Query("""
        SELECT * FROM discover_cache 
        WHERE sourceType = :sourceType 
          AND starsOrDownloads >= :minStars
          AND (:q = '' OR fullName LIKE '%' || :q || '%' OR description LIKE '%' || :q || '%' OR languageOrKeywords LIKE '%' || :q || '%')
        ORDER BY starsOrDownloads DESC 
        LIMIT :limit
    """)
    suspend fun searchCache(sourceType: String, q: String, minStars: Long, limit: Int = 40): List<DiscoverCacheEntity>

    @Query("DELETE FROM discover_cache")
    suspend fun clearAll()
}

@Dao
interface PendingWatchDao {
    @Query("SELECT * FROM pending_watch_queue ORDER BY queuedAt DESC")
    fun observeAll(): Flow<List<PendingWatchEntity>>

    @Query("SELECT * FROM pending_watch_queue ORDER BY queuedAt ASC")
    suspend fun getAll(): List<PendingWatchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PendingWatchEntity)

    @Query("DELETE FROM pending_watch_queue WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM pending_watch_queue")
    suspend fun clearAll()
}

@Dao
interface ReleaseNoteDao {
    @Query("SELECT * FROM release_notes WHERE watchedItemId = :itemId ORDER BY publishedAt DESC")
    fun observeNotesForItem(itemId: String): Flow<List<ReleaseNoteEntity>>

    @Query("SELECT * FROM release_notes WHERE watchedItemId = :itemId ORDER BY publishedAt DESC")
    suspend fun getNotesForItem(itemId: String): List<ReleaseNoteEntity>

    @Query("SELECT * FROM release_notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReleaseNoteEntity?

    @Query("SELECT * FROM release_notes WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<ReleaseNoteEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notes: List<ReleaseNoteEntity>)

    @Query("DELETE FROM release_notes WHERE watchedItemId = :itemId")
    suspend fun deleteForItem(itemId: String)

    @Query("DELETE FROM release_notes")
    suspend fun clearAll()
}
