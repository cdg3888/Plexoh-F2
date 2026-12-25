package com.cdgapp.plexoh.data.engines

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TurboHttpDownloaderTest {

    @Test
    fun parsesValidContentRange() {
        val range = TurboHttpDownloader.parseContentRange("bytes 100-199/1000")

        assertEquals(100L, range?.start)
        assertEquals(199L, range?.end)
        assertEquals(1000L, range?.total)
    }

    @Test
    fun parsesContentRangeCaseInsensitivelyAndWithWhitespace() {
        val range = TurboHttpDownloader.parseContentRange(" BYTES 0-0/524288 ")

        assertEquals(0L, range?.start)
        assertEquals(0L, range?.end)
        assertEquals(524288L, range?.total)
    }

    @Test
    fun rejectsMissingMalformedAndImpossibleContentRanges() {
        assertNull(TurboHttpDownloader.parseContentRange(null))
        assertNull(TurboHttpDownloader.parseContentRange("bytes */1000"))
        assertNull(TurboHttpDownloader.parseContentRange("bytes 100-99/1000"))
        assertNull(TurboHttpDownloader.parseContentRange("bytes 0-1000/1000"))
        assertNull(TurboHttpDownloader.parseContentRange("bytes x-y/z"))
    }

    @Test
    fun byteWindowsCoverWholeFileWithoutGapsOrOverlap() {
        val totalBytes = 1_000_003L
        val windows = TurboHttpDownloader.computeByteWindows(totalBytes, 6)

        assertEquals(6, windows.size)
        assertEquals(0L, windows.first().start)
        assertEquals(totalBytes - 1L, windows.last().end)
        assertEquals(totalBytes, windows.sumOf { it.length })

        windows.zipWithNext().forEach { (current, next) ->
            assertEquals(current.end + 1L, next.start)
        }
        assertTrue(windows.all { it.downloaded == 0L && it.length > 0L })
    }

    @Test
    fun rejectsResumptionWindowsWithGapsOverlapsOrInvalidProgress() {
        val valid = TurboHttpDownloader.computeByteWindows(100L, 4)
        assertTrue(TurboHttpDownloader.isValidByteWindows(valid, 100L))

        val gap = valid.toMutableList().apply { this[1] = this[1].copy(start = this[1].start + 1L) }
        assertTrue(!TurboHttpDownloader.isValidByteWindows(gap, 100L))

        val overlap = valid.toMutableList().apply { this[1] = this[1].copy(start = this[1].start - 1L) }
        assertTrue(!TurboHttpDownloader.isValidByteWindows(overlap, 100L))

        val impossibleProgress = valid.toMutableList().apply { this[0].downloaded = this[0].length + 1L }
        assertTrue(!TurboHttpDownloader.isValidByteWindows(impossibleProgress, 100L))
        assertTrue(!TurboHttpDownloader.isValidByteWindows(valid, 101L))
    }

    @Test
    fun byteWindowsSupportFilesLargerThanIntMaxWithoutLosingCoverage() {
        val totalBytes = 5L * 1024L * 1024L * 1024L
        val windows = TurboHttpDownloader.computeByteWindows(totalBytes, 4)

        assertEquals(4, windows.size)
        assertEquals(totalBytes, windows.sumOf { it.length })
        assertEquals(0L, windows.first().start)
        assertEquals(totalBytes - 1L, windows.last().end)
        assertTrue(windows.all { it.length > 0L })
    }

    @Test
    fun byteWindowsClampThreadCountAndHandleSmallFiles() {
        assertTrue(TurboHttpDownloader.computeByteWindows(0L, 4).isEmpty())
        assertTrue(TurboHttpDownloader.computeByteWindows(-1L, 4).isEmpty())

        val tiny = TurboHttpDownloader.computeByteWindows(3L, 8)
        assertEquals(3, tiny.size)
        assertEquals(listOf(0L, 1L, 2L), tiny.map { it.start })
        assertEquals(listOf(0L, 1L, 2L), tiny.map { it.end })

        val oneThread = TurboHttpDownloader.computeByteWindows(10L, 0)
        assertEquals(1, oneThread.size)
        assertEquals(10L, oneThread.single().length)
    }

    @org.junit.Rule
    @JvmField
    val temporaryFolder = org.junit.rules.TemporaryFolder()

    @Test
    fun downloadsRangedSegmentsAndProducesExactFile() = kotlinx.coroutines.runBlocking {
        val bytes = ByteArray(600 * 1024) { (it % 251).toByte() }
        withRangeServer(bytes, ignoreRange = false) { server, observedRequests ->
            val destination = temporaryFolder.newFile("ranged.bin")
            destination.delete()
            TurboHttpDownloader().downloadFile(server.url("/media").toString(), destination, threads = 6) { _, _, _ -> }
            assertTrue(destination.exists())
            assertEquals(bytes.size.toLong(), destination.length())
            assertTrue(destination.readBytes().contentEquals(bytes))
            assertTrue(
                "Expected at least six byte-range segment requests; observed: $observedRequests",
                observedRequests.count { it.second != null } >= 6
            )
        }
    }

    @Test
    fun rangedDownloadHonorsSingleThreadSetting() = kotlinx.coroutines.runBlocking {
        val bytes = ByteArray(600 * 1024) { (it % 239).toByte() }
        withRangeServer(bytes, ignoreRange = false) { server, observedRequests ->
            val destination = temporaryFolder.newFile("single-thread.bin")
            destination.delete()
            TurboHttpDownloader().downloadFile(
                server.url("/media").toString(),
                destination,
                threads = 1
            ) { _, _, _ -> }
            assertTrue(destination.exists())
            assertTrue(destination.readBytes().contentEquals(bytes))
            val actualRanges = observedRequests.count { (_, range) ->
                range?.startsWith("bytes=") == true && range != "bytes=0-0"
            }
            assertEquals("One worker should issue one data range", 1, actualRanges)
        }
    }

    @Test
    fun fallsBackToSequentialWhenServerIgnoresRangeRequests() = kotlinx.coroutines.runBlocking {
        val bytes = ByteArray(600 * 1024) { ((it * 7) % 253).toByte() }
        withRangeServer(bytes, ignoreRange = true) { server, observedRequests ->
            val destination = temporaryFolder.newFile("fallback.bin")
            destination.delete()
            TurboHttpDownloader().downloadFile(server.url("/media").toString(), destination, threads = 6) { _, _, _ -> }
            assertTrue(destination.exists())
            assertEquals(bytes.size.toLong(), destination.length())
            assertTrue(destination.readBytes().contentEquals(bytes))
            assertTrue(
                "Expected the bytes=0-0 capability probe; observed: $observedRequests",
                observedRequests.any { it.second == "bytes=0-0" }
            )
            assertTrue(
                "Expected a sequential GET after the server ignored Range; observed: $observedRequests",
                observedRequests.any { it.first == "GET" && it.second == null }
            )
        }
    }

    @Test
    fun rejectsMismatchedContentRangeWhenResumingSequentialDownload() =
        kotlinx.coroutines.runBlocking {
        val bytes = ByteArray(128) { it.toByte() }
        val server = okhttp3.mockwebserver.MockWebServer()
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(
                request: okhttp3.mockwebserver.RecordedRequest
            ): okhttp3.mockwebserver.MockResponse {
                if (request.method == "HEAD") {
                    return okhttp3.mockwebserver.MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Length", bytes.size)
                        .setHeader("Accept-Ranges", "bytes")
                }
                return okhttp3.mockwebserver.MockResponse()
                    .setResponseCode(206)
                    .setHeader("Content-Range", "bytes 0-${bytes.lastIndex}/${bytes.size}")
                    .setBody(okio.Buffer().write(bytes))
            }
        }
        server.start()
        try {
            val destination = temporaryFolder.newFile("invalid-resume.bin")
            destination.delete()
            val partial = java.io.File("${destination.absolutePath}.part")
            partial.writeBytes(bytes.copyOfRange(0, 10))

            var failed = false
            try {
                TurboHttpDownloader().downloadFile(
                    server.url("/media").toString(),
                    destination,
                    threads = 1
                ) { _, _, _ -> }
            } catch (_: java.io.IOException) {
                failed = true
            }

            assertTrue("A mismatched Content-Range must not be accepted", failed)
            assertTrue("An invalid partial download must not be promoted to the destination", !destination.exists())
            assertEquals(10L, partial.length())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun rejectsEmptyUnknownLengthResponseInsteadOfPromotingEmptyFile() =
        kotlinx.coroutines.runBlocking {
        val server = okhttp3.mockwebserver.MockWebServer()
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(
                request: okhttp3.mockwebserver.RecordedRequest
            ): okhttp3.mockwebserver.MockResponse {
                if (request.method == "HEAD") {
                    return okhttp3.mockwebserver.MockResponse().setResponseCode(405)
                }
                // No Content-Length: the client cannot infer the expected size.
                return okhttp3.mockwebserver.MockResponse()
                    .setResponseCode(200)
                    .setChunkedBody(okio.Buffer(), 1)
            }
        }
        server.start()
        try {
            val destination = temporaryFolder.newFile("empty-unknown-length.bin")
            destination.delete()
            var failed = false
            try {
                TurboHttpDownloader().downloadFile(
                    server.url("/empty").toString(),
                    destination,
                    threads = 1
                ) { _, _, _ -> }
            } catch (_: java.io.IOException) {
                failed = true
            }
            assertTrue("An empty response with unknown length must fail", failed)
            assertTrue("An empty partial file must not be promoted", !destination.exists())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun metadataReplacementKeepsOnlyCompleteNewContents() {
        val metadata = temporaryFolder.newFile("windows.json")
        metadata.writeText("""{"totalBytes":10,"windows":[]}""")

        TurboHttpDownloader.writeMetadataAtomically(
            metadata,
            """{"totalBytes":20,"windows":[{"index":0,"start":0,"end":19,"downloaded":0}]}"""
        )

        assertEquals(
            """{"totalBytes":20,"windows":[{"index":0,"start":0,"end":19,"downloaded":0}]}""",
            metadata.readText()
        )
        assertTrue(!java.io.File("${metadata.absolutePath}.tmp").exists())
        assertTrue(!java.io.File("${metadata.absolutePath}.backup").exists())
    }

    @Test
    fun failedMetadataWritePreservesPreviousContents() {
        val metadata = temporaryFolder.newFile("windows-preserved.json")
        val previousContents = """{"totalBytes":10,"windows":[]}"""
        metadata.writeText(previousContents)
        // A directory at the temporary-file path forces the write to fail before promotion.
        val tempPath = java.io.File("${metadata.absolutePath}.tmp")
        assertTrue(tempPath.mkdir())

        var failed = false
        try {
            TurboHttpDownloader.writeMetadataAtomically(metadata, """{"totalBytes":20,"windows":[]}""")
        } catch (_: java.io.IOException) {
            failed = true
        }

        assertTrue("A failed metadata write must be reported", failed)
        assertEquals(previousContents, metadata.readText())
        assertTrue(metadata.exists())
    }

    @Test
    fun failedPromotionPreservesExistingDestination() {
        val destination = temporaryFolder.newFile("existing.bin")
        val original = "original-content".toByteArray()
        destination.writeBytes(original)
        val missingPart = java.io.File("${destination.absolutePath}.part")

        var failed = false
        try {
            TurboHttpDownloader.promotePartFile(missingPart, destination)
        } catch (_: java.io.IOException) {
            failed = true
        }

        assertTrue("Promotion without a part file must fail", failed)
        assertTrue("The previous destination must be preserved", destination.exists())
        assertTrue(destination.readBytes().contentEquals(original))
        assertTrue("Backup must be restored after failed promotion", !java.io.File("${destination.absolutePath}.backup").exists())
    }

    @Test
    fun promotionRecoversBackupLeftByInterruptedPreviousAttempt() {
        val destination = temporaryFolder.newFile("recover.bin")
        destination.delete()
        val backup = java.io.File("${destination.absolutePath}.backup")
        val previous = "previous-valid-file".toByteArray()
        backup.writeBytes(previous)
        val part = java.io.File("${destination.absolutePath}.part")
        val replacement = "replacement-file".toByteArray()
        part.writeBytes(replacement)

        TurboHttpDownloader.promotePartFile(part, destination)

        assertTrue(destination.readBytes().contentEquals(replacement))
        assertTrue(!part.exists())
        assertTrue(!backup.exists())
    }

    private suspend fun withRangeServer(
        bytes: ByteArray,
        ignoreRange: Boolean,
        block: suspend (
            okhttp3.mockwebserver.MockWebServer,
            List<Pair<String?, String?>>
        ) -> Unit
    ) {
        val server = okhttp3.mockwebserver.MockWebServer()
        val observedRequests = java.util.concurrent.CopyOnWriteArrayList<Pair<String?, String?>>()
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(
                request: okhttp3.mockwebserver.RecordedRequest
            ): okhttp3.mockwebserver.MockResponse {
                observedRequests += request.method to request.getHeader("Range")
                if (request.method == "HEAD") {
                    // Replace MockWebServer's default Content-Length: 0; do not emit duplicate lengths.
                    val response = okhttp3.mockwebserver.MockResponse().setResponseCode(200)
                        .setHeader("Content-Length", bytes.size)
                    if (!ignoreRange) response.setHeader("Accept-Ranges", "bytes")
                    return response
                }
                val rangeHeader = request.getHeader("Range")
                if (rangeHeader != null && !ignoreRange) {
                    val match = Regex("""bytes=(\d+)-(\d+)""").matchEntire(rangeHeader)
                        ?: return okhttp3.mockwebserver.MockResponse().setResponseCode(400)
                    val start = match.groupValues[1].toInt()
                    val end = match.groupValues[2].toInt().coerceAtMost(bytes.lastIndex)
                    if (start > end || start !in bytes.indices) {
                        return okhttp3.mockwebserver.MockResponse().setResponseCode(416)
                    }
                    return okhttp3.mockwebserver.MockResponse().setResponseCode(206)
                        .addHeader("Content-Range", "bytes $start-$end/" + bytes.size)
                        .setBody(okio.Buffer().write(bytes, start, end - start + 1))
                }
                return okhttp3.mockwebserver.MockResponse().setResponseCode(200)
                    .setBody(okio.Buffer().write(bytes))
            }
        }
        server.start()
        try {
            block(server, observedRequests)
        } finally {
            server.shutdown()
        }
    }
}
