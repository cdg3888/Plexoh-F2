package com.cdgapp.plexoh.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlexohDownloadsFolderScannerTest {
    @Test
    fun pathIdentityDistinguishesDifferentFilesWithSameNameAndSize() {
        val first = PlexohDownloadsFolderScanner.buildPathIdentity("/storage/emulated/0/Download/Plexoh/a/video.mp4")
        val second = PlexohDownloadsFolderScanner.buildPathIdentity("/storage/emulated/0/Download/Plexoh/b/video.mp4")

        assertFalse(first == second)
    }

    @Test
    fun pathIdentityNormalizesFilePathAndFileUriToSameIdentity() {
        val path = "/storage/emulated/0/Download/Plexoh/video.mp4"
        val fromPath = PlexohDownloadsFolderScanner.buildPathIdentity(path)
        val fromUri = PlexohDownloadsFolderScanner.buildPathIdentity("file://$path")

        assertEquals(fromPath, fromUri)
    }

    @Test
    fun pathIdentityMapsPrimaryExternalStorageSafDocumentToFilesystemPath() {
        val path = "/storage/emulated/0/Download/Plexoh/song.mp3"
        val safUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload%2FPlexoh/document/primary%3ADownload%2FPlexoh%2Fsong.mp3"
        assertEquals(PlexohDownloadsFolderScanner.buildPathIdentity(path), PlexohDownloadsFolderScanner.buildPathIdentity(safUri))
    }

    @Test
    fun physicalPathHintUnifiesMediaStoreAndFilesystemRepresentations() {
        val path = "/storage/emulated/0/Download/Plexoh/video.mp4"
        assertEquals(
            PlexohDownloadsFolderScanner.buildPathIdentity(path),
            PlexohDownloadsFolderScanner.buildPathIdentity("content://media/external/video/media/42", physicalPathHint = path)
        )
    }

    @Test
    fun pathIdentityKeepsDistinctContentUrisSeparate() {
        val first = PlexohDownloadsFolderScanner.buildPathIdentity("content://provider/document/primary%3ADownload%2FPlexoh%2Fa.mp4")
        val second = PlexohDownloadsFolderScanner.buildPathIdentity("content://provider/document/primary%3ADownload%2FPlexoh%2Fb.mp4")

        assertFalse(first == second)
    }

    @Test
    fun hlsPlaylistDetectionAcceptsM3u8NameOrExtensionCaseInsensitively() {
        assertTrue(PlexohDownloadsFolderScanner.isHlsPlaylist("playlist.m3u8"))
        assertTrue(PlexohDownloadsFolderScanner.isHlsPlaylist("M3U8"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("video.mp4"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("playlist.m3u"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("video.mp4.m3u8.tmp"))
    }
}
