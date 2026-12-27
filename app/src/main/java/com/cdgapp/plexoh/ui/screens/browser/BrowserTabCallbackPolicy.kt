package com.cdgapp.plexoh.ui.screens.browser

/**
 * Prevents late callbacks from a retained WebView from mutating the newly selected tab.
 */
internal object BrowserTabCallbackPolicy {
    fun isCurrentTab(callbackTabId: String, activeTabId: String): Boolean =
        callbackTabId.isNotBlank() && callbackTabId == activeTabId
}
