package com.cdgapp.plexoh.data.worker

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun boundedContentCopyStopsAtConfiguredLimit() {
        val input = ByteArrayInputStream(ByteArray(32) { it.toByte() })
        val output = ByteArrayOutputStream()

        assertFalse(VideoThumbnailExtractor.copyInputBounded(input, output, 12L))
        assertEquals(12, output.size())
    }

    @Test
    fun boundedContentCopyAcceptsSourceWithinLimit() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val output = ByteArrayOutputStream()

        assertTrue(VideoThumbnailExtractor.copyInputBounded(ByteArrayInputStream(bytes), output, 4L))
        assertTrue(bytes.contentEquals(output.toByteArray()))
    }

    @Test
    fun filesystemPathResolverDecodesFileUrisAndRejectsNonFilesystemUris() {
        assertEquals(
            "/storage/emulated/0/Download/video file.mp4",
            VideoThumbnailExtractor.resolveFilesystemPathOrNull(
                "file:///storage/emulated/0/Download/video%20file.mp4"
            )
        )
        assertEquals(
            "/storage/emulated/0/Download/Música.mp4",
            VideoThumbnailExtractor.resolveFilesystemPathOrNull(
                "file:///storage/emulated/0/Download/M%C3%BAsica.mp4"
            )
        )
        assertNull(
            VideoThumbnailExtractor.resolveFilesystemPathOrNull("content://media/external/video/media/42")
        )
        assertTrue(VideoThumbnailExtractor.resolveFilesystemPathOrNull("https://example.com/video.mp4") == null)
    }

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
    fun jpegThumbnailWriterProducesDecodableImageBeforeAcceptingPath() {
        val output = File(context.cacheDir, "thumbnail-valid-" + System.nanoTime() + ".jpg")
        val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(35, 120, 210))
        }

        try {
            assertTrue(VideoThumbnailExtractor.writeJpegThumbnail(bitmap, output, 82))
            assertTrue(output.isFile)
            assertTrue(output.length() > 0L)
            assertTrue(VideoThumbnailExtractor.isValidJpegThumbnail(output))
        } finally {
            bitmap.recycle()
            output.delete()
        }
    }

    @Test
    fun jpegThumbnailValidatorRejectsEmptyAndNonImageFiles() {
        val empty = File(context.cacheDir, "thumbnail-empty.jpg")
        val invalid = File(context.cacheDir, "thumbnail-invalid.jpg")
        try {
            empty.writeBytes(byteArrayOf())
            invalid.writeText("not a jpeg image")

            assertFalse(VideoThumbnailExtractor.isValidJpegThumbnail(empty))
            assertFalse(VideoThumbnailExtractor.isValidJpegThumbnail(invalid))
        } finally {
            empty.delete()
            invalid.delete()
        }
    }

    @Test
    fun jpegThumbnailValidatorRejectsTruncatedJpegEvenWithSignature() {
        val truncated = File(context.cacheDir, "thumbnail-truncated-" + System.nanoTime() + ".jpg")
        try {
            // SOI/EOI markers alone are not a decodable JPEG image.
            truncated.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            assertFalse(VideoThumbnailExtractor.isValidJpegThumbnail(truncated))
        } finally {
            truncated.delete()
        }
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
