package com.cdgapp.plexoh.data.cookies

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlexohCookieManagerReadBoundedTest {
    @Test
    fun readsUtf8WhenInputSizeIsUnknown() {
        val input = ByteArrayInputStream("cookie=á\n".toByteArray(Charsets.UTF_8))
        assertEquals("cookie=á\n", PlexohCookieManager.readBoundedUtf8(input, 32))
    }

    @Test
    fun acceptsContentExactlyAtLimit() {
        val input = ByteArrayInputStream("12345".toByteArray(Charsets.UTF_8))
        assertEquals("12345", PlexohCookieManager.readBoundedUtf8(input, 5))
    }

    @Test
    fun rejectsContentLargerThanLimit() {
        val input = ByteArrayInputStream("123456".toByteArray(Charsets.UTF_8))
        assertThrows(IllegalArgumentException::class.java) {
            PlexohCookieManager.readBoundedUtf8(input, 5)
        }
    }

    @Test
    fun rejectsNonPositiveLimit() {
        assertThrows(IllegalArgumentException::class.java) {
            PlexohCookieManager.readBoundedUtf8(ByteArrayInputStream(byteArrayOf(1)), 0)
        }
    }
    @Test
    fun netscapeCookieRequiresMatchingDomainAndSubdomainFlag() {
        val hostOnly = listOf("example.com", "FALSE", "/", "FALSE", "0", "sid", "x")
        assertEquals(true, PlexohCookieManager.netscapeCookieMatchesUrl(hostOnly, "https://example.com/", 100))
        assertEquals(false, PlexohCookieManager.netscapeCookieMatchesUrl(hostOnly, "https://www.example.com/", 100))
        val domainCookie = hostOnly.toMutableList().also { it[1] = "TRUE" }
        assertEquals(true, PlexohCookieManager.netscapeCookieMatchesUrl(domainCookie, "https://www.example.com/", 100))
        assertEquals(false, PlexohCookieManager.netscapeCookieMatchesUrl(domainCookie, "https://notexample.com/", 100))
    }

    @Test
    fun netscapeCookieRespectsPathSecureAndExpiry() {
        val cookie = listOf(".example.com", "TRUE", "/account", "TRUE", "200", "sid", "x")
        assertEquals(true, PlexohCookieManager.netscapeCookieMatchesUrl(cookie, "https://www.example.com/account/profile", 100))
        assertEquals(false, PlexohCookieManager.netscapeCookieMatchesUrl(cookie, "https://www.example.com/accounting", 100))
        assertEquals(false, PlexohCookieManager.netscapeCookieMatchesUrl(cookie, "http://www.example.com/account/profile", 100))
        assertEquals(false, PlexohCookieManager.netscapeCookieMatchesUrl(cookie, "https://www.example.com/account/profile", 200))
        val sessionCookie = cookie.toMutableList().also { it[4] = "0"; it[3] = "FALSE" }
        assertEquals(true, PlexohCookieManager.netscapeCookieMatchesUrl(sessionCookie, "http://www.example.com/account/profile", 100))
    }

    @Test
    fun netscapeCookieRejectsInvalidUrlAndMalformedEntry() {
        assertEquals(false, PlexohCookieManager.netscapeCookieMatchesUrl(emptyList(), "https://example.com/", 100))
        assertEquals(false, PlexohCookieManager.netscapeCookieMatchesUrl(listOf("example.com"), "not a URL", 100))
    }

}
