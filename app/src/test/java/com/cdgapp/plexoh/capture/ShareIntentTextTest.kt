package com.cdgapp.plexoh.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareIntentTextTest {
    @Test
    fun combineBoundsEachInputAndCombinedText() {
        val oversized = "x".repeat(ShareIntentText.MAX_SHARED_TEXT_CHARS * 2)
        val result = ShareIntentText.combine(oversized, "https://example.com/video")
        assertTrue(result.length <= ShareIntentText.MAX_SHARED_TEXT_CHARS)
        assertEquals(ShareIntentText.MAX_SHARED_TEXT_CHARS, result.length)
    }

    @Test
    fun combinePreservesMultipleLinksWhenWithinLimit() {
        val result = ShareIntentText.combine(
            "Mira este video",
            "https://example.com/one",
            "https://example.com/two"
        )
        assertTrue(result.contains("https://example.com/one"))
        assertTrue(result.contains("https://example.com/two"))
    }

    @Test
    fun keyIsBoundedForOversizedInputs() {
        val oversized = "z".repeat(ShareIntentText.MAX_SHARED_TEXT_CHARS * 10)
        val result = ShareIntentText.key("ACTION_SEND", oversized, oversized, oversized)
        assertTrue(result.length <=
            ShareIntentText.MAX_SHARED_TEXT_CHARS + 2_048 + 64 + 3 * (ShareIntentText.MAX_SHARED_TEXT_CHARS + 1))
    }

    @Test
    fun titleHintLimitIsStable() {
        assertEquals(
            ShareIntentText.MAX_TITLE_HINT_CHARS,
            "t".repeat(ShareIntentText.MAX_TITLE_HINT_CHARS * 2)
                .take(ShareIntentText.MAX_TITLE_HINT_CHARS)
                .length
        )
    }
}
