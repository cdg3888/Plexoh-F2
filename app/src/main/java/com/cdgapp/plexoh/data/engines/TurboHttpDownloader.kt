package com.cdgapp.plexoh.data.engines

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class ByteChunkWindow(
    val index: Int,
    val start: Long,
    val end: Long,
    var downloaded: Long = 0L
) {
    val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
    val nextOffset: Long get() = start + downloaded
    val isComplete: Boolean get() = nextOffset > end
}

@Singleton
class TurboHttpDownloader @Inject constructor(
    baseHttpClient: OkHttpClient
) {

    constructor() : this(OkHttpClient())

    private val client: OkHttpClient = baseHttpClient.newBuilder()
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun downloadFile(
        url: String,
        destFile: File,
        headers: Map<String, String> = emptyMap(),
        threads: Int = 6,
        onProgress: suspend (downloadedBytes: Long, totalBytes: Long, speedLabel: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        destFile.parentFile?.mkdirs()
        val partFile = File("${destFile.absolutePath}.part")
        val metaFile = File("${destFile.absolutePath}.part.json")
        val effectiveThreads = threads.coerceIn(1, 8)

        val probe = probeServerCapabilities(url, headers)
        if (probe.totalBytes >= MIN_MULTITHREAD_BYTES && probe.supportsRange) {
            try {
                downloadMultiThreadWithResume(
                    url = url,
                    headers = headers,
                    partFile = partFile,
                    metaFile = metaFile,
                    destFile = destFile,
                    totalBytes = probe.totalBytes,
                    threads = effectiveThreads,
                    onProgress = onProgress
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                metaFile.delete()
                partFile.delete()
                downloadSequentialWithResume(
                    url = url,
                    headers = headers,
                    partFile = partFile,
                    metaFile = metaFile,
                    destFile = destFile,
                    knownTotalBytes = probe.totalBytes,
                    supportsRange = probe.supportsRange,
                    onProgress = onProgress
                )
            }
        } else {
            downloadSequentialWithResume(
                url = url,
                headers = headers,
                partFile = partFile,
                metaFile = metaFile,
                destFile = destFile,
                knownTotalBytes = probe.totalBytes,
                supportsRange = probe.supportsRange,
                onProgress = onProgress
            )
        }
    }

    private suspend fun downloadMultiThreadWithResume(
        url: String,
        headers: Map<String, String>,
        partFile: File,
        metaFile: File,
        destFile: File,
        totalBytes: Long,
        threads: Int,
        onProgress: suspend (Long, Long, String) -> Unit
    ) {
        val windows = loadOrInitWindows(partFile, metaFile, totalBytes, threads)
        val initialBytes = windows.sumOf { it.downloaded }
        val totalDownloaded = AtomicLong(initialBytes)
        val lastReportTime = AtomicLong(System.currentTimeMillis())
        val lastMetaSaveTime = AtomicLong(System.currentTimeMillis())
        val lastReportBytes = AtomicLong(initialBytes)
        val metaLock = Any()

        RandomAccessFile(partFile, "rw").use { raf ->
            if (raf.length() != totalBytes) {
                raf.setLength(totalBytes)
            }
            val channel = raf.channel
            try {
                coroutineScope {
                    windows.filterNot { it.isComplete }.map { window ->
                        async(Dispatchers.IO) {
                            downloadWindowWithRetry(
                                url = url,
                                headers = headers,
                                window = window,
                                channel = channel,
                                totalBytes = totalBytes,
                                threads = threads,
                                windows = windows,
                                metaFile = metaFile,
                                metaLock = metaLock,
                                totalDownloaded = totalDownloaded,
                                lastReportTime = lastReportTime,
                                lastMetaSaveTime = lastMetaSaveTime,
                                lastReportBytes = lastReportBytes,
                                onProgress = onProgress
                            )
                        }
                    }.awaitAll()
                }
                channel.force(true)
            } catch (t: Throwable) {
                if (metaFile.parentFile?.isDirectory == true) {
                    try {
                        synchronized(metaLock) {
                            saveWindowsMeta(metaFile, totalBytes, windows)
                        }
                    } catch (metadataFailure: Exception) {
                        t.addSuppressed(metadataFailure)
                    }
                }
                throw t
            }
        }

        promotePartFile(partFile, destFile)
        metaFile.delete()
        onProgress(totalBytes, totalBytes, "Completado")
    }

    private suspend fun downloadWindowWithRetry(
        url: String,
        headers: Map<String, String>,
        window: ByteChunkWindow,
        channel: java.nio.channels.FileChannel,
        totalBytes: Long,
        threads: Int,
        windows: List<ByteChunkWindow>,
        metaFile: File,
        metaLock: Any,
        totalDownloaded: AtomicLong,
        lastReportTime: AtomicLong,
        lastMetaSaveTime: AtomicLong,
        lastReportBytes: AtomicLong,
        onProgress: suspend (Long, Long, String) -> Unit
    ) {
        var lastError: IOException? = null
        for (attempt in 1..MAX_TRANSFER_RETRIES) {
            currentCoroutineContext().ensureActive()
            if (window.isComplete) return
            try {
                val startOffset = window.nextOffset
                val reqBuilder = buildBaseRequest(url, headers)
                    .header("Range", "bytes=$startOffset-${window.end}")

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code != 206) {
                        throw IOException("Respuesta HTTP ${resp.code}; se requiere 206 para el segmento ${window.index}")
                    }
                    val contentRange = parseContentRange(resp.header("Content-Range"))
                        ?: throw IOException("Content-Range ausente o inválido en segmento ${window.index}")
                    val expectedEnd = minOf(window.end, totalBytes - 1L)
                    if (
                        contentRange.start != startOffset ||
                        contentRange.end != expectedEnd ||
                        contentRange.total != totalBytes
                    ) {
                        throw IOException(
                            "Content-Range incompatible en segmento ${window.index}: " +
                                "bytes ${contentRange.start}-${contentRange.end}/${contentRange.total}; " +
                                "se esperaba bytes $startOffset-$expectedEnd/$totalBytes"
                        )
                    }
                    val body = resp.body ?: throw IOException("Cuerpo vacío en segmento ${window.index}")
                    body.byteStream().use { input ->
                        val buffer = ByteArray(128 * 1024)
                        var writePos = startOffset
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (read.toLong() > (window.end - writePos + 1L).coerceAtLeast(0L)) {
                                throw IOException("El servidor envió más bytes de los declarados para el segmento ${window.index}")
                            }
                            val toWrite = read
                            if (toWrite <= 0) break

                            val bb = ByteBuffer.wrap(buffer, 0, toWrite)
                            while (bb.hasRemaining()) {
                                writePos += channel.write(bb, writePos)
                            }
                            window.downloaded += toWrite
                            val currentTotal = totalDownloaded.addAndGet(toWrite.toLong())

                            val now = System.currentTimeMillis()
                            val prevTime = lastReportTime.get()
                            if (now - prevTime >= 200L || currentTotal >= totalBytes) {
                                if (lastReportTime.compareAndSet(prevTime, now)) {
                                    val deltaBytes = currentTotal - lastReportBytes.getAndSet(currentTotal)
                                    val deltaSec = ((now - prevTime).coerceAtLeast(1L)) / 1000.0
                                    val speedBps = (deltaBytes / deltaSec).toLong()
                                    val threadLabel = if (threads == 1) "1 hilo" else "$threads hilos"
                                    val speedStr = "${formatSpeed(speedBps)} • $threadLabel"
                                    val prevMetaSave = lastMetaSaveTime.get()
                                    if ((now - prevMetaSave >= 2_500L || currentTotal >= totalBytes) &&
                                        lastMetaSaveTime.compareAndSet(prevMetaSave, now)
                                    ) {
                                        synchronized(metaLock) {
                                            saveWindowsMeta(metaFile, totalBytes, windows)
                                        }
                                    }
                                    onProgress(currentTotal.coerceAtMost(totalBytes), totalBytes, speedStr)
                                }
                            }
                        }
                    }
                }
                if (window.isComplete) return
                throw IOException("Segmento ${window.index} incompleto (${window.nextOffset - 1}/${window.end})")
            } catch (ce: CancellationException) {
                throw ce
            } catch (ioe: IOException) {
                lastError = ioe
                synchronized(metaLock) {
                    saveWindowsMeta(metaFile, totalBytes, windows)
                }
                if (attempt < MAX_TRANSFER_RETRIES) {
                    delay(1_000L * attempt)
                }
            }
        }
        throw lastError ?: IOException("Error de lectura en segmento ${window.index}")
    }

    private suspend fun downloadSequentialWithResume(
        url: String,
        headers: Map<String, String>,
        partFile: File,
        metaFile: File,
        destFile: File,
        knownTotalBytes: Long,
        supportsRange: Boolean,
        onProgress: suspend (Long, Long, String) -> Unit
    ) {
        metaFile.delete()
        var lastError: IOException? = null
        for (attempt in 1..MAX_TRANSFER_RETRIES) {
            currentCoroutineContext().ensureActive()
            try {
                val existingBytes = if (supportsRange && partFile.exists()) partFile.length() else 0L
                val reqBuilder = buildBaseRequest(url, headers)
                if (existingBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IOException("Error HTTP ${resp.code} al descargar stream")
                    }
                    if (resp.code == 206 && existingBytes <= 0L) {
                        throw IOException("Respuesta HTTP 206 inesperada sin una descarga parcial previa")
                    }

                    val append = resp.code == 206 && existingBytes > 0L
                    val body = resp.body ?: throw IOException("Respuesta vacía al descargar stream")
                    val contentLength = body.contentLength()
                    val contentRange = if (append) {
                        parseContentRange(resp.header("Content-Range"))
                            ?: throw IOException("Content-Range ausente o inválido al reanudar")
                    } else {
                        null
                    }
                    if (contentRange != null && contentRange.start != existingBytes) {
                        throw IOException(
                            "Content-Range comienza en ${contentRange.start}; se esperaba $existingBytes"
                        )
                    }
                    if (contentRange != null && knownTotalBytes > 0L &&
                        contentRange.total != knownTotalBytes
                    ) {
                        throw IOException(
                            "Content-Range declara ${contentRange.total} bytes; se esperaban $knownTotalBytes"
                        )
                    }
                    if (contentRange != null && contentLength >= 0L &&
                        contentLength != contentRange.end - contentRange.start + 1L
                    ) {
                        throw IOException("Content-Length no coincide con Content-Range al reanudar")
                    }

                    val total = when {
                        knownTotalBytes > 0L -> knownTotalBytes
                        contentRange != null -> contentRange.total
                        contentLength > 0L -> contentLength
                        else -> -1L
                    }

                    var downloaded = if (append) existingBytes else 0L
                    var responseBytes = 0L
                    var lastReported = downloaded
                    var lastTime = System.currentTimeMillis()

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { output ->
                            val buffer = ByteArray(128 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                if (total > 0L && downloaded + read > total) {
                                    throw IOException("El servidor envió más bytes que el tamaño total esperado")
                                }
                                output.write(buffer, 0, read)
                                downloaded += read
                                responseBytes += read
                                val now = System.currentTimeMillis()
                                if (now - lastTime >= 200L || (total > 0 && downloaded >= total)) {
                                    val deltaBytes = downloaded - lastReported
                                    val deltaSec = ((now - lastTime).coerceAtLeast(1L)) / 1000.0
                                    val speedBps = (deltaBytes / deltaSec).toLong()
                                    lastTime = now
                                    lastReported = downloaded
                                    onProgress(downloaded, total.coerceAtLeast(downloaded), "${formatSpeed(speedBps)} • 1 hilo")
                                }
                            }
                        }
                    }

                    if (responseBytes == 0L) {
                        throw IOException("El servidor no entregó datos para la descarga")
                    }
                    if (contentRange != null &&
                        responseBytes != contentRange.end - contentRange.start + 1L
                    ) {
                        throw IOException("El cuerpo recibido no coincide con el rango declarado")
                    }
                    if (total > 0L && downloaded != total) {
                        throw IOException("Descarga incompleta: se recibieron $downloaded de $total bytes")
                    }
                }

                promotePartFile(partFile, destFile)
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (ioe: IOException) {
                lastError = ioe
                if (attempt < MAX_TRANSFER_RETRIES) {
                    delay(1_000L * attempt)
                }
            }
        }
        throw lastError ?: IOException("Error de red al descargar ${destFile.name}")
    }

    private fun loadOrInitWindows(
        partFile: File,
        metaFile: File,
        totalBytes: Long,
        threads: Int
    ): MutableList<ByteChunkWindow> {
        if (partFile.exists() && metaFile.exists()) {
            val loaded = runCatching {
                val root = JSONObject(metaFile.readText())
                if (root.optLong("totalBytes") != totalBytes) return@runCatching null
                val arr = root.getJSONArray("windows")
                MutableList(arr.length()) { idx ->
                    val o = arr.getJSONObject(idx)
                    ByteChunkWindow(
                        index = o.getInt("index"),
                        start = o.getLong("start"),
                        end = o.getLong("end"),
                        downloaded = o.getLong("downloaded")
                    )
                }.takeIf { list ->
                    isValidByteWindows(list, totalBytes) &&
                        (list.size == threads || list.sumOf { it.downloaded } > 0L)
                }
            }.getOrNull()
            if (loaded != null) return loaded
        }
        return computeByteWindows(totalBytes, threads).toMutableList().also {
            saveWindowsMeta(metaFile, totalBytes, it)
        }
    }

    private fun saveWindowsMeta(metaFile: File, totalBytes: Long, windows: List<ByteChunkWindow>) {
        val arr = JSONArray()
        windows.forEach { w ->
            arr.put(
                JSONObject().apply {
                    put("index", w.index)
                    put("start", w.start)
                    put("end", w.end)
                    put("downloaded", w.downloaded)
                }
            )
        }
        val root = JSONObject().apply {
            put("totalBytes", totalBytes)
            put("windows", arr)
        }
        writeMetadataAtomically(metaFile, root.toString())
    }

    private data class ProbeResult(
        val totalBytes: Long,
        val supportsRange: Boolean
    )

    private fun probeServerCapabilities(url: String, headers: Map<String, String>): ProbeResult {
        var headContentLength = -1L
        val headReq = buildBaseRequest(url, headers).head().build()
        val headResp = runCatching { client.newCall(headReq).execute() }.getOrNull()
        if (headResp != null) {
            headResp.use { resp ->
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    if (len > 0L) headContentLength = len
                    val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                    if (len > 0L && acceptRanges) {
                        return ProbeResult(len, true)
                    }
                }
            }
        }
        // Fallback probe with Range: bytes=0-0
        val rangeReq = buildBaseRequest(url, headers)
            .get()
            .header("Range", "bytes=0-0")
            .build()
        return runCatching {
            client.newCall(rangeReq).execute().use { resp ->
                val contentRange = resp.header("Content-Range")
                val totalFromRange = contentRange?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                if (resp.code == 206) {
                    val resolvedTotal = totalFromRange.takeIf { it > 0L } ?: headContentLength
                    ProbeResult(resolvedTotal, resolvedTotal > 0L)
                } else {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: headContentLength
                    ProbeResult(len, resp.header("Accept-Ranges")?.equals("bytes", true) == true)
                }
            }
        }.getOrDefault(ProbeResult(headContentLength, false))
    }

    private fun buildBaseRequest(url: String, headers: Map<String, String>): Request.Builder {
        val builder = Request.Builder().url(url)
        var hasUa = false
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
                builder.header(k, v)
            }
        }
        if (!hasUa) {
            builder.header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
        }
        return builder
    }

    private fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "Turbo..."
        val mbps = bytesPerSec / (1024.0 * 1024.0)
        return if (mbps >= 1.0) {
            String.format(Locale.US, "%.1f MB/s", mbps)
        } else {
            val kbps = (bytesPerSec / 1024.0).coerceAtLeast(1.0)
            String.format(Locale.US, "%.0f KB/s", kbps)
        }
    }

    companion object {
        private const val MIN_MULTITHREAD_BYTES = 512L * 1024L
        private const val MAX_TRANSFER_RETRIES = 3
        private val CONTENT_RANGE_PATTERN = Regex("""^bytes\s+(\d+)-(\d+)/(\d+)$""", RegexOption.IGNORE_CASE)

        internal data class ParsedContentRange(val start: Long, val end: Long, val total: Long)

        internal fun parseContentRange(value: String?): ParsedContentRange? {
            val match = value?.trim()?.let(CONTENT_RANGE_PATTERN::matchEntire) ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val end = match.groupValues[2].toLongOrNull() ?: return null
            val total = match.groupValues[3].toLongOrNull() ?: return null
            if (start < 0L || end < start || total <= end) return null
            return ParsedContentRange(start, end, total)
        }

        internal fun writeMetadataAtomically(metaFile: File, contents: String) {
            val parent = metaFile.parentFile
                ?: throw IOException("La ruta de metadatos no tiene directorio padre")
            if (!parent.exists() && !parent.mkdirs()) {
                throw IOException("No se pudo crear el directorio de metadatos")
            }
            if (!parent.isDirectory) {
                throw IOException("El directorio de metadatos no es válido")
            }

            val tempFile = File("${metaFile.absolutePath}.tmp")
            val backupFile = File("${metaFile.absolutePath}.backup")

            // Recover a previous interrupted replacement before writing new metadata.
            if (backupFile.exists()) {
                if (!metaFile.exists()) {
                    if (!backupFile.renameTo(metaFile)) {
                        throw IOException("No se pudieron recuperar los metadatos anteriores")
                    }
                } else if (!backupFile.delete()) {
                    throw IOException("No se pudo limpiar el respaldo de metadatos anterior")
                }
            }

            if (tempFile.exists() && tempFile.isFile && !tempFile.delete()) {
                throw IOException("No se pudo limpiar el temporal de metadatos")
            }

            try {
                FileOutputStream(tempFile).use { output ->
                    output.write(contents.toByteArray(Charsets.UTF_8))
                    output.flush()
                    output.fd.sync()
                }
            } catch (failure: Exception) {
                if (tempFile.exists() && tempFile.isFile) tempFile.delete()
                if (failure is IOException) throw failure
                throw IOException("No se pudieron escribir los metadatos temporales", failure)
            }

            val movedPrevious = metaFile.exists()
            if (movedPrevious && !metaFile.renameTo(backupFile)) {
                tempFile.delete()
                throw IOException("No se pudo respaldar el archivo de metadatos existente")
            }

            try {
                if (!tempFile.renameTo(metaFile)) {
                    throw IOException("No se pudieron finalizar los metadatos")
                }
            } catch (failure: Exception) {
                if (movedPrevious && backupFile.exists() && !metaFile.exists()) {
                    if (!backupFile.renameTo(metaFile)) {
                        failure.addSuppressed(IOException("No se pudieron restaurar los metadatos anteriores"))
                    }
                }
                tempFile.delete()
                throw failure
            }

            // If cleanup fails, the valid new metadata is already committed; next save recovers it.
            if (backupFile.exists()) backupFile.delete()
        }

        internal fun promotePartFile(partFile: File, destFile: File) {
            promotePartFileInternal(partFile, destFile)
        }

        private fun promotePartFileInternal(partFile: File, destFile: File) {
        val backupFile = File("${destFile.absolutePath}.backup")

        // Recover a previous interrupted promotion before starting another one.
        if (backupFile.exists()) {
            if (!destFile.exists()) {
                if (!backupFile.renameTo(destFile)) {
                    throw IOException("No se pudo recuperar el archivo anterior ${destFile.name}")
                }
            } else if (!backupFile.delete()) {
                throw IOException("No se pudo limpiar la copia de respaldo de ${destFile.name}")
            }
        }

        val movedOldDestination = destFile.exists()
        if (movedOldDestination && !destFile.renameTo(backupFile)) {
            throw IOException("No se pudo respaldar el archivo existente ${destFile.name}")
        }

        try {
            if (!partFile.renameTo(destFile)) {
                throw IOException("No se pudo finalizar el archivo ${destFile.name}")
            }
        } catch (failure: Exception) {
            if (movedOldDestination && backupFile.exists() && !destFile.exists()) {
                if (!backupFile.renameTo(destFile)) {
                    failure.addSuppressed(
                        IOException("No se pudo restaurar el archivo anterior ${destFile.name}")
                    )
                }
            }
            throw failure
        }

        // The new destination is complete; a leftover backup is recoverable/cleanable later.
        if (backupFile.exists()) backupFile.delete()
    }

        internal fun isValidByteWindows(windows: List<ByteChunkWindow>, totalBytes: Long): Boolean {
            if (totalBytes <= 0L || windows.isEmpty()) return false
            var expectedStart = 0L
            windows.forEachIndexed { index, window ->
                if (window.index != index || window.start != expectedStart) return false
                if (window.end < window.start || window.end >= totalBytes) return false
                if (window.downloaded < 0L || window.downloaded > window.length) return false
                expectedStart = window.end + 1L
            }
            return expectedStart == totalBytes
        }

        fun computeByteWindows(totalBytes: Long, threadCount: Int): List<ByteChunkWindow> {
            if (totalBytes <= 0L) return emptyList()
            val safeThreads = threadCount.coerceIn(1, 8)
            val chunkSize = (totalBytes / safeThreads).coerceAtLeast(1L)
            val windows = mutableListOf<ByteChunkWindow>()
            var start = 0L
            for (i in 0 until safeThreads) {
                val end = if (i == safeThreads - 1) totalBytes - 1L else minOf(totalBytes - 1L, start + chunkSize - 1L)
                if (start <= end) {
                    windows.add(ByteChunkWindow(index = i, start = start, end = end, downloaded = 0L))
                }
                start = end + 1L
                if (start >= totalBytes) break
            }
            return windows
        }
    }
}
