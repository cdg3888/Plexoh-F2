package com.cdgapp.plexoh.data.playback

import com.cdgapp.plexoh.domain.model.LibraryItem
import com.cdgapp.plexoh.domain.model.MediaCategory
import com.cdgapp.plexoh.domain.model.VideoPlayerEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartPlayerStrategyTest {

    private fun sampleItem(
        id: String = "item-1",
        filePath: String = "/storage/emulated/0/Download/Plexoh/video.mp4",
        sourceUrl: String = "https://example.com/video.mp4",
        resolutionOrCodec: String = "1080p"
    ) = LibraryItem(
        id = id,
        title = "Sample",
        category = MediaCategory.VIDEO,
        resolutionOrCodec = resolutionOrCodec,
        sizeLabel = "10 MB",
        sizeBytes = 10_000_000L,
        filePath = filePath,
        createdAtMillis = 1L,
        sourceUrl = sourceUrl
    )

    @Test
    fun fallbackListForcesLibVlcEvenWhenMedia3IsPreferred() {
        val remoteItem = sampleItem(
            id = "vp9-1",
            filePath = "https://cdn.example.com/stream.m3u8",
            sourceUrl = "https://cdn.example.com/stream.m3u8"
        )
        val engine = SmartPlayerStrategy.decideEngine(
            item = remoteItem,
            preference = VideoPlayerEngine.MEDIA3,
            media3FallbackItemIds = setOf("vp9-1")
        )
        assertEquals(VideoPlayerEngine.LIBVLC, engine)
    }

    @Test
    fun explicitUserPreferenceOverridesAutoRouting() {
        val localItem = sampleItem(filePath = "/storage/emulated/0/Movies/local.mp4")
        assertEquals(
            VideoPlayerEngine.MEDIA3,
            SmartPlayerStrategy.decideEngine(localItem, VideoPlayerEngine.MEDIA3)
        )

        val remoteItem = sampleItem(filePath = "https://cdn.example.com/video.mp4")
        assertEquals(
            VideoPlayerEngine.LIBVLC,
            SmartPlayerStrategy.decideEngine(remoteItem, VideoPlayerEngine.LIBVLC)
        )
    }

    @Test
    fun autoRoutesDashManifestsToLibVlc() {
        val mpdItem = sampleItem(
            filePath = "https://cdn.example.com/manifest.mpd?token=1",
            sourceUrl = "https://cdn.example.com/manifest.mpd"
        )
        assertEquals(VideoPlayerEngine.LIBVLC, SmartPlayerStrategy.decideEngine(mpdItem, VideoPlayerEngine.AUTO))

        val dashBadgeItem = sampleItem(
            filePath = "https://cdn.example.com/video",
            resolutionOrCodec = "DASH"
        )
        assertEquals(VideoPlayerEngine.LIBVLC, SmartPlayerStrategy.decideEngine(dashBadgeItem, VideoPlayerEngine.AUTO))
    }

    @Test
    fun autoRoutesNetworkStreamsToMedia3AndLocalFilesToLibVlc() {
        listOf(
            "http://cdn.example.com/video.mp4",
            "https://cdn.example.com/master.m3u8",
            "rtmp://live.example.com/app/stream",
            "rtsp://cam.example.com/live"
        ).forEach { remote ->
            val item = sampleItem(filePath = remote, sourceUrl = remote)
            assertEquals(
                "Expected MEDIA3 for $remote",
                VideoPlayerEngine.MEDIA3,
                SmartPlayerStrategy.decideEngine(item, VideoPlayerEngine.AUTO)
            )
        }

        listOf(
            "/storage/emulated/0/Download/Plexoh/clip.mp4",
            "file:///storage/emulated/0/Download/Plexoh/clip.mkv",
            "content://media/external/video/media/42"
        ).forEach { local ->
            val item =
                sampleItem(filePath = local, sourceUrl = "https://origin.example.com/clip.mp4")
            assertEquals(
                "Expected LIBVLC for $local",
                VideoPlayerEngine.LIBVLC,
                SmartPlayerStrategy.decideEngine(item, VideoPlayerEngine.AUTO)
            )
        }

        val blankPathWithRemoteSource = sampleItem(
            filePath = "",
            sourceUrl = "https://cdn.example.com/hls/master.m3u8"
        )
        assertEquals(
            VideoPlayerEngine.MEDIA3,
            SmartPlayerStrategy.decideEngine(blankPathWithRemoteSource, VideoPlayerEngine.AUTO)
        )
    }
}
