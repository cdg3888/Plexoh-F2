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
     * A page may request native internal playback only for a URL on its own origin or
     * for a URL already observed by the native stream sniffer. This does not authenticate
     * the JavaScript caller, but prevents an arbitrary page from opening unrelated URLs
     * through the native playback callback.
     */
    fun isTrustedMediaTarget(
        pageUrl: String?,
        targetUrl: String?,
        observedMediaUrls: Collection<String>
    ): Boolean {
        if (!isSafeHttpUrl(targetUrl)) return false
        if (observedMediaUrls.any { it == targetUrl }) return true
        return isSameOrigin(pageUrl, targetUrl!!)
    }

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
