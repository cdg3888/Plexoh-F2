package com.cdgapp.plexoh.ui.screens.sniffer

import android.app.Application
import android.content.Context
import com.cdgapp.plexoh.data.preferences.PlexohPreferences
import com.cdgapp.plexoh.domain.model.DetectedStream
import com.cdgapp.plexoh.domain.model.MediaCategory
import com.cdgapp.plexoh.domain.model.MediaFormatOption
import com.cdgapp.plexoh.domain.model.SnifferMediaTypeFilter
import com.cdgapp.plexoh.domain.model.StreamProtocol
import com.cdgapp.plexoh.testutil.FakeLibraryRepository
import com.cdgapp.plexoh.testutil.FakeStreamSnifferEngine
import com.cdgapp.plexoh.testutil.FakeWatchLaterDao
import com.cdgapp.plexoh.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SnifferViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var snifferEngine: FakeStreamSnifferEngine
    private lateinit var libraryRepository: FakeLibraryRepository
    private lateinit var preferences: PlexohPreferences
    private lateinit var watchLaterDao: FakeWatchLaterDao
    private lateinit var viewModel: SnifferViewModel

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("plexoh_app_settings", Context.MODE_PRIVATE).edit().clear().commit()
        snifferEngine = FakeStreamSnifferEngine()
        libraryRepository = FakeLibraryRepository()
        preferences = PlexohPreferences(context)
        watchLaterDao = FakeWatchLaterDao()
        viewModel = SnifferViewModel(snifferEngine, libraryRepository, preferences, watchLaterDao)
    }

    @Test
    fun groupsVariantsAndFiltersShortVideoSegmentsUnderTwoSeconds() = runTest {
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.groupedStreams.collect {}
        }

        val v720 = sampleStream(
            id = "s-720",
            title = "Mi Video (720p)",
            url = "https://cdn.example.com/v.mp4?q=720",
            resolution = "720p",
            duration = 30L
        )
        val v1080 = sampleStream(
            id = "s-1080",
            title = "Mi Video (1080p)",
            url = "https://cdn.example.com/v.mp4?q=1080",
            resolution = "1080p",
            duration = 30L
        )
        val tinyAd = sampleStream(
            id = "s-tiny",
            title = "Bumper",
            url = "https://cdn.example.com/bumper.mp4",
            resolution = "480p",
            duration = 2L
        )

        snifferEngine.setStreams(listOf(v720, v1080, tinyAd))

        val groups = viewModel.groupedStreams.value
        assertEquals(1, groups.size)
        assertEquals("1080p", groups.first().bestResolution)
        assertEquals(2, groups.first().variants.size)
        job.cancel()
    }

    @Test
    fun updatesFilterPreferencesSelectionAndEnqueuesBestVariant() = runTest {
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.groupedStreams.collect {}
        }
        val filterJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.filterConfig.collect {}
        }

        val pairedStream = sampleStream(
            id = "meta-1",
            title = "Reel Social",
            url = "https://cdn.example.com/video.mp4",
            resolution = "1080p",
            duration = 25L,
            pairedAudioUrl = "https://cdn.example.com/audio.aac",
            headers = mapOf("Referer" to "https://www.instagram.com/")
        )
        snifferEngine.setStreams(listOf(pairedStream))
        preferences.setDomainDirectDownload("cdn.example.com", true)

        viewModel.setMediaTypeFilter(SnifferMediaTypeFilter.VIDEO_ONLY)
        assertEquals(SnifferMediaTypeFilter.VIDEO_ONLY, viewModel.filterConfig.value.mediaType)

        val groups = viewModel.groupedStreams.value
        viewModel.toggleSelectAll(groups)
        assertEquals(setOf("meta-1"), viewModel.uiState.value.selectedIds)

        viewModel.toggleSelectAll(groups)
        assertTrue(viewModel.uiState.value.selectedIds.isEmpty())

        viewModel.downloadBestVariant(groups.first())
        assertEquals(1, libraryRepository.enqueuedDownloads.size)
        assertEquals("https://cdn.example.com/audio.aac", libraryRepository.enqueuedDownloads.first().secondarySourceUrl)

        job.cancel()
        filterJob.cancel()
    }

    @Test
    fun savesPendingStreamsToWatchLaterPlaylist() = runTest {
        val stream = sampleStream(
            id = "wl-1",
            title = "Tutorial",
            url = "https://cdn.example.com/tut.m3u8",
            resolution = "720p",
            duration = 120L
        )
        viewModel.openPlaylistDialogForSingle(stream)
        assertTrue(viewModel.uiState.value.showPlaylistDialog)

        viewModel.savePendingToWatchLater("  Favoritos  ")

        val saved = watchLaterDao.getAllSnapshot()
        assertEquals(1, saved.size)
        assertEquals("Favoritos", saved.first().playlistName)
        assertEquals("Tutorial", saved.first().title)
        assertFalse(viewModel.uiState.value.showPlaylistDialog)
    }

    private fun sampleStream(
        id: String,
        title: String,
        url: String,
        resolution: String,
        duration: Long,
        pairedAudioUrl: String? = null,
        headers: Map<String, String> = emptyMap()
    ) = DetectedStream(
        id = id,
        url = url,
        title = title,
        protocol = StreamProtocol.MP4,
        mimeType = "video/mp4",
        resolutionHint = resolution,
        availableHeights = listOf(resolution.filter(Char::isDigit).toIntOrNull() ?: 720),
        headers = headers,
        pairedAudioUrl = pairedAudioUrl,
        durationSeconds = duration,
        audioOptions = emptyList(),
        videoOptions = listOf(
            MediaFormatOption(
                id = "opt-$id",
                label = "$resolution MP4",
                extension = "mp4",
                category = MediaCategory.VIDEO,
                resolution = resolution,
                estimatedSizeBytes = 10_000L,
                estimatedSizeLabel = "10 KB"
            )
        )
    )
}
