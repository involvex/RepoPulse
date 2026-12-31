package dev.involvex

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.involvex.data.local.ALL_MIGRATIONS
import dev.involvex.data.local.MIGRATION_1_2
import dev.involvex.data.local.MIGRATION_2_3
import dev.involvex.data.local.MIGRATION_3_4
import dev.involvex.data.local.RepoPulseDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class RoomMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RepoPulseDatabase::class.java
    )

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun migrate1To2CreatesPendingWatchQueueAndKeepsWatchedItem() {
        val dbName = "migration-1-2.db"
        val db = helper.createDatabase(dbFile(dbName).absolutePath, 1)
        insertWatchedItem(db, id = "gh:square/okhttp")
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbFile(dbName).absolutePath, 2, true, MIGRATION_1_2)
        try {
            assertEquals(2, migrated.version)
            assertWatchedItemPresent(migrated, "gh:square/okhttp")
            assertTableExists(migrated, "pending_watch_queue")

            migrated.execSQL(
                "INSERT INTO pending_watch_queue (id, sourceType, rawInput, displayName, queuedAt) " +
                    "VALUES ('gh:square/okhttp', 'GITHUB', 'square/okhttp', 'square/okhttp', 42)"
            )
            migrated.query("SELECT queuedAt FROM pending_watch_queue WHERE id = 'gh:square/okhttp'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(42L, cursor.getLong(0))
            }
        } finally {
            migrated.close()
            deleteDbFiles(dbName)
        }
    }

    @Test
    fun migrate2To3CreatesReleaseNotesAndKeepsPendingWatch() {
        val dbName = "migration-2-3.db"
        val db = helper.createDatabase(dbFile(dbName).absolutePath, 2)
        insertWatchedItem(db, id = "gh:square/okhttp")
        db.execSQL(
            "INSERT INTO pending_watch_queue (id, sourceType, rawInput, displayName, queuedAt) " +
                "VALUES ('npm:okhttp', 'NPM', 'okhttp', 'okhttp', 7)"
        )
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbFile(dbName).absolutePath, 3, true, MIGRATION_2_3)
        try {
            assertEquals(3, migrated.version)
            assertWatchedItemPresent(migrated, "gh:square/okhttp")
            assertTableExists(migrated, "release_notes")
            assertIndexExists(migrated, "index_release_notes_watchedItemId")
            assertIndexExists(migrated, "index_release_notes_publishedAt")
            migrated.query("SELECT displayName FROM pending_watch_queue WHERE id = 'npm:okhttp'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("okhttp", cursor.getString(0))
            }
        } finally {
            migrated.close()
            deleteDbFiles(dbName)
        }
    }

    @Test
    fun migrate3To4AddsDiscoverStarsColumnsWithEmptyDefaultsAndKeepsCacheRow() {
        val dbName = "migration-3-4.db"
        val db = helper.createDatabase(dbFile(dbName).absolutePath, 3)
        insertDiscoverCache(db, id = "gh:android/compose")
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbFile(dbName).absolutePath, 4, true, MIGRATION_3_4)
        try {
            assertEquals(4, migrated.version)
            migrated.query(
                "SELECT pushedAt, latestReleaseTag, latestReleasePublishedAt " +
                    "FROM discover_cache WHERE id = 'gh:android/compose'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("", cursor.getString(0))
                assertEquals("", cursor.getString(1))
                assertEquals("", cursor.getString(2))
            }
        } finally {
            migrated.close()
            deleteDbFiles(dbName)
        }
    }

    @Test
    fun migrate1To4ViaRoomBuilderPreservesUserData() = runBlocking {
        val dbName = "migration-1-4.db"
        val db = helper.createDatabase(dbFile(dbName).absolutePath, 1)
        insertWatchedItem(db, id = "gh:square/okhttp")
        insertDiscoverCache(db, id = "gh:android/compose")
        db.close()

        val roomDb = Room.databaseBuilder(context, RepoPulseDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(4, roomDb.openHelper.readableDatabase.version)

            val watched = roomDb.watchedItemDao().getById("gh:square/okhttp")
            assertEquals("square/okhttp", watched?.fullName)
            assertEquals(true, watched?.isPinned)

            val cached = roomDb.discoverCacheDao().getById("gh:android/compose")
            assertEquals("android/compose", cached?.fullName)
            assertEquals("", cached?.pushedAt)
            assertEquals("", cached?.latestReleaseTag)
            assertEquals("", cached?.latestReleasePublishedAt)

            assertTrue(roomDb.pendingWatchDao().getAll().isEmpty())
            assertTrue(roomDb.releaseNoteDao().getNotesForItem("gh:square/okhttp").isEmpty())
        } finally {
            roomDb.close()
            deleteDbFiles(dbName)
        }
    }

    private fun dbFile(dbName: String): File {
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        return file
    }

    private fun deleteDbFiles(dbName: String) {
        val path = context.getDatabasePath(dbName).path
        File(path).delete()
        File("$path-wal").delete()
        File("$path-shm").delete()
        File("$path-journal").delete()
    }

    private fun assertTableExists(db: SupportSQLiteDatabase, table: String) {
        db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = '$table'").use { cursor ->
            assertTrue("table $table should exist", cursor.moveToFirst())
        }
    }

    private fun assertIndexExists(db: SupportSQLiteDatabase, index: String) {
        db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND name = '$index'").use { cursor ->
            assertTrue("index $index should exist", cursor.moveToFirst())
        }
    }

    private fun assertWatchedItemPresent(db: SupportSQLiteDatabase, id: String) {
        db.query("SELECT fullName FROM watched_items WHERE id = '$id'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(id.removePrefix("gh:"), cursor.getString(0))
        }
    }

    private fun insertWatchedItem(db: SupportSQLiteDatabase, id: String) {
        val fullName = id.removePrefix("gh:")
        db.execSQL(
            "INSERT INTO watched_items (id, sourceType, fullName, description, ownerOrScope, " +
                "languageOrKeywords, starsOrDownloads, weeklyDownloadTrendJson, latestVersion, " +
                "latestReleaseSummary, ciStatus, openIssuesCount, defaultBranch, isPinned, " +
                "notificationsEnabled, lastSyncedAt, htmlUrl) VALUES (" +
                "'$id', 'GITHUB', '$fullName', 'HTTP client', 'square', 'Kotlin', 100, '[]', " +
                "'v1.0.0', 'Initial', 'PASSING', 0, 'main', 1, 1, 1, 'https://github.com/$fullName')"
        )
    }

    private fun insertDiscoverCache(db: SupportSQLiteDatabase, id: String) {
        val fullName = id.removePrefix("gh:")
        db.execSQL(
            "INSERT INTO discover_cache (id, sourceType, fullName, description, ownerOrScope, " +
                "languageOrKeywords, starsOrDownloads, latestVersion, htmlUrl, cacheKey, cachedAt) VALUES (" +
                "'$id', 'GITHUB', '$fullName', 'cached', 'android', 'Kotlin', 10, '', " +
                "'https://github.com/$fullName', 'GITHUB:compose', 1)"
        )
    }
}
