package com.cdgapp.plexoh.ui.screens.browser

import org.junit.Assert.assertNull
import org.junit.Test

class BrowserPageStateTest {

    @Test
    fun clearingCurrentPageRemovesStalePageIdentity() {
        val state = WebPageState()
        state.currentUrl = "https://example.com/watch"
        state.currentHost = "example.com"
        state.currentTitle = "Previous page"
        state.currentThumbnailUrl = "https://example.com/thumb.jpg"
        state.markSegmentDirOnce("https://example.com/media/segment.ts")

        state.clearCurrentPage()

        assertNull(state.currentUrl)
        assertNull(state.currentHost)
        assertNull(state.currentTitle)
        assertNull(state.currentThumbnailUrl)
        org.junit.Assert.assertTrue(
            "Segment directory cache should be cleared",
            state.markSegmentDirOnce("https://example.com/media/segment.ts")
        )
    }
}
