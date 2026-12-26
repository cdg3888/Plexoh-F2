package com.cdgapp.plexoh.ui.screens.browser

/**
 * True for WebView's internal empty-page placeholder, which must not be treated
 * as a user navigation or surfaced as the browser's active URL.
 */
internal fun isBrowserPlaceholderUrl(url: String?): Boolean =
    url.isNullOrBlank() || url.equals("about:blank", ignoreCase = true)
