package com.cdgapp.plexoh.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DownloadDaoTerminalStateTest {
    private lateinit var context: Context
    private lateinit var database: PlexohDatabase
    private lateinit var dao: DownloadDao

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        database = Room.inMemoryDatabaseBuilder(context, PlexohDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.downloadDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun lateProgressAndStatusUpdatesDoNotOverwriteCompletedDownload() = runTest {
        dao.upsert(item(status = "COMPLETED", progress = 100, title = "Final", localFilePath = "/final.mp4"))

        dao.updateProgressUnlessTerminal(
            id = "download-1",
            progress = 25,
            sizeBytes = 200,
            downloadedBytes = 50,
            status = "DOWNLOADING",
            speedLabel = "1 MB/s",
            errorMessage = "late error"
        )
        dao.updateStatusUnlessTerminal("download-1", "FAILED", "late failure")

        val actual = dao.getById("download-1")!!
        assertEquals("COMPLETED", actual.status)
        assertEquals(100, actual.progress)
        assertEquals("Final", actual.title)
        assertEquals("/final.mp4", actual.localFilePath)
        assertNull(actual.errorMessage)
    }

    @Test
    fun lateProgressMetadataAndStatusUpdatesDoNotOverwritePausedDownload() = runTest {
        dao.upsert(item(status = "PAUSED", progress = 40, title = "Paused title"))

        dao.updateProgressUnlessTerminal(
            id = "download-1",
            progress = 90,
            sizeBytes = 900,
            downloadedBytes = 810,
            status = "DOWNLOADING",
            speedLabel = "9 MB/s",
            errorMessage = null
        )
        dao.updateMetadataUnlessTerminal(
            id = "download-1",
            title = "Late title",
            format = "mkv",
            resolution = "1080p",
            thumbnailPath = "/late.jpg",
            durationSeconds = 120
        )
        dao.updateStatusUnlessTerminal("download-1", "FAILED", "late failure")

        val actual = dao.getById("download-1")!!
        assertEquals("PAUSED", actual.status)
        assertEquals(40, actual.progress)
        assertEquals("Paused title", actual.title)
        assertEquals("mp4", actual.format)
        assertNull(actual.thumbnailPath)
        assertEquals(0L, actual.durationSeconds)
        assertNull(actual.errorMessage)
    }

    @Test
    fun nonTerminalDownloadStillAcceptsProgressMetadataAndStatusUpdates() = runTest {
        dao.upsert(item(status = "DOWNLOADING", progress = 10, title = "Initial"))

        dao.updateProgressUnlessTerminal(
            id = "download-1",
            progress = 65,
            sizeBytes = 1000,
            downloadedBytes = 650,
            status = "DOWNLOADING",
            speedLabel = "2 MB/s",
            errorMessage = null
        )
        dao.updateMetadataUnlessTerminal(
            id = "download-1",
            title = "Refreshed",
            format = "webm",
            resolution = "720p",
            thumbnailPath = "/thumb.jpg",
            durationSeconds = 35
        )
        dao.updateStatusUnlessTerminal("download-1", "FAILED", "network error")

        val actual = dao.getById("download-1")!!
        assertEquals("FAILED", actual.status)
        assertEquals(65, actual.progress)
        assertEquals("Refreshed", actual.title)
        assertEquals("webm", actual.format)
        assertEquals("720p", actual.resolution)
        assertEquals("/thumb.jpg", actual.thumbnailPath)
        assertEquals(35L, actual.durationSeconds)
        assertEquals("network error", actual.errorMessage)
    }


    @Test
    fun lateCompletionDoesNotOverwritePausedDownload() = runTest {
        dao.upsert(item(status = "PAUSED", progress = 40, title = "Paused title"))

        val changedRows = dao.markCompleted(
            id = "download-1",
            filePath = "/late.mp4",
            title = "Late completion",
            sizeBytes = 500L,
            duration = 30L,
            thumbnailPath = "/late.jpg"
        )

        val actual = dao.getById("download-1")!!
        assertEquals(0, changedRows)
        assertEquals("PAUSED", actual.status)
        assertEquals(40, actual.progress)
        assertEquals("Paused title", actual.title)
        assertNull(actual.localFilePath)
    }

    @Test
    fun markCompletedUpdatesNonTerminalDownload() = runTest {
        dao.upsert(item(status = "DOWNLOADING", progress = 75, title = "Downloading"))

        val changedRows = dao.markCompleted(
            id = "download-1",
            filePath = "/final.mp4",
            title = "Final",
            sizeBytes = 500L,
            duration = 30L,
            thumbnailPath = "/final.jpg"
        )

        val actual = dao.getById("download-1")!!
        assertEquals(1, changedRows)
        assertEquals("COMPLETED", actual.status)
        assertEquals(100, actual.progress)
        assertEquals("Final", actual.title)
        assertEquals("/final.mp4", actual.localFilePath)
    }

    private fun item(
        status: String,
        progress: Int,
        title: String,
        localFilePath: String? = null
    ) = DownloadItemEntity(
        id = "download-1",
        sourceUrl = "https://example.org/video",
        title = title,
        localFilePath = localFilePath,
        format = "mp4",
        resolution = "480p",
        sizeBytes = 100L,
        category = "VIDEO",
        status = status,
        progress = progress,
        createdAtMillis = 1L
    )
}
