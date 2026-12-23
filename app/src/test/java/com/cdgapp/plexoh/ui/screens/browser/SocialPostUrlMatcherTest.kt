package com.cdgapp.plexoh.ui.screens.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SocialPostUrlMatcherTest {
    @Test
    fun recognizesSupportedPostPathsOnRealHosts() {
        assertEquals("YouTube", SocialPostUrlMatcher.platformFor("https://www.youtube.com/shorts/abc"))
        assertEquals("Instagram", SocialPostUrlMatcher.platformFor("https://www.instagram.com/reel/abc/"))
        assertEquals("Instagram", SocialPostUrlMatcher.platformFor("https://instagr.am/p/abc/"))
        assertEquals("Facebook", SocialPostUrlMatcher.platformFor("https://m.facebook.com/watch/?v=123"))
        assertEquals("Facebook", SocialPostUrlMatcher.platformFor("https://fb.watch/abc"))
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
