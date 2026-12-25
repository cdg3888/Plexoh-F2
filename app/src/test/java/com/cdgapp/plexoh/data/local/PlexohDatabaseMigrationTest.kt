package com.cdgapp.plexoh.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class PlexohDatabaseMigrationTest {

    private val dbName = "plexoh-migration-test.db"
    private lateinit var context: Context
    private var migratedDb: PlexohDatabase? = null

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        migratedDb?.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun migratesFromVersion1ThroughVersion8PreservingDataAndPassingRoomValidation() = runTest {
        createVersion1DatabaseWithSeedRow()

        val db = Room.databaseBuilder(context, PlexohDatabase::class.java, dbName)
            .addMigrations(
                PlexohDatabase.MIGRATION_1_2,
                PlexohDatabase.MIGRATION_2_3,
                PlexohDatabase.MIGRATION_3_4,
                PlexohDatabase.MIGRATION_4_5,
                PlexohDatabase.MIGRATION_5_6,
                PlexohDatabase.MIGRATION_6_7,
                PlexohDatabase.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()
        migratedDb = db

        val migratedItem = db.downloadDao().getById("dl-v1")
        assertNotNull(migratedItem)
        assertEquals("Clip v1", migratedItem!!.title)
        assertEquals("WEB", migratedItem.platform)
        assertEquals(0L, migratedItem.durationSeconds)
        assertEquals(0L, migratedItem.downloadedBytes)

        val migratedBatch = db.bulkBatchDao().getById("batch-v1")
        assertNotNull(migratedBatch)
        assertEquals("Mix", migratedBatch!!.folderName)

        // Verify all new tables from v2..v8 are usable after migration
        db.favoriteSiteDao().upsert(
            FavoriteSiteEntity(id = "fav-1", title = "Docs", url = "https://example.org", createdAtMillis = 100L)
        )
        assertEquals("Docs", db.favoriteSiteDao().findByUrl("https://example.org")?.title)

        db.capturedLinkDao().upsertAll(
            listOf(
                CapturedLinkEntity(
                    id = "cap-1",
                    rawUrl = "https://youtu.be/abc",
                    normalizedUrl = "https://youtu.be/abc",
                    platform = "YOUTUBE",
                    canonicalMediaKey = "yt:abc",
                    capturedAtMillis = 100L
                )
            )
        )
        assertNotNull(db.capturedLinkDao().findByUrlOrCanonicalKey("https://youtube.com/watch?v=abc", "yt:abc"))

        db.shieldAllowlistDao().insertHost(ShieldAllowlistEntity(host = "trusted.org", addedAtMillis = 100L))
        assertEquals(listOf("trusted.org"), db.shieldAllowlistDao().getAllHostsSnapshot())

        db.youtubeHistoryDao().upsert(
            YouTubeHistoryEntity(
                sourceUrl = "https://www.youtube.com/watch?v=abc",
                title = "Sample YT",
                author = "Channel",
                watchedAtMillis = 100L
            )
        )
    }

    private fun createVersion1DatabaseWithSeedRow() {
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS download_items (
                            id TEXT NOT NULL PRIMARY KEY,
                            sourceUrl TEXT NOT NULL,
                            title TEXT NOT NULL,
                            localFilePath TEXT,
                            format TEXT NOT NULL,
                            resolution TEXT NOT NULL,
                            sizeBytes INTEGER NOT NULL,
                            category TEXT NOT NULL,
                            status TEXT NOT NULL,
                            progress INTEGER NOT NULL,
                            speedLabel TEXT,
                            errorMessage TEXT,
                            batchId TEXT,
                            outputDirectory TEXT,
                            createdAtMillis INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_download_items_sourceUrl ON download_items(sourceUrl)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_download_items_batchId ON download_items(batchId)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS bulk_batches (
                            id TEXT NOT NULL PRIMARY KEY,
                            folderName TEXT NOT NULL,
                            quality TEXT NOT NULL,
                            totalLinks INTEGER NOT NULL,
                            downloadedCount INTEGER NOT NULL,
                            skippedDuplicateCount INTEGER NOT NULL,
                            failedCount INTEGER NOT NULL,
                            createdAtMillis INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(
                    db: SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val writable = helper.writableDatabase
            writable.execSQL(
                """
                INSERT INTO download_items (
                    id, sourceUrl, title, localFilePath, format, resolution, sizeBytes,
                    category, status, progress, speedLabel, errorMessage, batchId, outputDirectory, createdAtMillis
                ) VALUES (
                    'dl-v1', 'https://example.com/v1.mp4', 'Clip v1', '/tmp/v1.mp4', 'mp4', '720p', 1024,
                    'VIDEO', 'COMPLETED', 100, 'Completado', NULL, 'batch-v1', '/tmp', 5000
                )
                """.trimIndent()
            )
            writable.execSQL(
                """
                INSERT INTO bulk_batches (
                    id, folderName, quality, totalLinks, downloadedCount, skippedDuplicateCount, failedCount, createdAtMillis
                ) VALUES ('batch-v1', 'Mix', '720p', 1, 1, 0, 0, 5000)
                """.trimIndent()
            )
        }
    }
}
