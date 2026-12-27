package com.cdgapp.plexoh.data.sniffer

import com.cdgapp.plexoh.domain.model.DetectedStream
import com.cdgapp.plexoh.domain.model.MediaCategory
import com.cdgapp.plexoh.domain.model.MediaFormatOption
import com.cdgapp.plexoh.domain.model.SnifferAudioFormatFilter
import com.cdgapp.plexoh.domain.model.SnifferDurationFilter
import com.cdgapp.plexoh.domain.model.SnifferFilterConfig
import com.cdgapp.plexoh.domain.model.SnifferMediaTypeFilter
import com.cdgapp.plexoh.domain.model.SnifferQualityFilter
import com.cdgapp.plexoh.domain.model.StreamProtocol
import com.cdgapp.plexoh.testutil.FakeShieldFilterProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RealStreamSnifferEngineTest {

    private lateinit var shield: FakeShieldFilterProvider
    private lateinit var engine: RealStreamSnifferEngine

    @Before
    fun setUp() {
        shield = FakeShieldFilterProvider()
        engine = RealStreamSnifferEngine(shieldFilterProvider = shield, baseHttpClient = OkHttpClient())
    }

    @After
    fun tearDown() {
        engine.release()
    }

    @Test
    fun detectsProtocolsFiltersSegmentsAndRespectsShieldBlocks() {
        assertNull(engine.inspectNetworkRequest("https://cdn.example.com/seg_001.ts", "video/mp2t"))
        assertNull(engine.inspectNetworkRequest("https://cdn.example.com/chunk-12.m4s"))
        assertNull(engine.inspectNetworkRequest("https://cdn.example.com/favicon.ico", "image/x-icon"))

        shield.blockedHosts = setOf("ads.example.com")
        assertNull(engine.inspectNetworkRequest("https://ads.example.com/promo.mp4", "video/mp4"))

        val mp4 = engine.inspectNetworkRequest(
            url = "https://cdn.example.com/movie_1080p.mp4?fbclid=123&range=0-100",
            mimeType = "video/mp4",
            sourceTitle = "Clip 1080p"
        )
        assertNotNull(mp4)
        assertEquals(StreamProtocol.MP4, mp4!!.protocol)
        assertEquals(listOf(1080), mp4.availableHeights)
        assertEquals("https://cdn.example.com/movie_1080p.mp4", mp4.url)

        val passiveImg = engine.recordPassiveMedia(
            url = "https://cdn.example.com/gallery/photo_hd.jpg",
            mediaKind = "IMAGE",
            title = "Gallery HD",
            width = 1600,
            height = 1200
        )
        assertNotNull(passiveImg)
        assertTrue(passiveImg!!.isImage)
        assertEquals(1600, passiveImg.imageWidth)

        // Small UI icon image rejected
        assertNull(
            engine.recordPassiveMedia(
                url = "https://cdn.example.com/thumb_small.jpg",
                mediaKind = "IMAGE",
                width = 120,
                height = 120
            )
        )
    }

    @Test
    fun pairsMetaVideoAndAudioTracksIntoMuxableStream() {
        val headers = mapOf("Referer" to "https://www.instagram.com/reel/Cx123/")
        val audio = engine.inspectNetworkRequest(
            url = "https://video.xx.fbcdn.net/v/t66/m78/track_audio.mp4",
            mimeType = null,
            headers = headers,
            sourceTitle = "Reel"
        )
        val video = engine.inspectNetworkRequest(
            url = "https://video.xx.fbcdn.net/v/t66/m86/track_video.mp4",
            mimeType = null,
            headers = headers,
            sourceTitle = "Reel"
        )

        assertNotNull(audio)
        assertTrue(audio!!.isAudioOnly)
        assertNotNull(video)
        assertEquals("https://video.xx.fbcdn.net/v/t66/m78/track_audio.mp4", video!!.pairedAudioUrl)
        assertTrue(video.videoOptions.all { it.requiresMuxing })
    }

    @Test
    fun parsesHlsVariantsDashHeightsAndEstimatesManifestMetadata() {
        val hlsMaster = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=1280x720,CODECS="avc1.4d401f,mp4a.40.2"
            720p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3500000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            1080p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=6000000,RESOLUTION=3840x2160,CODECS="hev1.1.6.L150"
            2160p/index.m3u8
        """.trimIndent()

        assertEquals(listOf(720, 1080, 2160), engine.extractManifestHeights(hlsMaster, StreamProtocol.HLS))
        val variants = engine.extractHlsVariants(hlsMaster, "https://cdn.example.com/master.m3u8")
        assertEquals(3, variants.size)
        val best = engine.selectBestHlsVariant(hlsMaster, "https://cdn.example.com/master.m3u8")
        // Capped to MAX_DOWNLOAD_HEIGHT (1080)
        assertEquals(1080, best?.height)
        assertEquals("https://cdn.example.com/1080p/index.m3u8", best?.url)

        val audioOnlyHls = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=128000,CODECS="mp4a.40.2"
            audio/playlist.m3u8
        """.trimIndent()
        assertTrue(engine.isAudioOnlyMetaHls(audioOnlyHls))
        assertTrue(engine.analyzeHlsAudioOnlyAndThumbnail(audioOnlyHls, "https://cdn.example.com/master.m3u8").first)

        val dashXml = """
            <MPD mediaPresentationDuration="PT1M30S">
              <Period>
                <AdaptationSet mimeType="video/mp4">
                  <Representation id="1" width="1280" height="720" bandwidth="1600000"/>
                  <Representation id="2" width="1920" height="1080" bandwidth="3200000"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        assertEquals(listOf(720, 1080), engine.extractManifestHeights(dashXml, StreamProtocol.DASH))
        val (dashDur, dashBytes) = StreamManifestEstimator.estimateDashMetadata(dashXml)
        assertEquals(90L, dashDur)
        assertEquals((90L * 3_200_000L) / 8L, dashBytes)

        val mediaPlaylist = """
            #EXTM3U
            #EXTINF:10.0,
            seg1.ts
            #EXTINF:10.0,
            seg2.ts
        """.trimIndent()
        val (hlsDur, hlsBytes) = StreamManifestEstimator.estimateHlsMetadata(mediaPlaylist, fallbackBandwidthBps = 800_000L)
        assertEquals(20L, hlsDur)
        assertEquals(2_000_000L, hlsBytes)
    }

    @Test
    fun asyncManifestInspectionEnrichesDetectedStreamWithHeightsAndDuration() = runBlocking {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/master.m3u8" -> MockResponse().setBody(
                        """
                        #EXTM3U
                        #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720,CODECS="avc1.4d401f"
                        ${server.url("/v720.m3u8")}
                        """.trimIndent()
                    )
                    "/v720.m3u8" -> MockResponse().setBody(
                        """
                        #EXTM3U
                        #EXTINF:12.0,
                        seg0.ts
                        #EXTINF:12.0,
                        seg1.ts
                        """.trimIndent()
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val detected = engine.inspectNetworkRequest(
                url = server.url("/master.m3u8").toString(),
                mimeType = "application/vnd.apple.mpegurl",
                sourceTitle = "Live Replay"
            )
            assertNotNull(detected)

            var updated = engine.detectedStreams.value.firstOrNull { it.id == detected!!.id }
            repeat(30) {
                if (updated?.availableHeights?.contains(720) == true && updated?.durationSeconds == 24L) {
                    return@repeat
                }
                delay(50)
                updated = engine.detectedStreams.value.firstOrNull { it.id == detected!!.id }
            }
            assertEquals(listOf(720), updated?.availableHeights)
            assertEquals(24L, updated?.durationSeconds)
            assertEquals("720p", updated?.resolutionHint)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun manifestRedirectDoesNotForwardSensitiveHeadersAcrossOrigins() = runBlocking {
        val destination = MockWebServer()
        destination.enqueue(MockResponse().setBody("#EXTM3U\n#EXTINF:5.0,\nsegment.ts"))
        destination.start()
        val source = MockWebServer()
        source.enqueue(MockResponse().setResponseCode(302).addHeader("Location", destination.url("/redirected.m3u8")))
        source.start()
        try {
            val detected = engine.inspectNetworkRequest(
                url = source.url("/master.m3u8").toString(),
                mimeType = "application/vnd.apple.mpegurl",
                headers = mapOf(
                    "Cookie" to "session=secret",
                    "Authorization" to "Bearer secret",
                    "X-Api-Key" to "api-secret",
                    "X-Playback-Token" to "playback-secret"
                ),
                sourceTitle = "Redirected manifest"
            )
            assertNotNull(detected)
            val redirectedRequest = destination.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)
            assertNotNull("Expected the redirected manifest request", redirectedRequest)
            assertNull(redirectedRequest!!.getHeader("Cookie"))
            assertNull(redirectedRequest.getHeader("Authorization"))
            assertNull(redirectedRequest.getHeader("X-Api-Key"))
            assertNull(redirectedRequest.getHeader("X-Playback-Token"))
        } finally {
            source.shutdown()
            destination.shutdown()
        }
    }

    @Test
    fun filterStreamsRespectsMediaTypeQualityAudioFormatAndDuration() {
        val video1080 = DetectedStream(
            id = "v1080",
            url = "https://cdn.example.com/v1080.mp4",
            title = "HD Video",
            protocol = StreamProtocol.MP4,
            mimeType = "video/mp4",
            resolutionHint = "1080p",
            availableHeights = listOf(1080),
            durationSeconds = 90L,
            audioOptions = emptyList(),
            videoOptions = listOf(dummyOption())
        )
        val video480 = video1080.copy(
            id = "v480",
            url = "https://cdn.example.com/v480.mp4",
            resolutionHint = "480p",
            availableHeights = listOf(480),
            durationSeconds = 10L
        )
        val hlsAudio = video1080.copy(
            id = "ahls",
            url = "https://cdn.example.com/audio.m3u8",
            protocol = StreamProtocol.HLS,
            isAudioOnly = true,
            availableHeights = emptyList(),
            resolutionHint = null
        )
        val mp3Audio = video1080.copy(
            id = "amp3",
            url = "https://cdn.example.com/song.mp3",
            protocol = StreamProtocol.MP3,
            mimeType = "audio/mpeg",
            isAudioOnly = true,
            availableHeights = emptyList(),
            resolutionHint = null
        )
        val imageHd = video1080.copy(
            id = "img",
            url = "https://cdn.example.com/pic.jpg",
            protocol = StreamProtocol.IMAGE,
            mimeType = "image/jpeg",
            imageWidth = 1920,
            imageHeight = 1080,
            availableHeights = listOf(1080)
        )

        val all = listOf(video1080, video480, hlsAudio, mp3Audio, imageHd)

        val hdVideos = RealStreamSnifferEngine.filterStreams(
            all,
            SnifferFilterConfig(
                mediaType = SnifferMediaTypeFilter.VIDEO_ONLY,
                minQuality = SnifferQualityFilter.P720,
                minDuration = SnifferDurationFilter.MIN_60S,
                hideAudioOnlyHls = true
            )
        )
        assertEquals(listOf("v1080"), hdVideos.map { it.id })

        val onlyMp3 = RealStreamSnifferEngine.filterStreams(
            all,
            SnifferFilterConfig(
                mediaType = SnifferMediaTypeFilter.AUDIO_ONLY,
                audioFormat = SnifferAudioFormatFilter.MP3
            )
        )
        assertEquals(listOf("amp3"), onlyMp3.map { it.id })

        val onlyImages = RealStreamSnifferEngine.filterStreams(
            all,
            SnifferFilterConfig(
                mediaType = SnifferMediaTypeFilter.IMAGES_ONLY,
                minQuality = SnifferQualityFilter.P1080
            )
        )
        assertEquals(listOf("img"), onlyImages.map { it.id })
        assertFalse(
            RealStreamSnifferEngine.filterStreams(
                all,
                SnifferFilterConfig(hideAudioOnlyHls = true)
            ).any { it.id == "ahls" }
        )
    }

    private fun dummyOption() = MediaFormatOption(
        id = "opt",
        label = "1080p MP4",
        extension = "mp4",
        category = MediaCategory.VIDEO,
        resolution = "1080p",
        estimatedSizeBytes = 100L,
        estimatedSizeLabel = "1 MB"
    )
}
