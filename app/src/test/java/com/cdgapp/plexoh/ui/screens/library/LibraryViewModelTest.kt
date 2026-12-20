package com.cdgapp.plexoh.ui.screens.library

import android.app.Application
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.cdgapp.plexoh.data.cookies.PlexohCookieManager
import com.cdgapp.plexoh.data.engines.TurboHttpDownloader
import com.cdgapp.plexoh.data.engines.newpipe.NewPipeMediaEngine
import com.cdgapp.plexoh.data.engines.ytdlp.YtDlpEngineInitializer
import com.cdgapp.plexoh.data.network.NetworkConnectivityChecker
import com.cdgapp.plexoh.data.playback.MusicPlaybackController
import com.cdgapp.plexoh.data.playback.PlaybackCoordinationBus
import com.cdgapp.plexoh.data.playback.PlexohAudioEffectsManager
import com.cdgapp.plexoh.data.playback.PlexohMediaCache
import com.cdgapp.plexoh.data.preferences.PlexohPreferences
import com.cdgapp.plexoh.data.sniffer.RealStreamSnifferEngine
import com.cdgapp.plexoh.data.sniffer.YouTubeWebSnifferBridge
import com.cdgapp.plexoh.domain.contracts.MediaProcessorEngine
import com.cdgapp.plexoh.domain.model.EngineStatus
import com.cdgapp.plexoh.domain.model.LibraryItem
import com.cdgapp.plexoh.domain.model.LibrarySortOrder
import com.cdgapp.plexoh.domain.model.MediaCategory
import com.cdgapp.plexoh.domain.model.MediaFormatOption
import com.cdgapp.plexoh.domain.model.MediaProcessOutput
import com.cdgapp.plexoh.domain.model.PlatformFilter
import com.cdgapp.plexoh.domain.model.WatchLaterItem
import com.cdgapp.plexoh.security.BiometricAuthHelper
import com.cdgapp.plexoh.testutil.FakeLibraryRepository
import com.cdgapp.plexoh.testutil.FakeShieldFilterProvider
import com.cdgapp.plexoh.testutil.FakeWatchLaterDao
import com.cdgapp.plexoh.testutil.MainDispatcherRule
import com.cdgapp.plexoh.ui.state.PlexohActivityCoordinator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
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

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class LibraryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var libraryRepository: FakeLibraryRepository
    private lateinit var watchLaterDao: FakeWatchLaterDao
    private lateinit var preferences: PlexohPreferences
    private lateinit var coordinator: PlexohActivityCoordinator
    private lateinit var snifferEngine: RealStreamSnifferEngine
    private lateinit var viewModel: LibraryViewModel

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("plexoh_app_settings", Context.MODE_PRIVATE).edit().clear().commit()
        libraryRepository = FakeLibraryRepository()
        watchLaterDao = FakeWatchLaterDao()
        preferences = PlexohPreferences(context)
        coordinator = PlexohActivityCoordinator(preferences)

        val okHttp = OkHttpClient()
        val cookieManager = PlexohCookieManager(context, preferences)
        val networkChecker = NetworkConnectivityChecker(context)
        val ytDlpInitializer = YtDlpEngineInitializer(context, preferences, networkChecker, okHttp)
        snifferEngine = RealStreamSnifferEngine(FakeShieldFilterProvider(), okHttp)
        val webBridge = YouTubeWebSnifferBridge(context, cookieManager, snifferEngine, okHttp)
        val newPipeEngine = NewPipeMediaEngine(
            context = context,
            mediaProcessorEngine = NoOpProcessorEngine(),
            cookieManager = cookieManager,
            turboDownloader = TurboHttpDownloader(okHttp),
            preferences = preferences,
            networkChecker = networkChecker,
            ytDlpInitializer = ytDlpInitializer,
            youtubeWebSnifferBridge = webBridge,
            baseHttpClient = okHttp
        )
        val musicController = MusicPlaybackController(
            context = context,
            newPipeMediaEngine = newPipeEngine,
            mediaCache = PlexohMediaCache(context, preferences),
            coordinationBus = PlaybackCoordinationBus(),
            audioEffectsManager = PlexohAudioEffectsManager(),
            autoConnectController = false
        )

        viewModel = LibraryViewModel(
            libraryRepository = libraryRepository,
            watchLaterDao = watchLaterDao,
            preferences = preferences,
            activityCoordinator = coordinator,
            biometricAuthHelper = BiometricAuthHelper(context),
            musicPlaybackController = musicController
        )
    }

    @After
    fun tearDown() {
        snifferEngine.release()
    }

    @Test
    fun libraryFilterHelpersClassifyVideoAudioImageAndOtherItems() {
        val video =
            item(id = "1", category = MediaCategory.VIDEO, path = "/tmp/a.mp4", codec = "1080p")
        val flac =
            item(id = "2", category = MediaCategory.AUDIO, path = "/tmp/a.flac", codec = "FLAC Lossless")
        val legacyAudio =
            item(id = "3", category = MediaCategory.VIDEO, path = "/tmp/song.mp3", codec = "MP3")
        val image =
            item(id = "4", category = MediaCategory.IMAGE, path = "/tmp/pic.jpg", codec = "IMG")
        val other =
            item(id = "5", category = MediaCategory.OTHERS, path = "/tmp/doc.pdf", codec = "PDF")

        assertTrue(LibraryFilterHelpers.isVideoItem(video))
        assertFalse(LibraryFilterHelpers.isAudioItem(video))

        assertTrue(LibraryFilterHelpers.isAudioItem(flac))
        assertTrue(LibraryFilterHelpers.isAudioItem(legacyAudio))
        assertFalse(LibraryFilterHelpers.isVideoItem(legacyAudio))

        assertTrue(LibraryFilterHelpers.isImageItem(image))
        assertFalse(LibraryFilterHelpers.isVideoItem(image))

        assertTrue(LibraryFilterHelpers.isOtherItem(other))
        assertFalse(LibraryFilterHelpers.isVideoItem(other))
    }

    @Test
    fun selectionPlaylistCreationAndDeletionUpdateStateAndRepository() = runTest {
        val sortJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.sortOrder.collect {}
        }

        val items = listOf(
            item(id = "v1", category = MediaCategory.VIDEO, path = "/tmp/v1.mp4", codec = "1080p"),
            item(id = "v2", category = MediaCategory.VIDEO, path = "/tmp/v2.mp4", codec = "720p")
        )
        libraryRepository.setCompletedItems(items)

        viewModel.selectTab(LibraryFilterTab.VIDEO)
        viewModel.selectPlatform(PlatformFilter.YOUTUBE)
        viewModel.setSortOrder(LibrarySortOrder.SIZE_DESC)
        assertEquals(LibraryFilterTab.VIDEO, viewModel.selectedTab.value)
        assertEquals(PlatformFilter.YOUTUBE, viewModel.selectedPlatform.value)
        assertEquals(LibrarySortOrder.SIZE_DESC, viewModel.sortOrder.value)

        viewModel.toggleSelectAll(listOf("v1", "v2"))
        assertTrue(viewModel.isSelectionMode.value)
        assertEquals(setOf("v1", "v2"), viewModel.selectedItemIds.value)

        viewModel.saveSelectedToPlaylist("Mis Favoritos")
        assertEquals(2, watchLaterDao.getAllSnapshot().size)
        assertFalse(viewModel.isSelectionMode.value)

        viewModel.toggleItemSelection("v1")
        viewModel.deleteSelectedItems()
        assertEquals(listOf("v2"), libraryRepository.completedItems.value.map { it.id })
        assertTrue(viewModel.libraryFeedback.value?.contains("1") == true)

        sortJob.cancel()
    }

    @Test
    fun watchLaterItemCanBeDownloadedQueuedAndDeleted() = runTest {
        val watchItem = WatchLaterItem(
            id = "wl-1",
            title = "Track Audio",
            streamUrl = "https://cdn.example.com/track.mp3",
            protocol = "MP3",
            resolution = "320 kbps",
            playlistName = "Musica"
        )
        viewModel.downloadWatchLaterItem(watchItem)

        assertEquals(1, libraryRepository.enqueuedDownloads.size)
        assertEquals(MediaCategory.AUDIO, libraryRepository.enqueuedDownloads.first().format.category)
        assertEquals("mp3", libraryRepository.enqueuedDownloads.first().format.extension)

        viewModel.openWatchLaterInYouTubeHub(listOf(watchItem), 0)
        assertEquals("shorts", coordinator.pendingRoute.value)
    }

    private fun item(
        id: String,
        category: MediaCategory,
        path: String,
        codec: String
    ) =
        LibraryItem(
        id = id,
        title = "Item $id",
        category = category,
        resolutionOrCodec = codec,
        sizeLabel = "5 MB",
        sizeBytes = 5_000_000L,
        filePath = path,
        createdAtMillis = 100L,
        sourceUrl = "https://example.com/$id"
    )

    private class NoOpProcessorEngine : MediaProcessorEngine {
        override val processorStatus: StateFlow<EngineStatus> = MutableStateFlow(
            EngineStatus("FFmpeg", "1.0", "Hoy")
        )

        override suspend fun executeCommand(
            command: List<String>,
            onProgress: (Float) -> Unit
        ): Result<MediaProcessOutput> = Result.failure(UnsupportedOperationException())

        override suspend fun mergeAudioVideo(
            videoPath: String,
            audioPath: String,
            outputPath: String,
            onProgress: (Float) -> Unit
        ): Result<String> = Result.failure(UnsupportedOperationException())

        override suspend fun convertMedia(
            inputPath: String,
            outputPath: String,
            targetFormat: MediaFormatOption,
            onProgress: (Float) -> Unit
        ): Result<String> = Result.failure(UnsupportedOperationException())
    }
}
