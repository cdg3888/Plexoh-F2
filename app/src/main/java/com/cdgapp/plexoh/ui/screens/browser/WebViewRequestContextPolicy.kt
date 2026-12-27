package com.cdgapp.plexoh.ui.screens.browser

import android.net.Uri

/**
 * Resolves the document context for a WebView resource request.
 * Referer is request-scoped; Origin is intentionally excluded because it may be "null"
 * or omit the document path. Fall back to the owning WebView before mutable page state.
 */
internal fun resolveRequestPageUrl(
    refererUrl: String?,
    webViewUrl: String?,
    fallbackPageUrl: String?
): String? {
    return sequenceOf(refererUrl, webViewUrl, fallbackPageUrl)
        .mapNotNull { candidate ->
            candidate?.takeIf { value ->
                value.isNotBlank() && value != "about:blank" &&
                    Uri.parse(value).scheme?.lowercase() in setOf("http", "https") &&
                    !Uri.parse(value).host.isNullOrBlank()
            }
        }
        .firstOrNull()
}
