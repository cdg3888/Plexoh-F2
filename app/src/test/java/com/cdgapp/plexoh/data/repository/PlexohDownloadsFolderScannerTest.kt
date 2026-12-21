package com.cdgapp.plexoh.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlexohDownloadsFolderScannerTest {
    @Test
    fun hlsPlaylistDetectionAcceptsM3u8NameOrExtensionCaseInsensitively() {
        assertTrue(PlexohDownloadsFolderScanner.isHlsPlaylist("playlist.m3u8"))
        assertTrue(PlexohDownloadsFolderScanner.isHlsPlaylist("M3U8"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("video.mp4"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("playlist.m3u"))
        assertFalse(PlexohDownloadsFolderScanner.isHlsPlaylist("video.mp4.m3u8.tmp"))
    }
}
