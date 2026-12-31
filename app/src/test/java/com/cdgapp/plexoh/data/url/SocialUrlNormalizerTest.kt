package com.cdgapp.plexoh.data.url

import java.net.InetAddress
import kotlinx.coroutines.test.runTest
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SocialUrlNormalizerTest {

    @Test
    fun normalizeStripsTrackingParamsUnwrapsFacebookAndCanonicalizesHost() {
        val wrapped =
            "https://l.facebook.com/l.php?u=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3DdQw4w9WgXcQ%26si%3Dabc123%26utm_source%3Dshare%23frag"

        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            SocialUrlNormalizer.normalize(wrapped)
        )

        val igUrl = "https://m.instagram.com/reel/Cx99AbCd/?igsh=foo&fbclid=bar"
        assertEquals(
            "https://www.instagram.com/reel/Cx99AbCd",
            SocialUrlNormalizer.normalize(igUrl)
        )
    }

    @Test
    fun normalizeForDeduplicationAlsoStripsTimestampParameters() {
        val url = "https://www.youtube.com/watch?v=abc123&t=42&start=10&time_continue=5&list=PL123"
        assertEquals(
            "https://www.youtube.com/watch?v=abc123&list=PL123",
            SocialUrlNormalizer.normalizeForDeduplication(url)
        )
    }

    @Test
    fun extractCanonicalMediaKeyCoversSupportedPlatforms() {
        assertEquals("yt:abc123", SocialUrlNormalizer.extractCanonicalMediaKey("https://youtu.be/abc123?t=30"))
        assertEquals("yt:xyz987", SocialUrlNormalizer.extractCanonicalMediaKey("https://www.youtube.com/shorts/xyz987?feature=share"))
        assertEquals("ig:Cx88Reel", SocialUrlNormalizer.extractCanonicalMediaKey("https://instagram.com/reel/Cx88Reel/?igsh=1"))
        assertEquals("ig:story:556677", SocialUrlNormalizer.extractCanonicalMediaKey("https://www.instagram.com/stories/user/556677/"))
        assertEquals("tt:731234567890", SocialUrlNormalizer.extractCanonicalMediaKey("https://www.tiktok.com/@creator/video/731234567890"))
        assertEquals("tt:short:ZSfooBar", SocialUrlNormalizer.extractCanonicalMediaKey("https://vm.tiktok.com/ZSfooBar/"))
        assertEquals("fb:watch:v123", SocialUrlNormalizer.extractCanonicalMediaKey("https://fb.watch/v123/"))
        assertEquals("fb:99887766", SocialUrlNormalizer.extractCanonicalMediaKey("https://m.facebook.com/watch/?v=99887766"))
        assertEquals("fb:photo:112233", SocialUrlNormalizer.extractCanonicalMediaKey("https://www.facebook.com/photo?fbid=112233"))
        assertNull(SocialUrlNormalizer.extractCanonicalMediaKey("https://example.com/page.html"))
        assertNull(SocialUrlNormalizer.extractCanonicalMediaKey("ytsearch10:lofi beats"))
    }

    @Test
    fun extractAllHttpUrlsDeduplicatesByCanonicalKeyAndSkipsNonDownloadableLinks() {
        val raw = """
            Mira esto: https://youtu.be/dQw4w9WgXcQ?t=12,
            duplicado: https://www.youtube.com/watch?v=dQw4w9WgXcQ&utm_medium=android
            perfil no descargable: https://www.instagram.com/some_profile/
            diagnóstico: https://github.com/yt-dlp/yt-dlp/issues/1
            válido reel: https://www.instagram.com/reel/Reel001/?igsh=xyz
        """.trimIndent()

        val extracted = SocialUrlNormalizer.extractAllHttpUrls(raw)
        assertEquals(2, extracted.size)
        assertTrue(extracted.any { it.contains("dQw4w9WgXcQ") })
        assertTrue(extracted.any { it.contains("Reel001") })
    }

    @Test
    fun extractAllHttpUrlsCapsNumberOfResultsForLargeShareText() {
        val raw = (1..150).joinToString("\n") { "https://vimeo.com/$it" }
        val extracted = SocialUrlNormalizer.extractAllHttpUrls(raw)
        assertTrue(extracted.size <= 100)
    }

    @Test
    fun detectsPlatformsSupportedPostsAndYouTubeCollections() {
        assertEquals("YOUTUBE", SocialUrlNormalizer.detectPlatform("https://youtu.be/abc"))
        assertEquals("INSTAGRAM", SocialUrlNormalizer.detectPlatform("https://www.instagram.com/p/abc/"))
        assertEquals("FACEBOOK", SocialUrlNormalizer.detectPlatform("https://fb.watch/abc"))
        assertEquals("TIKTOK", SocialUrlNormalizer.detectPlatform("https://vm.tiktok.com/abc"))
        assertEquals("WEB", SocialUrlNormalizer.detectPlatform("https://vimeo.com/123"))

        assertTrue(SocialUrlNormalizer.isSupportedSocialPostUrl("https://www.youtube.com/live/stream1"))
        assertTrue(SocialUrlNormalizer.isSupportedSocialPostUrl("https://www.facebook.com/reel/12345"))
        assertFalse(SocialUrlNormalizer.isSupportedSocialPostUrl("https://www.instagram.com/explore/"))

        assertTrue(SocialUrlNormalizer.isExpandableYouTubeCollectionUrl("https://www.youtube.com/playlist?list=PLxyz"))
        assertTrue(SocialUrlNormalizer.isExpandableYouTubeCollectionUrl("https://www.youtube.com/@SomeCreator"))
        assertFalse(SocialUrlNormalizer.isExpandableYouTubeCollectionUrl("https://www.youtube.com/watch?v=abc"))
    }

    @Test
    fun resolveShortShareUrlFollowsRedirectToCanonicalPost() = runTest {
        val server = MockWebServer()
        val externalLandingRequests = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/short123" -> MockResponse()
                        .setResponseCode(302)
                        .addHeader("Location", "http://www.facebook.com:${server.port}/reel/987654321?fbclid=xyz")
                    "/evil" -> MockResponse()
                        .setResponseCode(302)
                        .addHeader("Location", "http://example.com:${server.port}/landing")
                    "/reel/987654321?fbclid=xyz" -> MockResponse().setResponseCode(200).setBody("ok")
                    "/landing" -> {
                        externalLandingRequests.incrementAndGet()
                        MockResponse().setResponseCode(200).setBody("external")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val localDns = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    listOf(InetAddress.getByName(server.hostName))
            }
            val client = OkHttpClient.Builder().dns(localDns).build()

            val resolved = SocialUrlNormalizer.resolveShortShareUrl(
                rawUrl = "http://fb.watch:${server.port}/short123",
                okHttpClient = client
            )

            assertEquals("http://www.facebook.com:${server.port}/reel/987654321", resolved)

            val untrustedRedirect = SocialUrlNormalizer.resolveShortShareUrl(
                rawUrl = "http://fb.watch:${server.port}/evil",
                okHttpClient = client
            )
            assertEquals("http://fb.watch:${server.port}/evil", untrustedRedirect)
            assertEquals("Unsupported redirect destination must not be requested", 0, externalLandingRequests.get())
        } finally {
            server.shutdown()
        }
    }
}
