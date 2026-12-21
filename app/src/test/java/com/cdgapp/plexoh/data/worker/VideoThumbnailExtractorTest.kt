package com.cdgapp.plexoh.data.worker

import android.app.Application
import android.content.Context
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class VideoThumbnailExtractorTest {

    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun audioVideoAndImageThumbnailsUseDifferentDirectories() {
        val audio = VideoThumbnailExtractor.audioThumbnailsDir(context)
        val video = VideoThumbnailExtractor.videoThumbnailsDir(context)
        val images = VideoThumbnailExtractor.imageThumbnailsDir(context)

        assertNotEquals(audio.canonicalPath, video.canonicalPath)
        assertNotEquals(audio.canonicalPath, images.canonicalPath)
        assertNotEquals(video.canonicalPath, images.canonicalPath)
        assertTrue(audio.name == "audio")
        assertTrue(video.name == "video")
        assertTrue(images.name == "images")
    }

    @Test
    fun managedThumbnailCheckAcceptsNestedAudioVideoAndLegacyFilesOnlyInsideRoot() {
        val root = File(context.filesDir, "thumbnail-root").apply { mkdirs() }
        val audio = File(root, "audio/thumb_audio_123.jpg")
        val video = File(root, "video/thumb_123.jpg")
        val legacy = File(root, "thumb_legacy.jpg")
        val external = File(context.cacheDir, "thumb_external.jpg")

        assertTrue(VideoThumbnailExtractor.isThumbnailWithinRoot(audio, root))
        assertTrue(VideoThumbnailExtractor.isThumbnailWithinRoot(video, root))
        assertTrue(VideoThumbnailExtractor.isThumbnailWithinRoot(legacy, root))
        assertFalse(VideoThumbnailExtractor.isThumbnailWithinRoot(external, root))
        assertFalse(VideoThumbnailExtractor.isThumbnailWithinRoot(root, root))
    }
}
