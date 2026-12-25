package com.cdgapp.plexoh.data.engines.newpipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsPaginationPolicyTest {

    @Test
    fun initialYtDlpOffsetCountsOnlyItemsFromYtDlpFallback() {
        assertEquals(4, ShortsPaginationPolicy.initialYtDlpOffset(fallbackWasYtDlp = true, fallbackItemCount = 4))
        assertEquals(0, ShortsPaginationPolicy.initialYtDlpOffset(fallbackWasYtDlp = false, fallbackItemCount = 12))
        assertEquals(0, ShortsPaginationPolicy.initialYtDlpOffset(fallbackWasYtDlp = true, fallbackItemCount = -3))
    }

    @Test
    fun pagesUseOffsetsWithoutRepeatingOrSkippingItems() {
        val items = (1..40).map { short("video$it".padEnd(11, 'x')) }

        val first = ShortsPaginationPolicy.page(items, offset = 0)
        val second = ShortsPaginationPolicy.page(items, offset = 15)
        val third = ShortsPaginationPolicy.page(items, offset = 30)

        assertEquals(15, first.size)
        assertEquals(15, second.size)
        assertEquals(10, third.size)
        assertEquals(items, first + second + third)
        assertTrue(first.map { it.sourceUrl }.intersect(second.map { it.sourceUrl }.toSet()).isEmpty())
        assertTrue(second.map { it.sourceUrl }.intersect(third.map { it.sourceUrl }.toSet()).isEmpty())
    }

    @Test
    fun pageClampsNegativeOffsetAndPageSize() {
        val items = (1..3).map { short("video$it".padEnd(11, 'x')) }

        assertEquals(items, ShortsPaginationPolicy.page(items, offset = -5, pageSize = 3))
        assertTrue(ShortsPaginationPolicy.page(items, offset = 0, pageSize = -1).isEmpty())
        assertTrue(ShortsPaginationPolicy.page(items, offset = 99).isEmpty())
    }

    @Test
    fun nextOffsetExistsOnlyWhenAnotherPageCanBeRequested() {
        assertEquals(30, ShortsPaginationPolicy.nextOffset(30, 30, 300))
        assertNull(ShortsPaginationPolicy.nextOffset(29, 30, 300))
        assertNull(ShortsPaginationPolicy.nextOffset(300, 300, 300))
        assertNull(ShortsPaginationPolicy.nextOffset(0, 0, 300))
    }

    @Test
    fun deduplicatesEquivalentYouTubeUrlsAcrossProvidersAndKeepsFirstOccurrence() {
        val web = short("abcdefghijk", "https://www.youtube.com/shorts/abcdefghijk")
        val innerTube = short("abcdefghijk", "https://www.youtube.com/watch?v=abcdefghijk")
        val ytdlp = short("abcdefghijk", "https://youtu.be/abcdefghijk?t=5")
        val other = short("lmnopqrstuv", "https://www.youtube.com/shorts/lmnopqrstuv")

        val result = ShortsPaginationPolicy.uniqueByVideo(listOf(web, innerTube, ytdlp, other))

        assertEquals(listOf(web, other), result)
    }

    @Test
    fun deduplicatesEquivalentUrlsAcrossPageBoundaryAndKeepsExistingOccurrence() {
        val existing = short("abcdefghijk", "https://www.youtube.com/shorts/abcdefghijk")
        val nextPageDuplicate = short("abcdefghijk", "https://www.youtube.com/watch?v=abcdefghijk")
        val nextPageUnique = short("lmnopqrstuv", "https://www.youtube.com/shorts/lmnopqrstuv")

        assertEquals(
            listOf(existing, nextPageUnique),
            ShortsPaginationPolicy.uniqueByVideo(listOf(existing, nextPageDuplicate, nextPageUnique))
        )
    }

    @Test
    fun mergesPrimaryAndFallbackProvidersByVideoIdKeepingPrimaryOccurrence() {
        val primary = short("abcdefghijk", "https://www.youtube.com/watch?v=abcdefghijk")
        val duplicateFallback = short("abcdefghijk", "https://youtu.be/abcdefghijk?t=25")
        val uniqueFallback = short("lmnopqrstuv", "https://www.youtube.com/shorts/lmnopqrstuv")

        val merged = ShortsPaginationPolicy.mergeProviderResults(
            primary = listOf(primary),
            fallback = listOf(duplicateFallback, uniqueFallback)
        )

        assertEquals(listOf(primary, uniqueFallback), merged)
    }

    @Test
    fun deduplicatesNonYouTubeUrlsIgnoringQueryAndFragment() {
        val first = short("first", "https://media.example/video.mp4?token=one#part")
        val duplicate = short("duplicate", "https://MEDIA.EXAMPLE/video.mp4?token=two")
        val second = short("second", "https://media.example/other.mp4")

        assertEquals(
            listOf(first, second),
            ShortsPaginationPolicy.uniqueByVideo(listOf(first, duplicate, second))
        )
    }

    private fun short(id: String, url: String = "https://www.youtube.com/shorts/$id") =
        ShortVideoItem(
            sourceUrl = url,
            title = id,
            author = "Test",
            thumbnailUrl = null,
            durationSeconds = 20,
            isShort = true
        )
}
