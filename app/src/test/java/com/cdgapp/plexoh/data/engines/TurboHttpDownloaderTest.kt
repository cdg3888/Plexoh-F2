package com.cdgapp.plexoh.data.engines

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
