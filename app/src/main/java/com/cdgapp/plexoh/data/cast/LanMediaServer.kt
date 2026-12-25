package com.cdgapp.plexoh.data.cast

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.util.Base64
import com.cdgapp.plexoh.data.playback.LocalStreamHeaderProxy
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.FilterInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keep caller-controlled MIME values out of raw HTTP response headers.
 * Invalid values (including CR/LF header injection attempts) fall back to a safe generic type.
 */
internal fun sanitizeLanMimeType(value: String): String {
    val candidate = value.trim()
    val token = Regex("""^[A-Za-z0-9._+-]+/[A-Za-z0-9._+-]+$""")
    return if (candidate.length <= 127 && token.matches(candidate)) candidate else "application/octet-stream"
}

internal class LanMediaServer private constructor(
    private val openSource: () -> InputStream,
    private val fileSize: Long,
    private val mimeType: String,
    private val serverSocket: ServerSocket,
    private val token: String
) : AutoCloseable {
    private val running = AtomicBoolean(true)
    private val clients = ThreadPoolExecutor(3, 3, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(12))
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()

    init {
        Thread({ acceptClients() }, "plexoh-lan-media").apply {
            isDaemon = true
            start()
        }
    }

    internal val requestPath: String = "/$token"
    val url: String = "http://${resolveLanAddress().hostAddress ?: error("No se pudo obtener la dirección IP local")}:${serverSocket.localPort}$requestPath"

    private fun acceptClients() {
        while (running.get()) {
            val socket = try {
                serverSocket.accept()
            } catch (_: java.io.IOException) {
                if (running.get()) close()
                return
            }
            if (!running.get()) {
                runCatching { socket.close() }
                return
            }
            activeSockets.add(socket)
            try {
                clients.execute {
                    try { serve(socket) } finally { activeSockets.remove(socket) }
                }
            } catch (_: RejectedExecutionException) {
                activeSockets.remove(socket)
                runCatching { socket.close() }
            }
        }
    }

    private fun serve(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 15_000
            val input = BufferedInputStream(client.getInputStream())
            val requestLine = readBoundedLine(input, 2_048) ?: return
            val parts = requestLine.split(' ')
            if (parts.size != 3 || parts.any { it.isEmpty() } ||
                !parts[0].matches(Regex("^[A-Za-z]+$")) ||
                !parts[1].startsWith("/") ||
                parts[2] !in setOf("HTTP/1.0", "HTTP/1.1")
            ) {
                writeError(client, 400, "Bad Request")
                return
            }
            val method = parts[0].uppercase()
            if (method == "OPTIONS") {
                if (parts[1] != "/$token") {
                    writeError(client, 404, "Not Found")
                    return
                }
                val output = BufferedOutputStream(client.getOutputStream())
                output.write(
                    (
                        "HTTP/1.1 204 No Content\r\n" +
                            "Access-Control-Allow-Origin: *\r\n" +
                            "Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n" +
                            "Access-Control-Allow-Headers: Range, Content-Type, Accept, Origin\r\n" +
                            "Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges, Content-Type\r\n" +
                            "Access-Control-Max-Age: 86400\r\n" +
                            "Content-Length: 0\r\nConnection: close\r\n\r\n"
                        ).toByteArray(Charsets.US_ASCII)
                )
                output.flush()
                return
            }
            if (method != "GET" && method != "HEAD") {
                writeError(client, 405, "Method Not Allowed")
                return
            }
            if (parts[1] != "/$token") {
                writeError(client, 404, "Not Found")
                return
            }
            val headers = linkedMapOf<String, String>()
            var totalHeaderBytes = 0
            var lineCount = 0
            var headersTerminated = false
            while (lineCount < MAX_HEADER_LINES) {
                val line = readBoundedLine(input, MAX_HEADER_LINE_BYTES) ?: run {
                    writeError(client, 400, "Bad Request")
                    return
                }
                totalHeaderBytes += line.length + 2
                if (totalHeaderBytes > MAX_HEADER_BYTES) {
                    writeError(client, 431, "Request Header Fields Too Large")
                    return
                }
                if (line.isEmpty()) {
                    headersTerminated = true
                    break
                }
                val separator = line.indexOf(':')
                val name = if (separator > 0) line.substring(0, separator) else ""
                val value = if (separator > 0) line.substring(separator + 1).trim() else ""
                if (separator <= 0 || !HEADER_NAME_REGEX.matches(name) ||
                    value.any { (it.code < 32 && it != '\t') || it.code == 127 }
                ) {
                    writeError(client, 400, "Bad Request")
                    return
                }
                headers[name.lowercase()] = value
                lineCount++
            }
            if (!headersTerminated) {
                writeError(client, 431, "Request Header Fields Too Large")
                return
            }
            val range = parseRange(headers["range"], fileSize)
            if (range == null && headers["range"] != null) {
                val output = BufferedOutputStream(client.getOutputStream())
                val response =
                    "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                        "Content-Range: bytes */$fileSize\r\nConnection: close\r\n\r\n"
                output.write(response.toByteArray(Charsets.US_ASCII))
                output.flush()
                return
            }
            val start = range?.first ?: 0L
            val end = range?.last ?: (fileSize - 1L)
            val length = (end - start + 1L).coerceAtLeast(0L)
            val status = if (range == null) "200 OK" else "206 Partial Content"
            val output = BufferedOutputStream(client.getOutputStream())
            val responseHeaders =
                "HTTP/1.1 $status\r\n" +
                    "Content-Type: $mimeType\r\n" +
                    "Content-Length: $length\r\n" +
                    "Accept-Ranges: bytes\r\n" +
                    (if (range == null) "" else "Content-Range: bytes $start-$end/$fileSize\r\n") +
                    "transferMode.dlna.org: Streaming\r\n" +
                    "contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges, Content-Type\r\n" +
                    "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
            output.write(responseHeaders.toByteArray(Charsets.US_ASCII))
            if (method == "GET" && length > 0L) {
                openSource().use { stream ->
                    skipFully(stream, start)
                    val buffer = ByteArray(32 * 1024)
                    var remaining = length
                    while (remaining > 0L) {
                        val read = stream.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                        if (read < 0) {
                            throw java.io.EOFException(
                                "El archivo multimedia terminó antes de completar la respuesta HTTP; faltan $remaining bytes."
                            )
                        }
                        output.write(buffer, 0, read)
                        remaining -= read
                    }
                }
            }
            output.flush()
        }
    }

    private fun writeError(socket: Socket, code: Int, reason: String) {
        val output = BufferedOutputStream(socket.getOutputStream())
        output.write("HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    override fun close() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket.close() }
        activeSockets.toList().forEach { runCatching { it.close() } }
        clients.shutdownNow()
    }

    private data class ByteRange(val first: Long, val last: Long)

    private fun parseRange(header: String?, totalSize: Long): ByteRange? {
        if (header == null) return null
        if (!header.startsWith("bytes=") || totalSize <= 0L || header.contains(',')) return null
        val parts = header.removePrefix("bytes=").split('-', limit = 2)
        if (parts.size != 2) return null
        val first: Long
        val last: Long
        if (parts[0].isBlank()) {
            val suffix = parts[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
            first = (totalSize - suffix).coerceAtLeast(0L)
            last = totalSize - 1L
        } else {
            first = parts[0].toLongOrNull()?.takeIf { it >= 0L } ?: return null
            last = if (parts[1].isBlank()) {
                totalSize - 1L
            } else {
                parts[1].toLongOrNull()?.takeIf { it >= first } ?: return null
            }
        }
        if (first >= totalSize) return null
        return ByteRange(first, last.coerceAtMost(totalSize - 1L))
    }

    private fun readBoundedLine(input: BufferedInputStream, maxBytes: Int): String? {
        val bytes = ArrayList<Byte>(minOf(maxBytes, 128))
        while (bytes.size <= maxBytes) {
            val next = input.read()
            if (next < 0) return if (bytes.isEmpty()) null else bytes.toByteArray().toString(Charsets.ISO_8859_1)
            if (next == '\n'.code) break
            if (next != '\r'.code) bytes.add(next.toByte())
        }
        if (bytes.size > maxBytes) return null
        return bytes.toByteArray().toString(Charsets.ISO_8859_1)
    }

    private fun skipFully(stream: InputStream, amount: Long) {
        var remaining = amount
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped <= 0L) {
                if (stream.read() < 0) {
                    throw java.io.EOFException(
                        "No se pudo posicionar el flujo multimedia: faltan $remaining bytes antes del rango solicitado."
                    )
                }
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }

    private fun resolveLanAddress(): InetAddress = LocalStreamHeaderProxy.resolveLanAddress()

    companion object {
        private const val MAX_HEADER_LINES = 64
        private val HEADER_NAME_REGEX = Regex("^[!#$%&'*+.^_|~0-9A-Za-z-]+$")
        private const val MAX_HEADER_LINE_BYTES = 4_096
        private const val MAX_HEADER_BYTES = 16_384

        fun start(context: Context, path: String, mimeType: String): LanMediaServer {
            val uri = Uri.parse(path)
            if (uri.scheme.equals("content", ignoreCase = true)) {
                var size = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
                    ?: -1L
                if (size <= 0L) {
                    size = context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.SIZE),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && cursor.moveToFirst()) cursor.getLong(sizeIdx) else -1L
                    } ?: -1L
                }
                require(size > 0L) { "El archivo no informa un tamaño reproducible por DLNA" }
                val sourceFactory = {
                    val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
                        ?: error("El archivo local dejó de estar disponible")
                    object : FilterInputStream(FileInputStream(descriptor.fileDescriptor)) {
                        override fun close() {
                            try {
                                super.close()
                            } finally {
                                descriptor.close()
                            }
                        }
                    }
                }
                return startServer(sourceFactory, size, mimeType)
            }
            val rawPath = if (uri.scheme.equals("file", ignoreCase = true)) uri.path.orEmpty() else path
            val file = File(rawPath).canonicalFile
            val ownedRoots = listOfNotNull(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                context.filesDir,
                context.cacheDir,
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
            ).map { it.canonicalFile.path.trimEnd(File.separatorChar) + File.separator }
            require(ownedRoots.any { file.path.startsWith(it) }) {
                "Solo se pueden transmitir archivos locales administrados por Plexoh"
            }
            require(file.isFile && file.canRead()) { "El archivo local no está disponible para transmitir" }
            return startServer({ FileInputStream(file) }, file.length(), mimeType)
        }

        private fun startServer(
            source: () -> InputStream,
            size: Long,
            mimeType: String
        ): LanMediaServer {
            require(size > 0L) { "El archivo local está vacío o no se puede medir" }
            val safeMimeType = sanitizeLanMimeType(mimeType)
            val socket = ServerSocket(0, 8, InetAddress.getByName("0.0.0.0"))
            return try {
                LanMediaServer(source, size, safeMimeType, socket, randomToken())
            } catch (error: Exception) {
                socket.close()
                throw error
            }
        }

        private fun randomToken(): String {
            val random = ByteArray(24)
            SecureRandom().nextBytes(random)
            return Base64.encodeToString(
                random,
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
            )
        }
    }
}
