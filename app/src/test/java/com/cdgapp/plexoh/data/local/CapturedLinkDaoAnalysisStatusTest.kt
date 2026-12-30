package com.cdgapp.plexoh.data.local

import android.app.Application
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
class CapturedLinkDaoAnalysisStatusTest {
    private lateinit var database: PlexohDatabase
    private lateinit var dao: CapturedLinkDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            PlexohDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = database.capturedLinkDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun cancellationResetMakesAnalyzingRowRetryableAndClearsError() = runTest {
        dao.insertIgnore(
            CapturedLinkEntity(
                id = "capture-cancelled",
                rawUrl = "https://example.org/video",
                normalizedUrl = "https://example.org/video",
                platform = "WEB",
                analysisStatus = "ANALYZING",
                analysisError = "stale error"
            )
        )

        assertEquals(1, dao.resetAnalysisToPending("capture-cancelled"))
        val updated = dao.getById("capture-cancelled")
        assertEquals("PENDING", updated?.analysisStatus)
        assertNull(updated?.analysisError)
    }

    @Test
    fun cancellationResetDoesNotOverwriteAlreadyPersistedResult() = runTest {
        dao.insertIgnore(
            CapturedLinkEntity(
                id = "capture-ready",
                rawUrl = "https://example.org/video",
                normalizedUrl = "https://example.org/video",
                platform = "WEB",
                analysisStatus = "READY",
                titleHint = "Persisted result"
            )
        )

        assertEquals(0, dao.resetAnalysisToPending("capture-ready"))
        val updated = dao.getById("capture-ready")
        assertEquals("READY", updated?.analysisStatus)
        assertEquals("Persisted result", updated?.titleHint)
    }
}
