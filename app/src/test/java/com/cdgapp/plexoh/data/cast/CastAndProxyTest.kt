package com.cdgapp.plexoh.data.cast

import android.app.Application
import com.cdgapp.plexoh.data.playback.LocalStreamHeaderProxy
import java.io.File
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class CastAndProxyTest {

    @Test
    fun lanMimeTypeSanitizationRejectsHeaderInjectionAndMalformedValues() {
        assertEquals("video/mp4", sanitizeLanMimeType("video/mp4"))
        assertEquals("application/vnd.apple.mpegurl", sanitizeLanMimeType("application/vnd.apple.mpegurl"))
        assertEquals("application/octet-stream", sanitizeLanMimeType("video/mp4\r\nX-Injected: yes"))
        assertEquals("application/octet-stream", sanitizeLanMimeType("video/mp4; charset=utf-8"))
        assertEquals("application/octet-stream", sanitizeLanMimeType(""))
        assertEquals("application/octet-stream", sanitizeLanMimeType("not-a-mime-type"))
    }

    @Test
    fun validateCastRequestBlocksDashWithHeadersAndPairedAudioStreams() {
        val mpdWithHeaders = GoogleDlnaScreencastProvider.validateCastRequest(
            streamUrl = "https://cdn.example.com/manifest.mpd",
            mimeType = "application/dash+xml",
            headers = mapOf("Cookie" to "sid=1"),
            pairedAudioUrl = null
        )
        assertNotNull(mpdWithHeaders)

        val pairedAudio = GoogleDlnaScreencastProvider.validateCastRequest(
            streamUrl = "https://cdn.example.com/video.mp4",
            mimeType = "video/mp4",
            headers = emptyMap(),
            pairedAudioUrl = "https://cdn.example.com/audio.aac"
        )
        assertNotNull(pairedAudio)

        assertNull(
            GoogleDlnaScreencastProvider.validateCastRequest(
                streamUrl = "https://cdn.example.com/master.m3u8",
                mimeType = "application/vnd.apple.mpegurl",
                headers = mapOf("Referer" to "https://example.com/"),
                pairedAudioUrl = null
            )
        )
        assertNull(
            GoogleDlnaScreencastProvider.validateCastRequest(
                streamUrl = "https://cdn.example.com/public.mpd",
                mimeType = "application/dash+xml",
                headers = emptyMap(),
                pairedAudioUrl = null
            )
        )
    }

    @Test
    fun lanMediaServerReturnsBadRequestWhenHeadersEndAtUnexpectedEof() {
        val context = RuntimeEnvironment.getApplication()
        val source = File(context.filesDir, "lan-eof-test-${System.nanoTime()}.mp4")
        source.writeBytes(byteArrayOf(1, 2, 3, 4))
        val server = LanMediaServer.start(context, source.absolutePath, "video/mp4")
        // The advertised LAN address is selected as IPv4; validate the response independently of host formatting.
        val port = server.url.substringAfterLast(':').substringBefore('/').toInt()
        val requestPath = server.requestPath
        val socket = Socket(java.net.InetAddress.getLoopbackAddress(), port)
        try {
            socket.soTimeout = 3_000
            socket.getOutputStream().write(
                "GET $requestPath HTTP/1.1\r\nHost: localhost\r\n"
                    .toByteArray(Charsets.US_ASCII)
            )
            socket.shutdownOutput()
            val response = socket.getInputStream().bufferedReader(Charsets.US_ASCII).readText()
            assertTrue("Expected HTTP 400 after truncated LAN headers, got: $response", response.startsWith("HTTP/1.1 400"))
        } finally {
            socket.close()
            server.close()
            source.delete()
        }
    }

    @Test
    fun defaultProxyRequiresAnAccessToken() {
        val upstream = MockWebServer()
        upstream.enqueue(MockResponse().setResponseCode(200).setBody("PRIVATE_MEDIA"))
        upstream.start()
        val proxy = LocalStreamHeaderProxy(
            baseHeaders = emptyMap(),
            bindAddress = java.net.InetAddress.getByName("127.0.0.1"),
            advertisedHost = "127.0.0.1"
        )

        try {
            val proxiedUrl = proxy.registerUrl(upstream.url("/private.mp4").toString())
            val uri = java.net.URI(proxiedUrl)
            val tokenlessUrl = "http://${uri.host}:${uri.port}/proxy?${uri.rawQuery}"

            OkHttpClient().newCall(Request.Builder().url(tokenlessUrl).get().build()).execute().use { response ->
                assertEquals(404, response.code)
            }
            assertEquals("Unauthenticated request must not reach upstream", 0, upstream.requestCount)

            OkHttpClient().newCall(Request.Builder().url(proxiedUrl).get().build()).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("PRIVATE_MEDIA", response.body?.string())
            }
            assertEquals(1, upstream.requestCount)
        } finally {
            proxy.close()
            upstream.shutdown()
        }
    }

    @Test
    fun localProxyReturnsBadRequestWhenHeadersEndAtUnexpectedEof() {
        val proxy = LocalStreamHeaderProxy(baseHeaders = emptyMap())
        val proxiedUrl = proxy.registerUrl("https://origin.example/video.mp4")
        val uri = java.net.URI(proxiedUrl)
        val socket = Socket(uri.host, uri.port)
        try {
            socket.soTimeout = 3_000
            socket.getOutputStream().write(
                "GET ${uri.rawPath}?${uri.rawQuery} HTTP/1.1\r\nHost: localhost\r\n"
                    .toByteArray(Charsets.US_ASCII)
            )
            socket.shutdownOutput()
            val response = socket.getInputStream().bufferedReader(Charsets.US_ASCII).readText()
            assertTrue("Expected HTTP 400 after truncated headers, got: $response", response.startsWith("HTTP/1.1 400"))
        } finally {
            socket.close()
            proxy.close()
        }
    }

    @Test
    fun localProxyPreservesNonHttpHlsReferencesWithoutAbortingPlaylist() {
        val upstream = MockWebServer()
        upstream.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/vnd.apple.mpegurl")
                .setBody(
                    "#EXTM3U\n" +
                        "#EXT-X-SESSION-DATA:DATA-ID=\"metadata\",URI=\"data:text/plain,hello\"\n" +
                        "segment.ts\n"
                )
        )
        upstream.start()
        val proxy = LocalStreamHeaderProxy(baseHeaders = emptyMap())
        try {
            val proxied = proxy.registerUrl(upstream.url("/playlist.m3u8").toString())
            OkHttpClient().newCall(Request.Builder().url(proxied).build()).execute().use { response ->
                assertEquals(200, response.code)
                val body = response.body?.string().orEmpty()
                assertTrue("Non-HTTP URI must be preserved", body.contains("URI=\"data:text/plain,hello\""))
                assertTrue("HTTP segment should still be proxied", body.contains("/proxy?u="))
                assertTrue(body.contains("segment.ts"))
            }
        } finally {
            proxy.close()
            upstream.shutdown()
        }
    }

    @Test
    fun localProxyRejectsOversizedHlsPlaylistWithoutBufferingItUnbounded() {
        val upstream = MockWebServer()
        upstream.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/vnd.apple.mpegurl")
                .setBody("#EXTM3U\n" + "x".repeat(2 * 1024 * 1024 + 1))
        )
        upstream.start()
        val proxy = LocalStreamHeaderProxy(baseHeaders = emptyMap())
        try {
            val proxied = proxy.registerUrl(upstream.url("/playlist.m3u8").toString())
            val response = OkHttpClient().newCall(Request.Builder().url(proxied).build()).execute()
            response.use {
                assertEquals(413, it.code)
                it.body?.string()
            }
        } finally {
            proxy.close()
            upstream.shutdown()
        }
    }

    @Test
    fun localProxyHandlesCorsOptionsMimeFallbackHeaderForwardingAndHlsRewrite() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/media/stream" -> {
                        val hasRef = request.getHeader("Referer") == "https://origin.example/"
                        if (!hasRef) {
                            MockResponse().setResponseCode(403)
                        } else {
                            MockResponse()
                                .setResponseCode(200)
                                .setHeader("Content-Type", "application/octet-stream")
                                .setBody("VIDEO_BYTES")
                        }
                    }
                    "/hls/master.m3u8" -> MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "application/vnd.apple.mpegurl")
                        .setBody(
                            """
                            #EXTM3U
                            #EXT-X-KEY:METHOD=AES-128,URI="key.bin"
                            seg0.ts
                            """.trimIndent()
                        )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()

        val proxy = LocalStreamHeaderProxy(
            baseHeaders = mapOf("Referer" to "https://origin.example/"),
            baseClient = OkHttpClient(),
            defaultMimeType = "video/mp4"
        )
        val client = OkHttpClient()

        try {
            val proxiedStream = proxy.registerUrl(server.url("/media/stream").toString())

            // OPTIONS preflight returns 204 + CORS headers
            val optionsReq = Request.Builder().url(proxiedStream).method("OPTIONS", null).build()
            client.newCall(optionsReq).execute().use { resp ->
                assertEquals(204, resp.code)
                assertEquals("*", resp.header("Access-Control-Allow-Origin"))
            }

            // GET forwards Referer, adds DLNA/CORS headers, and replaces generic octet-stream MIME
            val getReq = Request.Builder().url(proxiedStream).get().build()
            client.newCall(getReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("video/mp4", resp.header("Content-Type"))
                assertEquals("Streaming", resp.header("transferMode.dlna.org"))
                assertEquals("*", resp.header("Access-Control-Allow-Origin"))
                assertEquals("VIDEO_BYTES", resp.body?.string())
            }

            // HLS playlist rewrites key URI and segment URI through proxy
            val proxiedHls = proxy.registerUrl(server.url("/hls/master.m3u8").toString())
            client.newCall(Request.Builder().url(proxiedHls).get().build()).execute().use { resp ->
                assertEquals(200, resp.code)
                val body = resp.body?.string().orEmpty()
                assertTrue(body.contains("/proxy?u="))
                assertTrue(body.contains("key.bin"))
                assertTrue(body.contains("seg0.ts"))
            }
        } finally {
            proxy.close()
            server.shutdown()
        }
    }

    @Test
    fun localProxyRejectsHttpsToHttpDowngradeRedirect() {
        val heldCertificate = HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .build()
        val serverCertificates = HandshakeCertificates.Builder()
            .heldCertificate(heldCertificate)
            .build()
        val clientCertificates = HandshakeCertificates.Builder()
            .addTrustedCertificate(heldCertificate.certificate)
            .build()

        val secureServer = MockWebServer()
        secureServer.useHttps(serverCertificates.sslSocketFactory(), false)
        val insecureServer = MockWebServer()
        // MockWebServer.url() starts the server automatically; start it before building Location.
        insecureServer.start()
        insecureServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("MUST_NOT_BE_REQUESTED")
        )
        secureServer.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", insecureServer.url("/insecure.mp4").toString())
        )
        secureServer.start()

        val trustedClient = OkHttpClient.Builder()
            .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
            .build()
        val proxy = LocalStreamHeaderProxy(
            baseHeaders = emptyMap(),
            baseClient = trustedClient
        )

        try {
            val proxiedUrl = proxy.registerUrl(secureServer.url("/redirect.mp4").toString())
            OkHttpClient().newCall(Request.Builder().url(proxiedUrl).get().build()).execute().use { response ->
                assertEquals("HTTPS-to-HTTP downgrade must not be followed", 302, response.code)
            }

            assertEquals("HTTPS redirect source should receive one request", 1, secureServer.requestCount)
            assertEquals(
                "The insecure HTTP destination must never receive a request",
                0,
                insecureServer.requestCount
            )
        } finally {
            proxy.close()
            secureServer.shutdown()
            insecureServer.shutdown()
        }
    }

    @Test
    fun localProxyDoesNotForwardCredentialLikeHeadersToAnotherOrigin() {
        val trustedOrigin = MockWebServer()
        val untrustedOrigin = MockWebServer()
        trustedOrigin.enqueue(MockResponse().setResponseCode(200).setBody("root"))
        untrustedOrigin.enqueue(MockResponse().setResponseCode(200).setBody("target"))
        trustedOrigin.start()
        untrustedOrigin.start()

        val proxy = LocalStreamHeaderProxy(
            baseHeaders = mapOf(
                "X-Api-Key" to "base-api-secret",
                "X-Playback-Token" to "base-playback-secret",
                "Referer" to trustedOrigin.url("/watch").toString()
            )
        )
        try {
            // The first registered URL establishes the trusted origin.
            proxy.registerUrl(trustedOrigin.url("/root.mp4").toString())
            val target = proxy.registerUrl(
                untrustedOrigin.url("/segment.ts").toString(),
                extraHeaders = mapOf("X-Auth-Token" to "per-url-auth-secret")
            )

            OkHttpClient().newCall(Request.Builder().url(target).get().build()).execute().use {
                assertEquals(200, it.code)
                assertEquals("target", it.body?.string())
            }

            val received = untrustedOrigin.takeRequest(3, TimeUnit.SECONDS)
            assertNotNull("Expected request to the untrusted origin", received)
            assertNull(received?.getHeader("X-Api-Key"))
            assertNull(received?.getHeader("X-Playback-Token"))
            assertNull(received?.getHeader("X-Auth-Token"))
            // Non-credential headers remain available for provider compatibility.
            assertEquals(trustedOrigin.url("/watch").toString(), received?.getHeader("Referer"))
        } finally {
            proxy.close()
            trustedOrigin.shutdown()
            untrustedOrigin.shutdown()
        }
    }

    @Test
    fun localProxyForwardsRangeRequestsForSeek() {
        val upstream = MockWebServer()
        upstream.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("Content-Range", "bytes 2-5/10")
                .setHeader("Content-Length", "4")
                .setHeader("Accept-Ranges", "bytes")
                .setBody("2345")
        )
        upstream.start()
        val proxy = LocalStreamHeaderProxy(baseHeaders = emptyMap())
        val client = OkHttpClient()

        try {
            val proxiedUrl = proxy.registerUrl(upstream.url("/media.mp4").toString())
            val request = Request.Builder()
                .url(proxiedUrl)
                .header("Range", "bytes=2-5")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                assertEquals(206, response.code)
                assertEquals("bytes 2-5/10", response.header("Content-Range"))
                assertEquals("4", response.header("Content-Length"))
                assertEquals("2345", response.body?.string())
            }
            assertEquals("bytes=2-5", upstream.takeRequest().getHeader("Range"))
        } finally {
            proxy.close()
            upstream.shutdown()
        }
    }

    @Test
    fun closingProxyCancelsAnActiveUpstreamRead() {
        val upstream = MockWebServer()
        upstream.enqueue(
            MockResponse()
                .setHeader("Content-Type", "video/mp4")
                .setBody("x".repeat(1024 * 1024))
                .throttleBody(1, 1, TimeUnit.SECONDS)
        )
        upstream.start()
        val proxy = LocalStreamHeaderProxy(baseHeaders = emptyMap())
        val client = OkHttpClient()
        val executor = Executors.newSingleThreadExecutor()

        try {
            val proxiedUrl = proxy.registerUrl(upstream.url("/slow.mp4").toString())
            val result = executor.submit<String> {
                client.newCall(Request.Builder().url(proxiedUrl).get().build()).execute().use { response ->
                    response.body?.bytes()?.toString(Charsets.ISO_8859_1).orEmpty()
                }
            }
            upstream.takeRequest(3, TimeUnit.SECONDS)
                ?: throw AssertionError("Proxy did not connect to upstream")

            proxy.close()
            try {
                result.get(3, TimeUnit.SECONDS)
            } catch (_: java.util.concurrent.ExecutionException) {
                // Closing the proxy may surface as an expected socket/stream failure.
            }
            assertTrue("The in-flight read should finish after proxy close", result.isDone)
        } finally {
            proxy.close()
            executor.shutdownNow()
            upstream.shutdown()
        }
    }

    @Test
    fun tokenizedProxyDoesNotForwardPerUrlCredentialsAcrossOrigins() {
        val trustedServer = MockWebServer()
        val otherServer = MockWebServer()
        otherServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setBody("OK")
        )
        trustedServer.start()

        val proxy = LocalStreamHeaderProxy(
            baseHeaders = mapOf(
                "Cookie" to "base-session=secret",
                "Authorization" to "Bearer base-secret",
                "User-Agent" to "Plexoh-Test"
            ),
            bindAddress = java.net.InetAddress.getByName("127.0.0.1"),
            advertisedHost = "127.0.0.1",
            requireAccessToken = true
        )
        val client = OkHttpClient()

        try {
            // The first URL establishes the trusted origin for this tokenized proxy.
            proxy.registerUrl(trustedServer.url("/trusted.mp4").toString())
            val crossOriginUrl = proxy.registerUrl(
                otherServer.url("/external.mp4").toString(),
                extraHeaders = mapOf(
                    "Cookie" to "per-url-session=secret",
                    "Authorization" to "Bearer per-url-secret",
                    "User-Agent" to "Plexoh-Test"
                )
            )

            client.newCall(Request.Builder().url(crossOriginUrl).get().build()).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("OK", response.body?.string())
            }

            val received = otherServer.takeRequest()
            assertNull(received.getHeader("Cookie"))
            assertNull(received.getHeader("Authorization"))
            assertNull(received.getHeader("Proxy-Authorization"))
            assertEquals("Plexoh-Test", received.getHeader("User-Agent"))
        } finally {
            proxy.close()
            trustedServer.shutdown()
            otherServer.shutdown()
        }
    }

    @Test
    fun tokenizedProxyDoesNotForwardCredentialsAfterCrossOriginRedirect() {
        val trustedServer = MockWebServer()
        val otherServer = MockWebServer()
        otherServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setBody("REDIRECT_OK")
        )
        trustedServer.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", otherServer.url("/redirected.mp4").toString())
        )
        trustedServer.start()

        val proxy = LocalStreamHeaderProxy(
            baseHeaders = mapOf(
                "Cookie" to "base-session=secret",
                "Authorization" to "Bearer base-secret",
                "User-Agent" to "Plexoh-Test"
            ),
            bindAddress = java.net.InetAddress.getByName("127.0.0.1"),
            advertisedHost = "127.0.0.1",
            requireAccessToken = true
        )
        val client = OkHttpClient()

        try {
            val proxiedUrl = proxy.registerUrl(trustedServer.url("/redirect.mp4").toString())
            client.newCall(Request.Builder().url(proxiedUrl).get().build()).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("REDIRECT_OK", response.body?.string())
            }

            val redirectedRequest = otherServer.takeRequest()
            assertNull(redirectedRequest.getHeader("Cookie"))
            assertNull(redirectedRequest.getHeader("Authorization"))
        } finally {
            proxy.close()
            trustedServer.shutdown()
            otherServer.shutdown()
        }
    }

    @Test
    fun regularProxyDoesNotForwardCredentialsToCrossOriginRegisteredUrl() {
        val trustedServer = MockWebServer()
        val otherServer = MockWebServer()
        otherServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setBody("OK")
        )
        trustedServer.start()

        val proxy = LocalStreamHeaderProxy(
            baseHeaders = mapOf(
                "Cookie" to "base-session=secret",
                "Authorization" to "Bearer base-secret",
                "Proxy-Authorization" to "Proxy base-secret",
                "Referer" to trustedServer.url("/").toString(),
                "User-Agent" to "Plexoh-Test"
            ),
            bindAddress = java.net.InetAddress.getByName("127.0.0.1"),
            advertisedHost = "127.0.0.1",
            requireAccessToken = false
        )
        val client = OkHttpClient()

        try {
            // Establish the source origin before registering a cross-origin media URL.
            proxy.registerUrl(trustedServer.url("/trusted.mp4").toString())
            val crossOriginUrl = proxy.registerUrl(
                otherServer.url("/external.mp4").toString(),
                extraHeaders = mapOf(
                    "Cookie" to "per-url-session=secret",
                    "Authorization" to "Bearer per-url-secret",
                    "Proxy-Authorization" to "Proxy per-url-secret"
                )
            )

            client.newCall(Request.Builder().url(crossOriginUrl).get().build()).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("OK", response.body?.string())
            }

            val received = otherServer.takeRequest()
            assertNull(received.getHeader("Cookie"))
            assertNull(received.getHeader("Authorization"))
            assertNull(received.getHeader("Proxy-Authorization"))
            assertEquals("Plexoh-Test", received.getHeader("User-Agent"))
        } finally {
            proxy.close()
            trustedServer.shutdown()
            otherServer.shutdown()
        }
    }

    @Test
    fun registerUrlRejectsEmbeddedCredentials() {
        val proxy = LocalStreamHeaderProxy(baseHeaders = emptyMap())
        try {
            val error = runCatching {
                proxy.registerUrl("http://user:secret@127.0.0.1:1234/media.mp4")
            }.exceptionOrNull()
            assertNotNull("URL userinfo must be rejected", error)
            assertTrue(
                "Error should explain embedded credentials are not allowed",
                error?.message.orEmpty().contains("credenciales", ignoreCase = true)
            )
        } finally {
            proxy.close()
        }
    }

    @Test
    fun regularProxyDoesNotForwardCredentialsAfterCrossOriginRedirect() {
        val trustedServer = MockWebServer()
        val otherServer = MockWebServer()
        otherServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setBody("REDIRECT_OK")
        )
        trustedServer.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", otherServer.url("/redirected.mp4").toString())
        )
        trustedServer.start()

        val proxy = LocalStreamHeaderProxy(
            baseHeaders = mapOf(
                "Cookie" to "base-session=secret",
                "Authorization" to "Bearer base-secret",
                "Proxy-Authorization" to "Proxy secret",
                "User-Agent" to "Plexoh-Test"
            ),
            bindAddress = java.net.InetAddress.getByName("127.0.0.1"),
            advertisedHost = "127.0.0.1",
            requireAccessToken = false
        )
        val client = OkHttpClient()

        try {
            val proxiedUrl = proxy.registerUrl(trustedServer.url("/redirect.mp4").toString())
            client.newCall(Request.Builder().url(proxiedUrl).get().build()).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("REDIRECT_OK", response.body?.string())
            }

            val redirectedRequest = otherServer.takeRequest()
            assertNull(redirectedRequest.getHeader("Cookie"))
            assertNull(redirectedRequest.getHeader("Authorization"))
            assertNull(redirectedRequest.getHeader("Proxy-Authorization"))
        } finally {
            proxy.close()
            trustedServer.shutdown()
            otherServer.shutdown()
        }
    }

    @Test
    fun dlnaDiscoveryPreservesAvTransportControlUrlAcrossMultipleServices() {
        val server = MockWebServer()
        val deviceXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>Living Room TV</friendlyName>
                <UDN>uuid:tv-12345</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:ConnectionManager:1</serviceType>
                    <controlURL>/upnp/control/ConnectionManager1</controlURL>
                  </service>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/upnp/control/AVTransport1</controlURL>
                  </service>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
                    <controlURL>/upnp/control/RenderingControl1</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()
        server.enqueue(MockResponse().setBody(deviceXml))
        server.start()

        try {
            val dlnaDevice = DlnaDeviceDiscovery.readDeviceDescription(server.url("/desc.xml").toUrl())
            assertNotNull(dlnaDevice)
            assertEquals("Living Room TV", dlnaDevice!!.device.name)
            assertEquals("uuid:tv-12345", dlnaDevice.device.id)
            assertEquals("/upnp/control/AVTransport1", dlnaDevice.controlUrl.path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun lanMediaServerSupportsRangesAndRejectsInvalidRangesAndUnknownTokens() {
        val context = RuntimeEnvironment.getApplication()
        val source = File(context.filesDir, "lan-range-test-${System.nanoTime()}.mp4")
        source.writeBytes("0123456789".toByteArray(Charsets.US_ASCII))
        val server = LanMediaServer.start(context, source.absolutePath, "video/mp4")
        val parsedServerUrl = java.net.URI(server.url)
        assertEquals("http", parsedServerUrl.scheme)
        assertNotNull("DLNA URL must have a valid host", parsedServerUrl.host)
        assertTrue("DLNA URL must use a valid TCP port", parsedServerUrl.port in 1..65535)
        assertEquals("DLNA URL path must match the server token", server.requestPath, parsedServerUrl.path)
        val port = parsedServerUrl.port

        fun request(path: String, method: String = "GET", range: String? = null): String {
            val socket = Socket(java.net.InetAddress.getLoopbackAddress(), port)
            try {
                socket.soTimeout = 3_000
                val request = buildString {
                    append("$method $path HTTP/1.1\r\n")
                    append("Host: localhost\r\n")
                    if (range != null) append("Range: $range\r\n")
                    append("Connection: close\r\n\r\n")
                }
                socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
                return socket.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
            } finally {
                socket.close()
            }
        }

        try {
            val partial = request(server.requestPath, range = "bytes=2-5")
            assertTrue("Expected 206 response: $partial", partial.startsWith("HTTP/1.1 206"))
            assertTrue(partial.contains("Content-Range: bytes 2-5/10\r\n"))
            assertTrue(partial.endsWith("2345"))

            val invalid = request(server.requestPath, range = "bytes=10-")
            assertTrue("Expected 416 response: $invalid", invalid.startsWith("HTTP/1.1 416"))
            assertTrue(invalid.contains("Content-Range: bytes */10"))

            val reversed = request(server.requestPath, range = "bytes=5-3")
            assertTrue("Reversed byte range must be rejected: $reversed", reversed.startsWith("HTTP/1.1 416"))

            val malformed = request(server.requestPath, range = "bytes=1-not-a-number")
            assertTrue("Malformed byte range must be rejected: $malformed", malformed.startsWith("HTTP/1.1 416"))

            val unknownToken = request("/not-the-server-token")
            assertTrue("Unknown token must not expose the media: $unknownToken", unknownToken.startsWith("HTTP/1.1 404"))

            val head = request(server.requestPath, method = "HEAD")
            assertTrue("Expected HEAD response: $head", head.startsWith("HTTP/1.1 200"))
            assertTrue(head.contains("Content-Length: 10\r\n"))
            assertTrue(head.endsWith("\r\n\r\n"))
        } finally {
            server.close()
            source.delete()
        }
    }

    @Test
    fun localProxyPreservesSignedQueryParametersWhenRewritingHlsReferences() {
        val upstream = MockWebServer()
        val relativeReference =
            "../segments/part.ts?Policy=abc%2Fdef%3D&Expires=1790000000&Signature=a%2Bb%2Fc"
        val absoluteReference =
            "https://cdn.example/video/seg2.ts?token=xy%2Fz%3D&expires=1790000000&sig=p%2Bq%2Fr"
        upstream.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/vnd.apple.mpegurl")
                .setBody("#EXTM3U\n$relativeReference\n$absoluteReference\n")
        )
        upstream.start()
        val proxy = LocalStreamHeaderProxy(baseHeaders = emptyMap())
        try {
            val playlistUrl = upstream.url("/hls/master.m3u8").toString()
            val proxiedPlaylist = proxy.registerUrl(playlistUrl)
            OkHttpClient().newCall(Request.Builder().url(proxiedPlaylist).get().build()).execute().use { response ->
                assertEquals(200, response.code)
                val rewrittenReferences = response.body?.string().orEmpty()
                    .lineSequence()
                    .filter { it.contains("/proxy?u=") }
                    .toList()
                assertEquals("Both signed references should be proxied", 2, rewrittenReferences.size)

                val decodedTargets = rewrittenReferences.map {
                    java.net.URLDecoder.decode(it.substringAfter("?u="), "UTF-8")
                }
                val expectedRelative = java.net.URI(playlistUrl).resolve(relativeReference).toString()
                assertEquals(expectedRelative, decodedTargets[0])
                assertEquals(absoluteReference, decodedTargets[1])
                assertTrue(decodedTargets[0].contains("Policy=abc%2Fdef%3D"))
                assertTrue(decodedTargets[0].contains("Signature=a%2Bb%2Fc"))
                assertTrue(decodedTargets[1].contains("sig=p%2Bq%2Fr"))
            }
        } finally {
            proxy.close()
            upstream.shutdown()
        }
    }

}
