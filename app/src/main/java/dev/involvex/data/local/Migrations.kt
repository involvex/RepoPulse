package dev.involvex.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit Room migrations so schema updates keep local user data.
 *
 * History (exported schemas live in `app/schemas/dev.involvex.data.local.RepoPulseDatabase/`):
 * - 1 -> 2: add `pending_watch_queue` table (offline watch queue).
 * - 2 -> 3: add `release_notes` table with watched-item/published-at indices.
 * - 3 -> 4: add `pushedAt`, `latestReleaseTag`, and `latestReleasePublishedAt`
 *   columns to `discover_cache` (Stars cache fields, default empty string).
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pending_watch_queue` " +
                "(`id` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `rawInput` TEXT NOT NULL, " +
                "`displayName` TEXT NOT NULL, `queuedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `release_notes` " +
                "(`id` TEXT NOT NULL, `watchedItemId` TEXT NOT NULL, `version` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `bodyMarkdown` TEXT NOT NULL, `publishedAt` INTEGER NOT NULL, " +
                "`htmlUrl` TEXT NOT NULL, `cachedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_release_notes_watchedItemId` " +
                "ON `release_notes` (`watchedItemId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_release_notes_publishedAt` " +
                "ON `release_notes` (`publishedAt`)"
        )
    }
}

val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `discover_cache` ADD COLUMN `pushedAt` TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL(
            "ALTER TABLE `discover_cache` ADD COLUMN `latestReleaseTag` TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL(
            "ALTER TABLE `discover_cache` ADD COLUMN `latestReleasePublishedAt` TEXT NOT NULL DEFAULT ''"
        )
    }
}

val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
