package dev.involvex

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.involvex.data.local.RepoPulseDatabase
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
class RoomSchemaSmokeTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RepoPulseDatabase::class.java
    )

    @Test
    fun exportedV4SchemaCreatesAndReopens() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "schema-smoke.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        helper.createDatabase(dbFile.absolutePath, 4).apply {
            query("SELECT name FROM sqlite_master WHERE type='table' AND name='watched_items'").use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
            close()
        }

        val roomDb = Room.databaseBuilder(context, RepoPulseDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(4, roomDb.openHelper.readableDatabase.version)
            roomDb.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='release_notes'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
        } finally {
            roomDb.close()
            context.getDatabasePath(dbName).delete()
            File(context.getDatabasePath(dbName).path + "-wal").delete()
            File(context.getDatabasePath(dbName).path + "-shm").delete()
        }
    }
}
