package com.cdgapp.plexoh.ui.screens.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebViewRequestContextPolicyTest {

    @Test
    fun prefersRequestRefererOverTrackedPageState() {
        assertEquals(
            "https://frame.example/path",
            resolveRequestPageUrl(
                refererUrl = "https://frame.example/path",
                trackedPageUrl = "https://new-page.example/",
                fallbackPageUrl = "https://old-page.example/"
            )
        )
    }

    @Test
    fun fallsBackToTrackedPageStateWhenRefererIsMissingOrInvalid() {
        assertEquals(
            "https://current.example/",
            resolveRequestPageUrl(
                refererUrl = "null",
                trackedPageUrl = "https://current.example/",
                fallbackPageUrl = "https://stale.example/"
            )
        )
    }

    @Test
    fun rejectsNonWebAndBlankContexts() {
        assertNull(resolveRequestPageUrl("file:///private/page", "about:blank", null))
    }
}
