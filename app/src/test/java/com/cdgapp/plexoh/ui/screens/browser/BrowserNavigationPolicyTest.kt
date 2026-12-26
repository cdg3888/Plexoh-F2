package com.cdgapp.plexoh.ui.screens.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserNavigationPolicyTest {

    @Test
    fun blankPlaceholderIsNotTreatedAsUserNavigation() {
        assertTrue(isBrowserPlaceholderUrl("about:blank"))
        assertTrue(isBrowserPlaceholderUrl("ABOUT:BLANK"))
        assertTrue(isBrowserPlaceholderUrl(""))
        assertTrue(isBrowserPlaceholderUrl(null))
    }

    @Test
    fun realPagesAreNotTreatedAsPlaceholders() {
        assertFalse(isBrowserPlaceholderUrl("https://example.com"))
        assertFalse(isBrowserPlaceholderUrl("http://example.com/path"))
    }
}
