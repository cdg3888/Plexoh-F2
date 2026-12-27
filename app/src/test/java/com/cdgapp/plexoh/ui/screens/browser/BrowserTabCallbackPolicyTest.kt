package com.cdgapp.plexoh.ui.screens.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserTabCallbackPolicyTest {
    @Test
    fun acceptsCallbacksOnlyForTheCurrentlySelectedTab() {
        assertTrue(BrowserTabCallbackPolicy.isCurrentTab("tab-a", "tab-a"))
        assertFalse(BrowserTabCallbackPolicy.isCurrentTab("tab-a", "tab-b"))
    }

    @Test
    fun rejectsMissingTabIdentity() {
        assertFalse(BrowserTabCallbackPolicy.isCurrentTab("", "tab-a"))
        assertFalse(BrowserTabCallbackPolicy.isCurrentTab("tab-a", ""))
    }
}
