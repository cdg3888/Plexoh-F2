package com.cdgapp.plexoh.ui.screens.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialPostUrlMatcherTest {
    @Test
    fun automaticInternalPlaybackOnlyAcceptsSameOriginMedia() {
        val page = "https://example.com/watch"
        assertTrue(
            SocialPostUrlMatcher.isTrustedMediaTarget(
                page,
                "https://example.com/video.mp4"
            )
        )
        assertFalse(
            SocialPostUrlMatcher.isTrustedMediaTarget(
                page,
                "https://cdn.example.net/video.mp4"
            )
        )
        assertFalse(
            SocialPostUrlMatcher.isTrustedMediaTarget(
                page,
                "https://attacker.example/video.mp4"
            )
        )
        assertFalse(
            SocialPostUrlMatcher.isTrustedMediaTarget(
                page,
                "javascript:alert(1)"
            )
        )
    }

    @Test
    fun sameResourceUrlNormalizesOnlySchemeHostDefaultPortAndFragment() {
        assertTrue(
            SocialPostUrlMatcher.isSameResourceUrl(
                "HTTPS://Example.COM:443/video.mp4?token=abc#player",
                "https://example.com/video.mp4?token=abc"
            )
        )
        assertTrue(
            SocialPostUrlMatcher.isSameResourceUrl(
                "http://example.com:80/video.mp4",
                "HTTP://EXAMPLE.COM/video.mp4#fragment"
            )
        )
    }

    @Test
    fun sameResourceUrlPreservesPathQueryAndOriginIdentity() {
        val original = "https://example.com/video.mp4?token=abc"
        assertFalse(SocialPostUrlMatcher.isSameResourceUrl(original, "https://example.com/other.mp4?token=abc"))
        assertFalse(SocialPostUrlMatcher.isSameResourceUrl(original, "https://example.com/video.mp4?token=xyz"))
        assertFalse(SocialPostUrlMatcher.isSameResourceUrl(original, "https://cdn.example.com/video.mp4?token=abc"))
        assertFalse(SocialPostUrlMatcher.isSameResourceUrl(original, "javascript:alert(1)"))
        assertFalse(SocialPostUrlMatcher.isSameResourceUrl(original, "https://user:pass@example.com/video.mp4?token=abc"))
        assertFalse(SocialPostUrlMatcher.isSameResourceUrl(null, original))
    }

    @Test
    fun recognizesSupportedPostPathsOnRealHosts() {
        assertEquals("YouTube", SocialPostUrlMatcher.platformFor("https://www.youtube.com/shorts/abc"))
        assertEquals("Instagram", SocialPostUrlMatcher.platformFor("https://www.instagram.com/reel/abc/"))
        assertEquals("Instagram", SocialPostUrlMatcher.platformFor("https://instagr.am/p/abc/"))
        assertEquals("Facebook", SocialPostUrlMatcher.platformFor("https://m.facebook.com/watch/?v=123"))
        assertEquals("Facebook", SocialPostUrlMatcher.platformFor("https://fb.watch/abc"))
    }

    @Test
    fun acceptsOnlyAbsoluteHttpUrlsWithoutEmbeddedCredentials() {
        assertEquals(true, SocialPostUrlMatcher.isSafeHttpUrl("https://cdn.example/video.m3u8?token=abc"))
        assertEquals(true, SocialPostUrlMatcher.isSafeHttpUrl("http://127.0.0.1:8080/media"))
        assertEquals(false, SocialPostUrlMatcher.isSafeHttpUrl(null))
        assertEquals(false, SocialPostUrlMatcher.isSafeHttpUrl("javascript:alert(1)"))
        assertEquals(false, SocialPostUrlMatcher.isSafeHttpUrl("https://user:pass@example.com/video"))
        assertEquals(false, SocialPostUrlMatcher.isSafeHttpUrl("https://"))
        assertEquals(false, SocialPostUrlMatcher.isSafeHttpUrl("https://example.com:bad/video"))
        assertEquals(false, SocialPostUrlMatcher.isSafeHttpUrl("https://example.com/video with spaces"))
    }

    @Test
    fun spaUrlChangesMustStayOnExactOrigin() {
        assertEquals(true, SocialPostUrlMatcher.isSameOrigin("https://WWW.EXAMPLE.COM/a", "https://www.example.com/b"))
        assertEquals(false, SocialPostUrlMatcher.isSameOrigin("https://www.example.com/a", "https://evil.example/b"))
        assertEquals(false, SocialPostUrlMatcher.isSameOrigin("https://www.example.com/a", "https://example.com/b"))
        assertEquals(false, SocialPostUrlMatcher.isSameOrigin("https://www.example.com/a", "http://www.example.com/b"))
        assertEquals(false, SocialPostUrlMatcher.isSameOrigin("https://www.example.com/a", "javascript://evil.example/b"))
        assertEquals(false, SocialPostUrlMatcher.isSameOrigin(null, "https://www.example.com/b"))
        assertEquals(false, SocialPostUrlMatcher.isSameOrigin("https://user:pass@www.example.com/", "https://www.example.com/b"))
    }

    @Test
    fun rejectsLookalikeHostsAndSocialWordsOutsideThePath() {
        assertNull(SocialPostUrlMatcher.platformFor("https://youtube.com.evil.example/shorts/abc"))
        assertNull(SocialPostUrlMatcher.platformFor("https://instagram.com.evil.example/reel/abc"))
        assertNull(SocialPostUrlMatcher.platformFor("https://evil.example/facebook.com/reel/abc"))
        assertNull(SocialPostUrlMatcher.platformFor("https://evil.example/?next=https://youtube.com/shorts/abc"))
        assertNull(SocialPostUrlMatcher.platformFor("javascript://youtube.com/shorts/abc"))
        assertNull(SocialPostUrlMatcher.platformFor("not a valid URL"))
    }
}
