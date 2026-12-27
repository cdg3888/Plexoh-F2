package com.cdgapp.plexoh.ui.screens.browser

import java.net.URI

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
        .firstNotNullOfOrNull { candidate ->
            candidate?.takeIf(::isValidHttpDocumentUrl)
        }
}

private fun isValidHttpDocumentUrl(value: String): Boolean {
    if (value.isBlank() || value.equals("about:blank", ignoreCase = true)) return false
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    return uri.scheme?.lowercase() in setOf("http", "https") &&
        !uri.host.isNullOrBlank()
}
