package com.cdgapp.plexoh.ui.screens.browser

import java.net.URI
import java.util.Locale

/**
 * Identifies social-post URLs using the parsed host and path, not substring matches.
 * This prevents unrelated domains and query strings from being mistaken for social posts.
 */
internal object SocialPostUrlMatcher {
    private val instagramPath = Regex("""/(reel|reels|p|tv)/""")
    private val facebookPath = Regex("""/(reel|reels|watch|videos|share)/""")

    /** Accept only absolute HTTP(S) URLs with a real host and no embedded credentials. */
    fun isSafeHttpUrl(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        return (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            uri.rawAuthority?.isNotBlank() == true
    }

    /**
     * Compares two representations of the same HTTP(S) resource without weakening URL identity.
     * Scheme/host casing, default ports and fragments do not change the HTTP resource; path and
     * query remain exact so different paths or signed/tokenized URLs never match.
     */
    fun isSameResourceUrl(firstUrl: String?, secondUrl: String?): Boolean {
        if (!isSafeHttpUrl(firstUrl) || !isSafeHttpUrl(secondUrl)) return false
        val first = runCatching { URI(firstUrl!!.trim()) }.getOrNull() ?: return false
        val second = runCatching { URI(secondUrl!!.trim()) }.getOrNull() ?: return false
        return first.scheme.equals(second.scheme, ignoreCase = true) &&
            first.host.equals(second.host, ignoreCase = true) &&
            effectivePort(first) == effectivePort(second) &&
            first.rawPath.orEmpty() == second.rawPath.orEmpty() &&
            first.rawQuery == second.rawQuery
    }

    /** Reject cross-origin SPA updates because JavascriptInterface cannot identify the calling frame. */
    fun isSameOrigin(currentUrl: String?, candidateUrl: String): Boolean {
        if (currentUrl.isNullOrBlank()) return false
        val current = runCatching { URI(currentUrl.trim()) }.getOrNull() ?: return false
        val candidate = runCatching { URI(candidateUrl.trim()) }.getOrNull() ?: return false
        fun valid(uri: URI) =
            (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() && uri.userInfo == null
        if (!valid(current) || !valid(candidate)) return false
        return current.scheme.equals(candidate.scheme, true) &&
            current.host.equals(candidate.host, ignoreCase = true) &&
            effectivePort(current) == effectivePort(candidate)
    }

    /**
     * JavascriptInterface cannot identify which frame called it. Native automatic playback
     * therefore accepts only same-origin media URLs; cross-origin CDN media remains available
     * through the normal native stream-sniffer selection flow.
     */
    fun isTrustedMediaTarget(pageUrl: String?, targetUrl: String?): Boolean =
        isSafeHttpUrl(targetUrl) && isSameOrigin(pageUrl, targetUrl!!)

    private fun effectivePort(uri: URI): Int =
        if (uri.port >= 0) uri.port else if (uri.scheme.equals("https", true)) 443 else 80

    fun platformFor(url: String): String? {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") return null

        val host = uri.host?.lowercase(Locale.US)?.removeSuffix(".") ?: return null
        val path = uri.rawPath.orEmpty().lowercase(Locale.US)

        return when {
            hostMatches(host, "youtube.com") && path.startsWith("/shorts/") -> "YouTube"
            hostMatches(host, "instagram.com", "instagr.am") &&
                instagramPath.containsMatchIn(path) -> "Instagram"
            hostMatches(host, "fb.watch") ||
                (hostMatches(host, "facebook.com") && facebookPath.containsMatchIn(path)) -> "Facebook"
            else -> null
        }
    }

    private fun hostMatches(host: String, vararg domains: String): Boolean =
        domains.any { domain -> host == domain || host.endsWith(".$domain") }
}
