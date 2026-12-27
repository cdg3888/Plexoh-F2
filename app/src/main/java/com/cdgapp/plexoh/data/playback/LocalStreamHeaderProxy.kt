package com.cdgapp.plexoh.data.playback

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Lightweight local proxy allowing media players to play remote streams requiring
 * Cookie, Authorization, Origin, Referer, and User-Agent headers, including HLS playlists.
 */
class LocalStreamHeaderProxy(
    private val baseHeaders: Map<String, String>,
    baseClient: OkHttpClient = DEFAULT_HTTP_CLIENT,
    private val bindAddress: InetAddress = InetAddress.getByName("127.0.0.1"),
    private val advertisedHost: String = bindAddress.hostAddress ?: "127.0.0.1",
    requireAccessToken: Boolean = true,
    private val defaultMimeType: String? = null
) : Closeable {

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val running = AtomicBoolean(true)
    private val serverSocket = ServerSocket(0, 32, bindAddress)
    private val port: Int = serverSocket.localPort
    private val accessToken: String? = if (requireAccessToken) {
        UUID.randomUUID().toString().replace("-", "")
    } else {
        null
    }
    @Volatile private var rootOrigin: String? = null
    private val baseUrl: String = buildString {
        append("http://")
        append(advertisedHost)
        append(':')
        append(port)
        accessToken?.let { append("/$it") }
    }
    private val executor = ThreadPoolExecutor(6, 6, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(24))
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val activeCalls = ConcurrentHashMap.newKeySet<Call>()
    private val callsByResponse = ConcurrentHashMap<Response, Call>()
    private val perUrlHeaders: MutableMap<String, Map<String, String>> = Collections.synchronizedMap(
        object : LinkedHashMap<String, Map<String, String>>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, String>>?): Boolean =
                size > MAX_URL_HEADER_ENTRIES
        }
    )

    init {
        Thread({
            while (running.get() && !serverSocket.isClosed) {
                val clientSocket = runCatching { serverSocket.accept() }.getOrNull() ?: break
                if (!running.get()) {
                    runCatching { clientSocket.close() }
                    break
                }
                activeSockets.add(clientSocket)
                try {
                    executor.execute {
                        try { handleClient(clientSocket) } finally { activeSockets.remove(clientSocket) }
                    }
                } catch (_: RejectedExecutionException) {
                    activeSockets.remove(clientSocket)
                    runCatching { clientSocket.close() }
                }
            }
        }, "plexoh-header-proxy-accept").apply {
            isDaemon = true
            start()
        }
    }

    fun registerUrl(targetUrl: String, extraHeaders: Map<String, String> = emptyMap()): String {
        require(targetUrl.startsWith("http://", true) || targetUrl.startsWith("https://", true)) {
            "El proxy solo admite streams HTTP(S)"
        }
        val parsedTarget = runCatching { URI(targetUrl) }.getOrNull()
            ?: error("La URL del stream no es válida")
        require(parsedTarget.rawUserInfo == null) {
            "La URL del stream no puede incluir credenciales incrustadas"
        }
        val targetOrigin = originOf(targetUrl)
            ?: error("La URL del stream no tiene un origen HTTP válido")
        synchronized(this) {
            if (rootOrigin == null) rootOrigin = targetOrigin
        }
        perUrlHeaders[targetUrl] = extraHeaders
        val encoded = URLEncoder.encode(targetUrl, "UTF-8")
        return "$baseUrl/proxy?u=$encoded"
    }

    private fun handleClient(socket: Socket) {
        socket.use { clientSock ->
            runCatching {
                clientSock.soTimeout = 15_000
                val input = BufferedInputStream(clientSock.getInputStream())
                val requestLine = readBoundedLine(input, MAX_REQUEST_LINE_BYTES) ?: return
                val parts = requestLine.split(' ')
                if (parts.size != 3 || parts.any { it.isEmpty() } ||
                    !parts[0].matches(REQUEST_METHOD_REGEX) ||
                    !parts[1].startsWith("/") ||
                    parts[2] !in setOf("HTTP/1.0", "HTTP/1.1")
                ) {
                    writeSimpleStatus(clientSock, 400, "Bad Request")
                    return
                }
                val method = parts[0].uppercase()
                if (method != "GET" && method != "HEAD" && method != "OPTIONS") {
                    writeSimpleStatus(clientSock, 405, "Method Not Allowed")
                    return
                }
                val rawPath = parts[1]

                val incomingHeaders = linkedMapOf<String, String>()
                var headerBytes = 0
                var headerLines = 0
                var headersTerminated = false
                while (headerLines < MAX_REQUEST_HEADER_LINES) {
                    val line = readBoundedLine(input, MAX_REQUEST_HEADER_LINE_BYTES) ?: run {
                        writeSimpleStatus(clientSock, 400, "Bad Request")
                        return
                    }
                    headerBytes += line.length + 2
                    if (headerBytes > MAX_REQUEST_HEADER_BYTES) {
                        writeSimpleStatus(clientSock, 431, "Request Header Fields Too Large")
                        return
                    }
                    if (line.isEmpty()) {
                        headersTerminated = true
                        break
                    }
                    val idx = line.indexOf(':')
                    val name = if (idx > 0) line.substring(0, idx) else ""
                    val value = if (idx > 0) line.substring(idx + 1).trim() else ""
                    if (idx <= 0 || !REQUEST_HEADER_NAME_REGEX.matches(name) ||
                        value.any { (it.code < 32 && it != '\t') || it.code == 127 }
                    ) {
                        writeSimpleStatus(clientSock, 400, "Bad Request")
                        return
                    }
                    incomingHeaders[name] = value
                    headerLines++
                }
                if (!headersTerminated) {
                    writeSimpleStatus(clientSock, 431, "Request Header Fields Too Large")
                    return
                }

                if (method == "OPTIONS") {
                    if (extractTargetUrl(rawPath) == null) {
                        writeSimpleStatus(clientSock, 404, "Not Found")
                        return
                    }
                    val out = BufferedOutputStream(clientSock.getOutputStream())
                    out.write(
                        (
                            "HTTP/1.1 204 No Content\r\n" +
                                CORS_HEADERS +
                                "Access-Control-Max-Age: 86400\r\n" +
                                "Content-Length: 0\r\n" +
                                "Connection: close\r\n\r\n"
                            ).toByteArray(Charsets.US_ASCII)
                    )
                    out.flush()
                    return
                }

                val targetUrl = extractTargetUrl(rawPath) ?: run {
                    writeSimpleStatus(clientSock, 404, "Not Found")
                    return
                }
                val reqBuilder = Request.Builder().url(targetUrl)
                if (method == "HEAD") {
                    reqBuilder.head()
                } else {
                    reqBuilder.get()
                }

                val targetOrigin = originOf(targetUrl)
                val sameTrustedOrigin = targetOrigin != null && targetOrigin == rootOrigin
                val mergedHeaders = LinkedHashMap<String, String>()
                mergedHeaders.putAll(baseHeaders)
                perUrlHeaders[targetUrl]?.let { mergedHeaders.putAll(it) }

                // En modo LAN, filtrar credenciales DESPUÉS de combinar todas las fuentes.
                // De lo contrario, perUrlHeaders podría volver a introducirlas tras filtrar baseHeaders.
                if (!sameTrustedOrigin) {
                    mergedHeaders.keys
                        .filter { isSensitiveCredentialHeader(it) }
                        .toList()
                        .forEach(mergedHeaders::remove)
                }

                mergedHeaders.forEach { (k, v) ->
                    if (isForwardableHeader(k, v)) {
                        reqBuilder.header(k, v)
                    }
                }
                incomingHeaders.entries.firstOrNull { it.key.equals("Range", ignoreCase = true) }?.let { (_, rangeVal) ->
                    reqBuilder.header("Range", rangeVal)
                }

                val upstreamResult = executeWithSafeRedirects(reqBuilder.build())
                try {
                    upstreamResult.first.use { upstream ->
                    val out = BufferedOutputStream(clientSock.getOutputStream())
                    val upstreamContentType = upstream.header("Content-Type").orEmpty()
                    val cleanUrlPath = targetUrl.substringBefore('?').substringBefore('#').lowercase()
                    val resolvedCleanPath = upstream.request.url.encodedPath.lowercase()
                    val isM3u8 = cleanUrlPath.endsWith(".m3u8") ||
                        resolvedCleanPath.endsWith(".m3u8") ||
                        upstreamContentType.contains("mpegurl", ignoreCase = true)

                    if (upstream.isSuccessful && isM3u8 && method != "HEAD") {
                        val rawPlaylist = upstream.body?.byteStream()?.use {
                            readBoundedUtf8(it, MAX_HLS_PLAYLIST_BYTES)
                        }
                        if (rawPlaylist == null) {
                            writeSimpleStatus(clientSock, 413, "Payload Too Large")
                            return
                        }
                        val rewritten = rewriteHlsPlaylist(rawPlaylist, upstream.request.url.toString())
                        val bytes = rewritten.toByteArray(Charsets.UTF_8)
                        val statusMsg = upstream.message.ifBlank { "OK" }
                        out.write("HTTP/1.1 ${upstream.code} $statusMsg\r\n".toByteArray(Charsets.US_ASCII))
                        out.write("Content-Type: application/vnd.apple.mpegurl; charset=utf-8\r\n".toByteArray(Charsets.US_ASCII))
                        out.write("Content-Length: ${bytes.size}\r\n".toByteArray(Charsets.US_ASCII))
                        out.write(CORS_HEADERS.toByteArray(Charsets.US_ASCII))
                        out.write("Connection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        out.write(bytes)
                        out.flush()
                    } else {
                        val effectiveContentType = resolveEffectiveContentType(
                            upstreamContentType = upstreamContentType,
                            targetUrl = targetUrl,
                            resolvedUrl = upstream.request.url.toString(),
                            isM3u8 = isM3u8
                        )
                        val statusMsg = upstream.message.ifBlank { "OK" }
                        out.write("HTTP/1.1 ${upstream.code} $statusMsg\r\n".toByteArray(Charsets.US_ASCII))
                        if (effectiveContentType.isNotBlank()) {
                            out.write("Content-Type: $effectiveContentType\r\n".toByteArray(Charsets.US_ASCII))
                        }
                        upstream.header("Content-Length")?.let {
                            out.write("Content-Length: $it\r\n".toByteArray(Charsets.US_ASCII))
                        }
                        upstream.header("Content-Range")?.let {
                            out.write("Content-Range: $it\r\n".toByteArray(Charsets.US_ASCII))
                        }
                        val acceptRanges = upstream.header("Accept-Ranges")
                        if (!acceptRanges.isNullOrBlank()) {
                            out.write("Accept-Ranges: $acceptRanges\r\n".toByteArray(Charsets.US_ASCII))
                        } else if (!isM3u8) {
                            out.write("Accept-Ranges: bytes\r\n".toByteArray(Charsets.US_ASCII))
                        }
                        out.write("transferMode.dlna.org: Streaming\r\n".toByteArray(Charsets.US_ASCII))
                        out.write(CORS_HEADERS.toByteArray(Charsets.US_ASCII))
                        out.write("Connection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))

                        if (method != "HEAD") {
                            upstream.body?.byteStream()?.use { bodyStream ->
                                val buffer = ByteArray(16 * 1024)
                                while (running.get()) {
                                    val read = bodyStream.read(buffer)
                                    if (read == -1) break
                                    out.write(buffer, 0, read)
                                }
                            }
                        }
                        out.flush()
                    }
                    }
                } finally {
                    activeCalls.remove(upstreamResult.second)
                    callsByResponse.remove(upstreamResult.first)
                }
            }
        }
    }

    /**
     * Follow redirects manually so credentials are re-evaluated at every hop.
     * OkHttp's automatic redirect handling can retain custom Cookie headers.
     */
    private fun executeWithSafeRedirects(initialRequest: Request): Pair<Response, Call> {
        var request = initialRequest
        for (redirectCount in 0..MAX_REDIRECTS) {
            val call = client.newCall(request)
            activeCalls.add(call)
            val response = try {
                call.execute()
            } catch (error: IOException) {
                activeCalls.remove(call)
                throw error
            }
            val location = response.header("Location")
            if (response.code !in REDIRECT_CODES || location.isNullOrBlank() || redirectCount == MAX_REDIRECTS) {
                callsByResponse[response] = call
                return response to call
            }

            val nextUrl = response.request.url.resolve(location)
            if (nextUrl == null || (nextUrl.scheme != "http" && nextUrl.scheme != "https")) {
                callsByResponse[response] = call
                return response to call
            }
            // Never downgrade a secure stream to plain HTTP through a redirect.
            if (response.request.url.isHttps && !nextUrl.isHttps) {
                callsByResponse[response] = call
                return response to call
            }

            val nextBuilder = request.newBuilder().url(nextUrl)
            val currentOrigin = originOf(response.request.url.toString())
            val nextOrigin = originOf(nextUrl.toString())
            if (nextOrigin == null || nextOrigin != currentOrigin) {
                // Credentials are scoped to the current origin, even when the local proxy
                // does not require an access token (normal in-app playback).
                request.headers.names()
                    .filter(::isSensitiveCredentialHeader)
                    .forEach(nextBuilder::removeHeader)
            }
            response.close()
            activeCalls.remove(call)
            request = nextBuilder.build()
        }
        throw IOException("Too many redirects")
    }

    private fun readBoundedLine(input: BufferedInputStream, maxBytes: Int): String? {
        val bytes = ByteArray(maxBytes + 1)
        var count = 0
        while (count <= maxBytes) {
            val next = input.read()
            if (next < 0) return if (count == 0) null else String(bytes, 0, count, Charsets.ISO_8859_1)
            if (next == '\n'.code) break
            if (next != '\r'.code) {
                bytes[count] = next.toByte()
                count++
            }
        }
        if (count > maxBytes) return null
        return String(bytes, 0, count, Charsets.ISO_8859_1)
    }

    private fun writeSimpleStatus(socket: Socket, code: Int, reason: String) {
        val out = BufferedOutputStream(socket.getOutputStream())
        out.write(
            (
                "HTTP/1.1 $code $reason\r\n" +
                    CORS_HEADERS +
                    "Content-Length: 0\r\n" +
                    "Connection: close\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII)
        )
        out.flush()
    }

    private fun resolveEffectiveContentType(
        upstreamContentType: String,
        targetUrl: String,
        resolvedUrl: String,
        isM3u8: Boolean
    ): String {
        if (isM3u8) return "application/vnd.apple.mpegurl; charset=utf-8"
        val normalized = upstreamContentType.substringBefore(';').trim().lowercase()
        val isGenericBinary = normalized.isBlank() ||
            normalized == "application/octet-stream" ||
            normalized == "binary/octet-stream"
        if (!isGenericBinary) return upstreamContentType
        return MediaMimeResolver.inferMimeType(resolvedUrl)
            ?: MediaMimeResolver.inferMimeType(targetUrl)
            ?: defaultMimeType?.takeIf { it.isNotBlank() }
            ?: upstreamContentType
    }

    private fun extractTargetUrl(rawPath: String): String? {
        val authorizedPath = if (accessToken == null) {
            rawPath
        } else {
            val prefix = "/$accessToken/"
            if (!rawPath.startsWith(prefix)) return null
            rawPath.removePrefix("/$accessToken")
        }
        val query = authorizedPath.substringAfter('?', "")
        if (query.isBlank()) return null
        val encoded = query.split('&')
            .firstOrNull { it.startsWith("u=") }
            ?.substringAfter('=')
            ?: return null
        val targetUrl = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrNull()
            ?: return null
        if (targetUrl !in perUrlHeaders) return null
        return targetUrl.takeIf {
            it.startsWith("http://", true) || it.startsWith("https://", true)
        }
    }

    /**
     * Credential-bearing headers must never cross an origin boundary.
     * Include common API-key and token aliases, not only HTTP auth headers.
     */
    private fun isSensitiveCredentialHeader(name: String): Boolean {
        val normalized = name.trim().lowercase()
        return normalized in setOf(
            "cookie",
            "authorization",
            "proxy-authorization",
            "api-key",
            "x-api-key",
            "x-auth-token",
            "x-access-token",
            "x-refresh-token",
            "x-amz-security-token"
        ) || normalized.contains("token") ||
            normalized.contains("client-secret") ||
            normalized.endsWith("-api-key")
    }

    private fun originOf(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val port = when {
            uri.port >= 0 -> uri.port
            scheme == "https" -> 443
            else -> 80
        }
        return "$scheme://$host:$port"
    }

    private fun isForwardableHeader(name: String, value: String): Boolean {
        if (name.isBlank() || value.isBlank() || '\r' in value || '\n' in value) return false
        if (name.equals("Host", true) || name.equals("Range", true)) return false
        if (accessToken == null) return true
        return name.lowercase() in LAN_CAST_HEADERS
    }

    private fun readBoundedUtf8(input: InputStream, maxBytes: Int): String? {
        val output = ByteArrayOutputStream(minOf(maxBytes, 8 * 1024))
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            if (read > maxBytes - total) return null
            output.write(buffer, 0, read)
            total += read
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun rewriteHlsPlaylist(body: String, playlistUrl: String): String {
        val baseUri = runCatching { URI(playlistUrl) }.getOrNull() ?: return body
        return body.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trim()
            when {
                trimmed.isBlank() -> line
                trimmed.startsWith("#") -> {
                    URI_ATTR_REGEX.replace(line) { match ->
                        val rawRef = match.groupValues[1]
                        val proxiedRef = rewriteHlsReference(baseUri, rawRef)
                        """URI="$proxiedRef""""
                    }
                }
                else -> rewriteHlsReference(baseUri, trimmed)
            }
        }
    }

    /**
     * HLS may contain URI attributes that are not network resources (for example data: URIs).
     * Only HTTP(S) references can be registered with this proxy. Preserve other references
     * and malformed URLs rather than aborting the entire playlist response.
     */
    private fun rewriteHlsReference(baseUri: URI, rawReference: String): String {
        val resolved = runCatching { baseUri.resolve(rawReference).toString() }.getOrNull()
            ?: return rawReference
        val uri = runCatching { URI(resolved) }.getOrNull() ?: return rawReference
        val isHttp = (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
            !uri.host.isNullOrBlank()
        if (!isHttp) return rawReference
        return runCatching { registerUrl(resolved) }.getOrDefault(rawReference)
    }

    override fun close() {
        running.set(false)
        runCatching { serverSocket.close() }
        // Concurrent collections can change between toList()'s size check and iteration.
        // Iterate their weakly-consistent views directly so shutdown cannot throw
        // NoSuchElementException while request workers are removing entries.
        activeSockets.forEach { socket -> runCatching { socket.close() } }
        activeCalls.forEach { call -> runCatching { call.cancel() } }
        activeCalls.clear()
        callsByResponse.clear()
        runCatching { executor.shutdownNow() }
    }

    companion object {
        private const val MAX_REDIRECTS = 10
        private const val MAX_REQUEST_LINE_BYTES = 16_384
        private const val MAX_REQUEST_HEADER_LINE_BYTES = 4_096
        private const val MAX_REQUEST_HEADER_BYTES = 16_384
        private const val MAX_REQUEST_HEADER_LINES = 64
        private val REQUEST_METHOD_REGEX = Regex("^[A-Za-z]+$")
        private val REQUEST_HEADER_NAME_REGEX = Regex("^[!#$%&'*+.^_|~0-9A-Za-z-]+$")
        private val REDIRECT_CODES = setOf(300, 301, 302, 303, 307, 308)
        private const val MAX_URL_HEADER_ENTRIES = 4_096
        private const val MAX_HLS_PLAYLIST_BYTES = 2 * 1024 * 1024
        private const val CORS_HEADERS =
            "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Range, Content-Type, Accept, Origin\r\n" +
                "Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges, Content-Type\r\n"
        private val LAN_CAST_HEADERS = setOf(
            "accept",
            "accept-language",
            "authorization",
            "cookie",
            "origin",
            "referer",
            "sec-fetch-dest",
            "sec-fetch-mode",
            "sec-fetch-site",
            "user-agent"
        )
        private val URI_ATTR_REGEX = Regex("""URI="([^"]+)"""")
        private val DEFAULT_HTTP_CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        fun forLanCast(
            baseHeaders: Map<String, String>,
            defaultMimeType: String? = null
        ): LocalStreamHeaderProxy {
            val host = resolveLanAddress()
            return LocalStreamHeaderProxy(
                baseHeaders = baseHeaders,
                bindAddress = InetAddress.getByName("0.0.0.0"),
                advertisedHost = host.hostAddress
                    ?: error("No se pudo determinar la dirección local para la transmisión"),
                requireAccessToken = true,
                defaultMimeType = defaultMimeType
            )
        }

        internal fun resolveLanAddress(): InetAddress {
            val interfaces = NetworkInterface.getNetworkInterfaces()
                ?: error("No se encontró una dirección IPv4 de la red local")
            return selectPreferredLanAddress(Collections.list(interfaces))
                ?: error("No se encontró una dirección IPv4 de la red local")
        }

        internal fun selectPreferredLanAddress(interfaces: List<NetworkInterface>): InetAddress? {
            var bestScore = Int.MIN_VALUE
            var bestAddress: InetAddress? = null
            for (network in interfaces) {
                val up = runCatching { network.isUp }.getOrDefault(false)
                val loopback = runCatching { network.isLoopback }.getOrDefault(true)
                if (!up || loopback) continue
                val ifaceName = network.name.orEmpty().lowercase()
                val ifacePriority = when {
                    ifaceName.startsWith("wlan") || ifaceName.startsWith("wifi") ||
                        ifaceName.startsWith("eth") || ifaceName.startsWith("en") -> 100
                    ifaceName.startsWith("ap") || ifaceName.startsWith("swlan") -> 60
                    ifaceName.startsWith("rmnet") || ifaceName.startsWith("ccmni") ||
                        ifaceName.startsWith("pdp") -> -100
                    ifaceName.startsWith("tun") || ifaceName.startsWith("ppp") ||
                        ifaceName.startsWith("tap") || ifaceName.startsWith("wg") -> -120
                    ifaceName.startsWith("p2p") || ifaceName.startsWith("dummy") -> -80
                    else -> 10
                }
                val addresses = network.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (!address.isLoopbackAddress &&
                        address.isSiteLocalAddress &&
                        address.address.size == 4
                    ) {
                        val host = address.hostAddress.orEmpty()
                        val subnetPriority = if (host.startsWith("192.168.")) 20 else 0
                        val score = ifacePriority + subnetPriority
                        if (score > bestScore) {
                            bestScore = score
                            bestAddress = address
                        }
                    }
                }
            }
            return bestAddress
        }
    }
}
