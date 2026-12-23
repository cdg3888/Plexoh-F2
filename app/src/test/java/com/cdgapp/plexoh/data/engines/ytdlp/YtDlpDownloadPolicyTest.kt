package com.cdgapp.plexoh.data.engines.ytdlp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpDownloadPolicyTest {
    @Test
    fun recognizesSupportedSocialHostsAndSubdomains() {
        assertTrue(YtDlpDownloadPolicy.isYouTubeUrl("https://www.youtube.com/watch?v=abc"))
        assertTrue(YtDlpDownloadPolicy.isYouTubeUrl("https://youtu.be/abc"))
        assertTrue(YtDlpDownloadPolicy.isYouTubeUrl("https://music.youtube.com/watch?v=abc"))
        assertTrue(YtDlpDownloadPolicy.isInstagramUrl("https://www.instagram.com/reel/abc/"))
        assertTrue(YtDlpDownloadPolicy.isInstagramUrl("https://instagr.am/p/abc/"))
        assertTrue(YtDlpDownloadPolicy.isMetaSocialUrl("https://fb.watch/abc"))
        assertTrue(YtDlpDownloadPolicy.isMetaSocialUrl("https://m.facebook.com/watch/abc"))
    }

    @Test
    fun rejectsLookalikeAndCredentialSpoofedHosts() {
        assertFalse(YtDlpDownloadPolicy.isYouTubeUrl("https://youtube.com.evil.example/video"))
        assertFalse(YtDlpDownloadPolicy.isYouTubeUrl("https://notyoutube.com/watch"))
        assertFalse(YtDlpDownloadPolicy.isInstagramUrl("https://instagram.com.evil.example/reel"))
        assertFalse(YtDlpDownloadPolicy.isMetaSocialUrl("https://facebook.com.evil.example/post"))
        assertFalse(YtDlpDownloadPolicy.isYouTubeUrl("https://youtube.com@evil.example/video"))
        assertFalse(YtDlpDownloadPolicy.isMetaSocialUrl("not a URL facebook.com"))
    }
}
