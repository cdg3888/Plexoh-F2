package com.cdgapp.plexoh.ui.screens.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.URLUtil
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.cdgapp.plexoh.data.diagnostics.DiagnosticLogger
import com.cdgapp.plexoh.data.shield.DomainUtils
import com.cdgapp.plexoh.data.sniffer.RealStreamSnifferEngine
import com.cdgapp.plexoh.domain.contracts.ShieldFilterProvider
import com.cdgapp.plexoh.domain.contracts.StreamSnifferEngine
import com.cdgapp.plexoh.domain.model.BlockReason
import com.cdgapp.plexoh.domain.model.ShieldConfig
import com.cdgapp.plexoh.domain.model.ShieldDohMode
import com.cdgapp.plexoh.domain.model.ShieldResourceType
import com.cdgapp.plexoh.domain.model.UserAgentMode
import java.io.ByteArrayInputStream
import java.net.URISyntaxException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject

internal class WebPageState {
    @Volatile var currentUrl: String? = null
    @Volatile var currentHost: String? = null
    @Volatile var currentTitle: String? = null
    @Volatile var currentUserAgent: String? = null
    @Volatile var currentThumbnailUrl: String? = null
    private val probedSegmentDirs = linkedSetOf<String>()

    fun clearProbedSegmentDirs() {
        synchronized(probedSegmentDirs) {
            probedSegmentDirs.clear()
        }
    }

    /**
     * Clears page-specific identity when the browser returns to its start page.
     * Keep currentUserAgent intact because it reflects the WebView configuration.
     */
    fun clearCurrentPage() {
        currentUrl = null
        currentHost = null
        currentTitle = null
        currentThumbnailUrl = null
        clearProbedSegmentDirs()
    }

    fun markSegmentDirOnce(url: String): Boolean {
        val dirKey = runCatching {
            val uri = java.net.URI(url)
            val host = uri.host?.lowercase().orEmpty()
            val dir = uri.rawPath.orEmpty().substringBeforeLast('/', "")
            if (host.isBlank()) url.substringBefore('?') else "$host$dir"
        }.getOrElse { url.substringBefore('?') }
        synchronized(probedSegmentDirs) {
            if (dirKey in probedSegmentDirs) return false
            if (probedSegmentDirs.size >= 64) {
                val oldest = probedSegmentDirs.firstOrNull()
                if (oldest != null) probedSegmentDirs.remove(oldest)
            }
            probedSegmentDirs.add(dirKey)
            return true
        }
    }
}

class PlexohJavascriptBridge internal constructor(
    private val shieldFilterProvider: ShieldFilterProvider,
    private val streamSnifferEngine: StreamSnifferEngine,
    private val pageState: WebPageState,
    private val onShieldBlockedNotice: (BlockReason, String) -> Unit,
    private val onUrlChanged: (String) -> Unit,
    private val onBlobDownloaded:
        (base64OrDataUrl: String, fileName: String, mimeType: String?, onFinished: () -> Unit) -> Unit,
    private val onBlobDownloadFailedCallback: (String) -> Unit,
    private val onInternalVideoPlayRequestedCallback: (String) -> Boolean
) {
    private data class PendingBlobTransfer(
        val fileName: String,
        val mimeType: String?,
        val buffer: StringBuilder = StringBuilder(),
        var timeoutRunnable: Runnable? = null
    )

    private val pendingBlobTransfers = ConcurrentHashMap<String, PendingBlobTransfer>()
    private var activeBlobCharacters = 0L

    @Synchronized
    fun clearPendingBlobs() {
        // Active payloads may still be saving in BrowserViewModel after WebView teardown.
        // Keep their budget reserved until the save completion callback releases it.
        pendingBlobTransfers.values.forEach { transfer ->
            transfer.timeoutRunnable?.let(MAIN_HANDLER::removeCallbacks)
        }
        pendingBlobTransfers.clear()
    }

    @Synchronized
    private fun refreshBlobTransferTimeout(id: String, transfer: PendingBlobTransfer) {
        transfer.timeoutRunnable?.let(MAIN_HANDLER::removeCallbacks)
        val timeout = Runnable {
            synchronized(this) {
                if (pendingBlobTransfers[id] === transfer) {
                    pendingBlobTransfers.remove(id)
                    transfer.timeoutRunnable = null
                    onBlobDownloadFailedCallback("La transferencia blob expiró por inactividad.")
                }
            }
        }
        transfer.timeoutRunnable = timeout
        MAIN_HANDLER.postDelayed(timeout, MAX_BLOB_TRANSFER_INACTIVITY_MS)
    }

    internal fun dispatchMessage(
        rawMessage: String,
        sourceOrigin: Uri,
        isMainFrame: Boolean,
        replyProxy: androidx.webkit.JavaScriptReplyProxy,
        pageUrl: String? = pageState.currentUrl,
        popupContext: Boolean = false,
        onBlobTransferActivity: (() -> Unit)? = null
    ) {
        if (rawMessage.length > MAX_BRIDGE_MESSAGE_CHARS) return
        val envelope = runCatching { JSONObject(rawMessage) }.getOrNull() ?: return
        val requestId = envelope.optString("id").takeIf { it.isNotBlank() && it.length <= 128 } ?: return
        val method = envelope.optString("method").takeIf { it.length <= 64 }.orEmpty()
        val args = envelope.optJSONArray("args") ?: org.json.JSONArray()

        fun reply(ok: Boolean, result: Any? = null) {
            val payload = JSONObject().put("__plexohNativeReply", true).put("id", requestId).put("ok", ok)
            if (result != null) payload.put("result", result)
            MAIN_HANDLER.post { runCatching { replyProxy.postMessage(payload.toString()) } }
        }

        try {
            BRIDGE_EXECUTOR.execute {
                if (!isTrustedWebViewBridgeCaller(pageUrl, sourceOrigin.toString(), isMainFrame, method) ||
                    (popupContext && !isAllowedPopupBridgeMethod(method))
                ) {
                    reply(false)
                    return@execute
                }
                fun stringArg(index: Int, maxLength: Int = MAX_BRIDGE_STRING_CHARS): String? =
                    (args.opt(index) as? String)?.takeIf { it.length <= maxLength }
                try {
                    when (method) {
                        "onInternalVideoPlayRequested" -> reply(true, onInternalVideoPlayRequested(stringArg(0, MAX_BRIDGE_URL_CHARS)))
                        "onPopupBlocked" -> { onPopupBlocked(stringArg(0, MAX_BRIDGE_DETAIL_CHARS)); reply(true) }
                        "onBackgroundTabBlocked" -> { onBackgroundTabBlocked(stringArg(0, MAX_BRIDGE_DETAIL_CHARS)); reply(true) }
                        "onVideoAdBlocked" -> { onVideoAdBlocked(stringArg(0, MAX_BRIDGE_DETAIL_CHARS)); reply(true) }
                        "onStrictNetworkBlocked" -> { onStrictNetworkBlocked(stringArg(0, MAX_BRIDGE_DETAIL_CHARS)); reply(true) }
                        "onTrackerBlocked" -> { onTrackerBlocked(stringArg(0, MAX_BRIDGE_DETAIL_CHARS)); reply(true) }
                        "onSpaUrlChanged" -> { onSpaUrlChanged(stringArg(0, MAX_BRIDGE_URL_CHARS)); reply(true) }
                        "onSocialPostViewed" -> {
                            onSocialPostViewed(stringArg(0, MAX_BRIDGE_URL_CHARS), stringArg(1, 240), stringArg(2, 80), stringArg(3, 32))
                            reply(true)
                        }
                        "onPageMetadataDetected" -> { onPageMetadataDetected(stringArg(0, MAX_BRIDGE_URL_CHARS)); reply(true) }
                        "onDomMediaDetected" -> {
                            onDomMediaDetected(
                                stringArg(0, MAX_BRIDGE_URL_CHARS), stringArg(1, 64), stringArg(2, 240),
                                stringArg(3, 128), stringArg(4, MAX_BRIDGE_URL_CHARS),
                                args.optInt(5, 0), args.optInt(6, 0), args.optLong(7, 0L)
                            )
                            reply(true)
                        }
                        "onJsMediaDetected" -> {
                            onJsMediaDetected(stringArg(0, MAX_BRIDGE_URL_CHARS), stringArg(1, 128), stringArg(2, 64), stringArg(3, 240))
                            reply(true)
                        }
                        "onBlobDataDownloaded" -> {
                            onBlobDataDownloaded(stringArg(0, MAX_BRIDGE_PAYLOAD_CHARS), stringArg(1, 180), stringArg(2, 127))
                            onBlobTransferActivity?.invoke()
                            reply(true)
                        }
                        "onBlobChunkStarted" -> {
                            val accepted = onBlobChunkStarted(stringArg(0, MAX_BLOB_TRANSFER_ID_LENGTH), stringArg(1, 180), stringArg(2, 127))
                            if (accepted) onBlobTransferActivity?.invoke()
                            reply(accepted)
                        }
                        "onBlobChunkPart" -> {
                            val chunk = stringArg(1, MAX_BLOB_CHUNK_CHARS)
                            val accepted = chunk != null && onBlobChunkPart(stringArg(0, MAX_BLOB_TRANSFER_ID_LENGTH), chunk)
                            if (accepted) onBlobTransferActivity?.invoke()
                            reply(accepted)
                        }
                        "onBlobChunkCompleted" -> {
                            val accepted = onBlobChunkCompleted(stringArg(0, MAX_BLOB_TRANSFER_ID_LENGTH))
                            if (accepted) onBlobTransferActivity?.invoke()
                            reply(accepted)
                        }
                        "onBlobChunkAborted" -> {
                            onBlobChunkAborted(stringArg(0, MAX_BLOB_TRANSFER_ID_LENGTH), stringArg(1, MAX_BRIDGE_DETAIL_CHARS))
                            onBlobTransferActivity?.invoke()
                            reply(true)
                        }
                        "onBlobDownloadFailed" -> {
                            onBlobDownloadFailed(stringArg(0, MAX_BRIDGE_DETAIL_CHARS))
                            onBlobTransferActivity?.invoke()
                            reply(true)
                        }
                        else -> reply(false)
                    }
                } catch (_: Exception) {
                    reply(false)
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            reply(false)
        }
    }


    @JavascriptInterface
    fun onInternalVideoPlayRequested(url: String?): Boolean {
        val target = url?.trim()?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: return false
        val pageUrl = pageState.currentUrl
        if (!SocialPostUrlMatcher.isTrustedMediaTarget(pageUrl, target)) return false
        return runCatching { onInternalVideoPlayRequestedCallback.invoke(target) }.getOrDefault(false)
    }

    @JavascriptInterface
    fun onPopupBlocked(attemptedUrl: String?) {
        val target = attemptedUrl?.takeIf { it.isNotBlank() } ?: "window.open()"
        shieldFilterProvider.recordBlockedEvent(BlockReason.POPUP, target)
        onShieldBlockedNotice(BlockReason.POPUP, target)
    }

    @JavascriptInterface
    fun onBackgroundTabBlocked(attemptedUrl: String?) {
        val target = attemptedUrl?.takeIf { it.isNotBlank() } ?: "tab_oculto"
        shieldFilterProvider.recordBlockedEvent(BlockReason.BACKGROUND_TAB, target)
        onShieldBlockedNotice(BlockReason.BACKGROUND_TAB, target)
    }

    @JavascriptInterface
    fun onVideoAdBlocked(detail: String?) {
        val target = detail?.takeIf { it.isNotBlank() } ?: "video_ad"
        shieldFilterProvider.recordBlockedEvent(BlockReason.VIDEO_AD, target)
        onShieldBlockedNotice(BlockReason.VIDEO_AD, target)
    }

    @JavascriptInterface
    fun onStrictNetworkBlocked(detail: String?) {
        val target = detail?.takeIf { it.isNotBlank() } ?: "strict_network"
        shieldFilterProvider.recordBlockedEvent(BlockReason.STRICT_NETWORK, target)
        onShieldBlockedNotice(BlockReason.STRICT_NETWORK, target)
    }

    @JavascriptInterface
    fun onTrackerBlocked(detail: String?) {
        val target = detail?.takeIf { it.isNotBlank() } ?: "tracker"
        shieldFilterProvider.recordBlockedEvent(BlockReason.TRACKER, target)
    }

    @JavascriptInterface
    fun onSpaUrlChanged(newUrl: String?) {
        val candidate = newUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (!SocialPostUrlMatcher.isSameOrigin(pageState.currentUrl, candidate)) return
        if (candidate != pageState.currentUrl) {
            pageState.currentUrl = candidate
            pageState.currentHost = DomainUtils.extractHost(candidate)
            pageState.currentThumbnailUrl = null
            pageState.clearProbedSegmentDirs()
            onUrlChanged(candidate)
            SocialPostUrlMatcher.platformFor(candidate)?.let { platform ->
                recordSocialPost(candidate, pageState.currentTitle.orEmpty(), null, platform)
            }
        }
    }

    @JavascriptInterface
    fun onSocialPostViewed(url: String?, title: String?, author: String?, platform: String?) {
        val postUrl = url?.trim()?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: return
        val detectedPlatform = SocialPostUrlMatcher.platformFor(postUrl) ?: return
        val site = platform?.trim()?.takeIf { it.equals(detectedPlatform, ignoreCase = true) } ?: return
        // A page must not be able to make the native bridge collect cookies for an unrelated social site.
        if (!isSameWebViewSite(pageState.currentUrl, postUrl)) return
        title?.takeIf { it.isNotBlank() }?.let { pageState.currentTitle = it }
        recordSocialPost(postUrl, title ?: pageState.currentTitle.orEmpty(), author, site)
    }

    @JavascriptInterface
    fun onPageMetadataDetected(thumbnailUrl: String?) {
        val thumb = thumbnailUrl?.trim()?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: return
        pageState.currentThumbnailUrl = thumb
        val pageUrl = pageState.currentUrl?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: return
        streamSnifferEngine.attachPageThumbnail(pageUrl, thumb)
    }

    @JavascriptInterface
    fun onDomMediaDetected(
        url: String?,
        mediaKind: String?,
        title: String?,
        mimeType: String?,
        thumbnailUrl: String?,
        width: Int,
        height: Int,
        durationSeconds: Long
    ) {
        val targetUrl = url?.trim()?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: return
        val pageUrl = pageState.currentUrl?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: targetUrl
        val headers = buildHeadersForUrl(targetUrl, pageUrl)
        val resolvedThumb = thumbnailUrl?.trim()?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: pageState.currentThumbnailUrl

        streamSnifferEngine.recordPassiveMedia(
            url = targetUrl,
            mediaKind = mediaKind.orEmpty().ifBlank { "VIDEO" },
            title = title?.takeIf { it.isNotBlank() } ?: pageState.currentTitle,
            mimeType = mimeType?.takeIf { it.isNotBlank() },
            headers = headers,
            thumbnailUrl = resolvedThumb,
            width = width.takeIf { it > 0 },
            height = height.takeIf { it > 0 },
            durationSeconds = durationSeconds.takeIf { it > 0L }
        )
    }

    @JavascriptInterface
    fun onJsMediaDetected(
        url: String?,
        mimeType: String?,
        sourceKind: String?,
        pageTitle: String?
    ) {
        val targetUrl = url?.trim()?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: return
        val pageUrl = pageState.currentUrl?.takeIf { SocialPostUrlMatcher.isSafeHttpUrl(it) } ?: targetUrl
        val headers = buildHeadersForUrl(targetUrl, pageUrl).toMutableMap()
        runCatching { java.net.URI(pageUrl) }.getOrNull()?.let { uri ->
            if (!uri.scheme.isNullOrBlank() && !uri.authority.isNullOrBlank()) {
                headers.putIfAbsent("Origin", "${uri.scheme}://${uri.authority}")
            }
        }
        headers[RealStreamSnifferEngine.INTERNAL_SOURCE_HEADER] =
            sourceKind?.takeIf { it.isNotBlank() } ?: "js"
        streamSnifferEngine.inspectNetworkRequest(
            url = targetUrl,
            mimeType = mimeType?.trim()?.takeIf { it.isNotBlank() },
            headers = headers,
            sourceTitle = pageTitle?.trim()?.takeIf { it.isNotBlank() } ?: pageState.currentTitle
        )
    }

    private fun buildHeadersForUrl(targetUrl: String, referer: String): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        pageState.currentUserAgent?.takeIf { it.isNotBlank() }?.let { headers["User-Agent"] = it }
        headers["Referer"] = referer
        if (isSameWebViewSite(referer, targetUrl)) {
            try {
                CookieManager.getInstance().getCookie(targetUrl)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { headers["Cookie"] = it }
            } catch (_: SecurityException) {
                // Cookie access can be restricted by the WebView origin.
            }
        }
        return headers
    }

    @JavascriptInterface
    @Synchronized
    fun onBlobDataDownloaded(base64Data: String?, fileName: String?, mimeType: String?) {
        val payload = base64Data?.takeIf { it.isNotBlank() }
        if (payload == null) {
            onBlobDownloadFailedCallback("El archivo blob descargado está vacío.")
            return
        }
        if (payload.length > MAX_BLOB_BASE64_CHARS) {
            onBlobDownloadFailedCallback("El archivo blob excede el límite de memoria permitido (24 MB).")
            return
        }
        val pendingCharacters = pendingBlobTransfers.values.sumOf { it.buffer.length }.toLong()
        if (payload.length.toLong() + pendingCharacters + activeBlobCharacters > MAX_TOTAL_PENDING_BLOB_CHARS) {
            onBlobDownloadFailedCallback("Las descargas blob en curso superan el límite total de memoria (24 MB).")
            return
        }
        reserveAndDispatchBlob(payload, fileName, mimeType)
    }

    @JavascriptInterface
    @Synchronized
    fun onBlobChunkStarted(transferId: String?, fileName: String?, mimeType: String?): Boolean {
        val id = transferId?.takeIf {
            it.isNotBlank() && it.length <= MAX_BLOB_TRANSFER_ID_LENGTH
        } ?: return false
        if (pendingBlobTransfers.containsKey(id) ||
            pendingBlobTransfers.size >= MAX_PENDING_BLOB_TRANSFERS
        ) {
            onBlobDownloadFailedCallback("Ya hay demasiadas descargas blob en curso o el identificador ya existe.")
            return false
        }
        val safeName = fileName?.trim()?.takeIf { it.isNotBlank() } ?: "descarga"
        val transfer = PendingBlobTransfer(
            fileName = safeName,
            mimeType = mimeType?.takeIf { it.isNotBlank() }
        )
        pendingBlobTransfers[id] = transfer
        refreshBlobTransferTimeout(id, transfer)
        return true
    }

    @JavascriptInterface
    @Synchronized
    fun onBlobChunkPart(transferId: String?, base64Chunk: String?): Boolean {
        val id = transferId?.takeIf { it.isNotBlank() && it.length <= MAX_BLOB_TRANSFER_ID_LENGTH } ?: return false
        val chunk = base64Chunk?.takeIf { it.isNotEmpty() && it.length <= MAX_BLOB_CHUNK_CHARS } ?: return false
        val transfer = pendingBlobTransfers[id] ?: return false
        val pendingCharacters = pendingBlobTransfers.values.sumOf { it.buffer.length }
        if (pendingCharacters.toLong() + chunk.length + activeBlobCharacters > MAX_TOTAL_PENDING_BLOB_CHARS) {
            pendingBlobTransfers.remove(id)?.timeoutRunnable?.let(MAIN_HANDLER::removeCallbacks)
            onBlobDownloadFailedCallback("Las descargas blob en curso superan el límite total de memoria (24 MB).")
            return false
        }
        transfer.buffer.append(chunk)
        refreshBlobTransferTimeout(id, transfer)
        return true
    }

    @JavascriptInterface
    @Synchronized
    fun onBlobChunkCompleted(transferId: String?): Boolean {
        val id = transferId?.takeIf { it.isNotBlank() && it.length <= MAX_BLOB_TRANSFER_ID_LENGTH } ?: return false
        val transfer = pendingBlobTransfers.remove(id) ?: return false
        transfer.timeoutRunnable?.let(MAIN_HANDLER::removeCallbacks)
        transfer.timeoutRunnable = null
        val payload = transfer.buffer.toString()
        if (payload.isBlank()) {
            onBlobDownloadFailedCallback("El archivo blob descargado está vacío.")
            return false
        }
        if (payload.length > MAX_BLOB_BASE64_CHARS) {
            onBlobDownloadFailedCallback("El archivo blob excede el límite de memoria permitido (24 MB).")
            return false
        }
        val otherPendingCharacters = pendingBlobTransfers.values.sumOf { it.buffer.length }.toLong()
        if (payload.length.toLong() + otherPendingCharacters + activeBlobCharacters > MAX_TOTAL_PENDING_BLOB_CHARS) {
            onBlobDownloadFailedCallback("Las descargas blob en curso superan el límite total de memoria (24 MB).")
            return false
        }
        return reserveAndDispatchBlob(payload, transfer.fileName, transfer.mimeType)
    }

    /**
     * Keep an accepted payload charged to the aggregate budget until its asynchronous save
     * completes. The release callback is idempotent to tolerate both finally and Job completion.
     */
    private fun reserveAndDispatchBlob(payload: String, fileName: String?, mimeType: String?): Boolean {
        activeBlobCharacters += payload.length.toLong()
        val released = java.util.concurrent.atomic.AtomicBoolean(false)
        val onFinished = {
            if (released.compareAndSet(false, true)) {
                synchronized(this) {
                    activeBlobCharacters = (activeBlobCharacters - payload.length.toLong()).coerceAtLeast(0L)
                }
            }
        }
        try {
            onBlobDownloaded(
                payload,
                fileName?.trim()?.takeIf { it.isNotBlank() } ?: "descarga",
                mimeType?.takeIf { it.isNotBlank() },
                onFinished
            )
            return true
        } catch (_: Throwable) {
            onFinished()
            onBlobDownloadFailedCallback("No se pudo procesar la descarga blob.")
            return false
        }
    }

    @JavascriptInterface
    @Synchronized
    fun onBlobChunkAborted(transferId: String?, reason: String?) {
        if (!transferId.isNullOrBlank()) {
            pendingBlobTransfers.remove(transferId)?.timeoutRunnable?.let(MAIN_HANDLER::removeCallbacks)
        }
        onBlobDownloadFailedCallback(reason?.takeIf { it.isNotBlank() } ?: "No se pudo leer el archivo blob.")
    }

    @JavascriptInterface
    fun onBlobDownloadFailed(reason: String?) {
        onBlobDownloadFailedCallback(reason?.takeIf { it.isNotBlank() } ?: "No se pudo leer el archivo blob.")
    }

    private companion object {
        const val MAX_BLOB_BASE64_CHARS = 32_000_000
        const val MAX_TOTAL_PENDING_BLOB_CHARS = 32_000_000L
        const val MAX_PENDING_BLOB_TRANSFERS = 2
        const val MAX_BLOB_TRANSFER_ID_LENGTH = 128
        const val MAX_BRIDGE_MESSAGE_CHARS = 160_000
        const val MAX_BRIDGE_STRING_CHARS = 8_192
        const val MAX_BRIDGE_URL_CHARS = 8_192
        const val MAX_BRIDGE_DETAIL_CHARS = 2_048
        const val MAX_BRIDGE_PAYLOAD_CHARS = 158_000
        const val MAX_BLOB_CHUNK_CHARS = 120_000
        const val MAX_BLOB_TRANSFER_INACTIVITY_MS = 60_000L
        private val MAIN_HANDLER = Handler(Looper.getMainLooper())
        private val BRIDGE_EXECUTOR = java.util.concurrent.ThreadPoolExecutor(
            1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
            java.util.concurrent.ArrayBlockingQueue(64),
            { runnable -> Thread(runnable, "plexoh-web-bridge").apply { isDaemon = true } },
            java.util.concurrent.ThreadPoolExecutor.AbortPolicy()
        )
    }

    private fun recordSocialPost(url: String, title: String, author: String?, platform: String) {
        val headers = buildHeadersForUrl(url, url)
        streamSnifferEngine.recordSocialPost(url, title, author, platform, headers)
    }
}

@Stable
class PlexohWebViewController {
    internal var webView: WebView? = null
    internal var pendingUserUrl: String? = null

    var canGoBack by mutableStateOf(false)
        internal set
    var canGoForward by mutableStateOf(false)
        internal set

    fun goBack() {
        webView?.takeIf { it.canGoBack() }?.goBack()
    }

    fun goForward() {
        webView?.takeIf { it.canGoForward() }?.goForward()
    }

    fun reload() {
        webView?.reload()
    }

    fun loadUrl(url: String) {
        pendingUserUrl = url
        webView?.loadUrl(url)
    }

    fun closeCurrentPage() {
        pendingUserUrl = null
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
        }
        canGoBack = false
        canGoForward = false
    }

    internal fun syncNavigationFlags() {
        val wv = webView ?: return
        canGoBack = wv.canGoBack()
        canGoForward = wv.canGoForward()
    }

    internal fun destroyRetainedWebView() {
        val wv = webView ?: return
        webView = null
        runCatching { wv.onPause() }
        runCatching { wv.stopLoading() }
        removePlexohMessageListener(wv)
        runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
        runCatching { wv.destroy() }
        canGoBack = false
        canGoForward = false
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlexohWebView(
    targetUrl: String,
    loadNonce: Int,
    savedStateBundle: Bundle?,
    onSaveState: (Bundle) -> Unit,
    controller: PlexohWebViewController,
    shieldFilterProvider: ShieldFilterProvider,
    streamSnifferEngine: StreamSnifferEngine,
    shieldConfig: ShieldConfig,
    siteShieldConfig: ShieldConfig = shieldConfig,
    userAgentMode: UserAgentMode,
    isIncognito: Boolean = false,
    isSiteAllowlisted: Boolean = false,
    isVideoPlayAdsBlocked: Boolean = siteShieldConfig.blockVideoPlayAds,
    onUrlChanged: (String) -> Unit,
    onUserAgentChanged: (String) -> Unit = {},
    onTitleChanged: (String) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onShieldBlockedNotice: (BlockReason, String) -> Unit,
    onHttpErrorReceived: (Int, String) -> Unit = { _, _ -> },
    onBrowserDownloadRequested:
        (url: String, fileName: String, userAgent: String?, mimeType: String?, cookie: String?, referer: String?) -> Unit = { _, _, _, _, _, _ -> },
    onBrowserBlobDownloaded:
        (base64OrDataUrl: String, fileName: String, mimeType: String?, onFinished: () -> Unit) -> Unit = { _, _, _, finished -> finished() },
    onBrowserDataUrlRequested: (dataUrl: String, fileName: String, mimeType: String?) -> Unit = { _, _, _ -> },
    onOpenUrlInNewTab: (String) -> Unit = {},
    onBrowserDownloadStarted: (String) -> Unit = {},
    onBrowserDownloadFailed: (String) -> Unit = {},
    onInternalVideoPlayRequested: (String) -> Boolean = { false },
    useInternalVideoPlayer: Boolean = false,
    onShowCustomViewCallback: (View, WebChromeClient.CustomViewCallback) -> Unit = { _, cb -> cb.onCustomViewHidden() },
    onHideCustomViewCallback: () -> Unit = {},
    onRenderProcessCrashed: (isCrashLoop: Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val pageState = remember { WebPageState() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRecreateNonce by remember { mutableStateOf(0) }
    val lastRenderCrashAtMillis = remember { mutableStateOf(0L) }
    val isCrashRecovering = remember { mutableStateOf(false) }

    val jsBridge = remember(
        shieldFilterProvider,
        streamSnifferEngine,
        onShieldBlockedNotice,
        onUrlChanged,
        onBrowserBlobDownloaded,
        onBrowserDownloadFailed,
        onInternalVideoPlayRequested
    ) {
        PlexohJavascriptBridge(
            shieldFilterProvider = shieldFilterProvider,
            streamSnifferEngine = streamSnifferEngine,
            pageState = pageState,
            onShieldBlockedNotice = onShieldBlockedNotice,
            onUrlChanged = onUrlChanged,
            onBlobDownloaded = onBrowserBlobDownloaded,
            onBlobDownloadFailedCallback = onBrowserDownloadFailed,
            onInternalVideoPlayRequestedCallback = onInternalVideoPlayRequested
        )
    }

    val documentStartHandler = remember { mutableStateOf<ScriptHandler?>(null) }

    LaunchedEffect(siteShieldConfig, shieldConfig, isSiteAllowlisted, isVideoPlayAdsBlocked) {
        val effectiveAds = if (isSiteAllowlisted) false else siteShieldConfig.blockAds
        val effectiveAntiAdblock = if (isSiteAllowlisted) false else siteShieldConfig.enableAntiAdblockDefuser
        val effectivePopups = if (isSiteAllowlisted) false else siteShieldConfig.blockPopups
        val effectiveBgTabs = if (isSiteAllowlisted) false else siteShieldConfig.blockBackgroundTabs
        val effectiveVideoAds = if (isSiteAllowlisted) false else (siteShieldConfig.blockVideoPlayAds && isVideoPlayAdsBlocked)
        val effectiveStrictNetwork = if (isSiteAllowlisted) false else siteShieldConfig.blockStrictNetwork
        val effectiveTrackers = if (isSiteAllowlisted) false else siteShieldConfig.blockTrackers
        val effectiveThirdPartyCookies = if (isSiteAllowlisted) false else siteShieldConfig.blockThirdPartyCookies
        val effectiveFingerprinting = if (isSiteAllowlisted) false else siteShieldConfig.blockFingerprinting
        val hostOrUrl = pageState.currentHost ?: pageState.currentUrl ?: targetUrl
        val cosmeticSelectors = if (effectiveAds) {
            shieldFilterProvider.getCosmeticSelectorsForSite(hostOrUrl)
        } else {
            emptyList()
        }
        controller.webView?.let { wv ->
            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !effectiveThirdPartyCookies)
            documentStartHandler.value = registerDocumentStartShieldScripts(
                webView = wv,
                previousHandler = documentStartHandler.value,
                blockAds = effectiveAds,
                blockPopups = effectivePopups,
                blockBgTabs = effectiveBgTabs,
                blockVideoAds = effectiveVideoAds,
                blockStrictNetwork = effectiveStrictNetwork,
                blockTrackers = effectiveTrackers,
                blockFingerprinting = effectiveFingerprinting,
                cosmeticSelectors = cosmeticSelectors,
                enableAntiAdblock = effectiveAntiAdblock
            )
            wv.evaluateJavascript(
                buildFlagSyncScript(
                    blockAds = effectiveAds,
                    blockPopups = effectivePopups,
                    blockBgTabs = effectiveBgTabs,
                    blockVideoAds = effectiveVideoAds,
                    blockStrictNetwork = effectiveStrictNetwork,
                    blockTrackers = effectiveTrackers,
                    blockFingerprinting = effectiveFingerprinting,
                    enableAntiAdblock = effectiveAntiAdblock
                ),
                null
            )
            wv.evaluateJavascript(buildAntiAdBlockScriptlet(effectiveAntiAdblock), null)
            wv.evaluateJavascript(buildCosmeticAdBlockScript(effectiveAds, cosmeticSelectors), null)
        }
    }

    LaunchedEffect(useInternalVideoPlayer) {
        controller.webView?.evaluateJavascript(
            buildInternalVideoPlayerScript(useInternalVideoPlayer),
            null
        )
    }

    LaunchedEffect(userAgentMode) {
        controller.webView?.let { wv ->
            val ua = resolveUserAgent(
                userAgentMode,
                WebSettings.getDefaultUserAgent(wv.context),
                wv.url
            )
            if (wv.settings.userAgentString != ua) {
                wv.settings.userAgentString = ua
                pageState.currentUserAgent = ua
                onUserAgentChanged(ua)
                if (wv.url != null && wv.url != "about:blank") {
                    wv.reload()
                }
            }
        }
    }

    val lastHandledNonce = remember { mutableStateOf(0) }

    LaunchedEffect(loadNonce) {
        if (targetUrl.isNotBlank() && loadNonce > 0 && loadNonce != lastHandledNonce.value) {
            lastHandledNonce.value = loadNonce
            controller.webView?.let { wv ->
                val ua = resolveUserAgent(
                    userAgentMode,
                    WebSettings.getDefaultUserAgent(wv.context),
                    targetUrl
                )
                wv.settings.userAgentString = ua
                pageState.currentUserAgent = ua
                onUserAgentChanged(ua)
            }
            controller.loadUrl(targetUrl)
        }
    }

    val pendingTempCleanups = remember { mutableListOf<() -> Unit>() }

    DisposableEffect(Unit) {
        onDispose {
            onHideCustomViewCallback()
            jsBridge.clearPendingBlobs()
            mainHandler.removeCallbacksAndMessages(null)
            pendingTempCleanups.toList().forEach { cleanup -> runCatching { cleanup() } }
            pendingTempCleanups.clear()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                runCatching { documentStartHandler.value?.remove() }
            }
            documentStartHandler.value = null
            controller.webView?.let { wv ->
                if (!isIncognito) {
                    // Keep the live WebView in its tab controller while another
                    // Plexoh destination (for example Sniffer) is displayed.
                    // Recreating it with restoreState can issue a fresh page load.
                    runCatching { CookieManager.getInstance().flush() }
                    val bundle = Bundle()
                    wv.saveState(bundle)
                    if (!bundle.isEmpty) {
                        onSaveState(bundle)
                    }
                    removePlexohMessageListener(wv)
                    runCatching { wv.onPause() }
                } else {
                    wv.clearHistory()
                    wv.clearFormData()
                    wv.clearCache(false)
                    controller.destroyRetainedWebView()
                }
            }
        }
    }

    fun dispatchWebViewDownload(
        hostWebView: WebView?,
        rawUrl: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        val downloadUrl = rawUrl?.takeIf { it.isNotBlank() }
        val downloadUri = downloadUrl?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val downloadScheme = downloadUri?.scheme?.lowercase()
        if (downloadUrl == null || downloadUri == null ||
            downloadScheme !in setOf("http", "https", "blob", "data")
        ) {
            onBrowserDownloadFailed("No se pudo iniciar: enlace de descarga no válido.")
            return
        }

        val fileName = resolveDownloadFileName(downloadUrl, contentDisposition, mimeType)

        when (downloadScheme) {
            "data" -> {
                onBrowserDataUrlRequested(downloadUrl, fileName, mimeType)
                return
            }
            "blob" -> {
                val targetWv = hostWebView ?: controller.webView
                if (targetWv == null) {
                    onBrowserDownloadFailed("No se pudo leer el archivo blob.")
                    return
                }
                onBrowserDownloadStarted(fileName)
                val script = buildBlobFetchScript(downloadUrl, fileName, mimeType.orEmpty())
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    targetWv.evaluateJavascript(script, null)
                } else {
                    targetWv.post { targetWv.evaluateJavascript(script, null) }
                }
                return
            }
        }

        val cookie = try {
            CookieManager.getInstance().getCookie(downloadUrl)?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            DiagnosticLogger.record("BrowserDownload", "No fue posible leer cookies para la descarga")
            null
        }
        val referer = pageState.currentUrl?.takeIf { it.isNotBlank() }

        try {
            onBrowserDownloadRequested(
                downloadUrl,
                fileName,
                userAgent,
                mimeType,
                cookie,
                referer
            )
        } catch (error: Exception) {
            DiagnosticLogger.record("BrowserDownload", "Error al procesar solicitud de descarga", error)
            onBrowserDownloadFailed("No se pudo procesar la solicitud de descarga.")
        }
    }

    val existingWebView = controller.webView
    key(webViewRecreateNonce) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                (existingWebView ?: WebView(ctx)).apply {
                    if (parent != null) {
                        (parent as? ViewGroup)?.removeView(this)
                    }
                    onResume()
                    pageState.currentUrl = url?.takeIf { it.startsWith("http", true) }
                    pageState.currentHost = pageState.currentUrl?.let(DomainUtils::extractHost)
                    pageState.currentTitle = title
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )

                    val defaultUa = WebSettings.getDefaultUserAgent(ctx)
                    val resolvedUa = resolveUserAgent(userAgentMode, defaultUa, targetUrl)
                    pageState.currentUserAgent = resolvedUa

                    settings.apply {
                        javaScriptEnabled = true
                        // This browser only navigates to web URLs; do not expose local file/content
                        // providers to remote documents. Downloads are handled by the app's listener.
                        allowFileAccess = false
                        allowContentAccess = false
                        domStorageEnabled = !isIncognito
                        setSupportMultipleWindows(true)
                        javaScriptCanOpenWindowsAutomatically = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        builtInZoomControls = true
                        displayZoomControls = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                        userAgentString = resolvedUa
                    }

                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(
                        this,
                        isSiteAllowlisted || !siteShieldConfig.blockThirdPartyCookies
                    )

                    setDownloadListener { rawUrl, userAgent, contentDisposition, mimeType, _ ->
                        dispatchWebViewDownload(
                            hostWebView = this,
                            rawUrl = rawUrl,
                            userAgent = userAgent,
                            contentDisposition = contentDisposition,
                            mimeType = mimeType
                        )
                    }

                    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                        runCatching {
                            removePlexohMessageListener(this)
                            WebViewCompat.addWebMessageListener(this, "PlexohNativeBridge", PLEXOH_WEB_MESSAGE_ORIGIN_RULES) { mainWebView, message, sourceOrigin, isMainFrame, replyProxy ->
                                jsBridge.dispatchMessage(
                                    message.data.orEmpty(),
                                    sourceOrigin,
                                    isMainFrame,
                                    replyProxy,
                                    pageUrl = mainWebView.url
                                )
                            }
                        }.onFailure {
                            DiagnosticLogger.record("WebViewBridge", "No se pudo registrar el canal seguro de mensajería")
                        }
                    } else {
                        DiagnosticLogger.record(
                            "WebViewBridge",
                            "El WebView instalado no admite mensajería con origen verificable; funciones privilegiadas desactivadas"
                        )
                    }
                    documentStartHandler.value = registerDocumentStartShieldScripts(
                        webView = this,
                        previousHandler = documentStartHandler.value,
                        blockAds = !isSiteAllowlisted && siteShieldConfig.blockAds,
                        blockPopups = !isSiteAllowlisted && siteShieldConfig.blockPopups,
                        blockBgTabs = !isSiteAllowlisted && siteShieldConfig.blockBackgroundTabs,
                        blockVideoAds = !isSiteAllowlisted && siteShieldConfig.blockVideoPlayAds && isVideoPlayAdsBlocked,
                        blockStrictNetwork = !isSiteAllowlisted && siteShieldConfig.blockStrictNetwork,
                        blockTrackers = !isSiteAllowlisted && siteShieldConfig.blockTrackers,
                        blockFingerprinting = !isSiteAllowlisted && siteShieldConfig.blockFingerprinting,
                        cosmeticSelectors = if (!isSiteAllowlisted && siteShieldConfig.blockAds) {
                            shieldFilterProvider.getCosmeticSelectorsForSite(targetUrl)
                        } else {
                            emptyList()
                        },
                        enableAntiAdblock = !isSiteAllowlisted && siteShieldConfig.enableAntiAdblockDefuser
                    )

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            val safeUrl = url.orEmpty()
                            // closeCurrentPage() uses about:blank only to clear WebView content.
                            // Do not publish that internal placeholder as a navigated page:
                            // BrowserScreen would otherwise render a white WebView instead of
                            // the browser start page after the user taps the X button.
                            if (isBrowserPlaceholderUrl(safeUrl)) {
                                // The page is being cleared, not navigated. Remove stale
                                // origin/title metadata so the JS bridge cannot trust the
                                // previous page while the browser start screen is shown.
                                pageState.clearCurrentPage()
                                controller.syncNavigationFlags()
                                return
                            }
                            if (safeUrl != pageState.currentUrl) {
                                pageState.currentThumbnailUrl = null
                                pageState.clearProbedSegmentDirs()
                            }
                            pageState.currentUrl = safeUrl
                            pageState.currentHost = DomainUtils.extractHost(safeUrl)
                            view?.settings?.userAgentString
                                ?.takeIf(String::isNotBlank)
                                ?.let {
                                    pageState.currentUserAgent = it
                                    onUserAgentChanged(it)
                                }
                            onUrlChanged(safeUrl)
                            controller.syncNavigationFlags()
                            val hostOrUrl = pageState.currentHost ?: safeUrl
                            val siteAllowlisted = shieldFilterProvider.isHostAllowlisted(hostOrUrl)
                            val siteShield = shieldFilterProvider.getEffectiveConfigForSite(hostOrUrl)
                            val effectiveAds = !siteAllowlisted && siteShield.blockAds
                            val effectiveAntiAdblock = !siteAllowlisted && siteShield.enableAntiAdblockDefuser
                            val effectivePopups = !siteAllowlisted && siteShield.blockPopups
                            val effectiveBgTabs = !siteAllowlisted && siteShield.blockBackgroundTabs
                            val effectiveVideoAds = !siteAllowlisted && siteShield.blockVideoPlayAds
                            val effectiveStrictNetwork = !siteAllowlisted && siteShield.blockStrictNetwork
                            val effectiveTrackers = !siteAllowlisted && siteShield.blockTrackers
                            val effectiveFingerprinting = !siteAllowlisted && siteShield.blockFingerprinting
                            val cosmeticSelectors = if (effectiveAds) {
                                shieldFilterProvider.getCosmeticSelectorsForSite(hostOrUrl)
                            } else {
                                emptyList()
                            }
                            if (view != null) {
                                CookieManager.getInstance().setAcceptThirdPartyCookies(
                                    view,
                                    siteAllowlisted || !siteShield.blockThirdPartyCookies
                                )
                                documentStartHandler.value = registerDocumentStartShieldScripts(
                                    webView = view,
                                    previousHandler = documentStartHandler.value,
                                    blockAds = effectiveAds,
                                    blockPopups = effectivePopups,
                                    blockBgTabs = effectiveBgTabs,
                                    blockVideoAds = effectiveVideoAds,
                                    blockStrictNetwork = effectiveStrictNetwork,
                                    blockTrackers = effectiveTrackers,
                                    blockFingerprinting = effectiveFingerprinting,
                                    cosmeticSelectors = cosmeticSelectors,
                                    enableAntiAdblock = effectiveAntiAdblock
                                )
                            }
                            view?.evaluateJavascript(
                                buildFlagSyncScript(
                                    blockAds = effectiveAds,
                                    blockPopups = effectivePopups,
                                    blockBgTabs = effectiveBgTabs,
                                    blockVideoAds = effectiveVideoAds,
                                    blockStrictNetwork = effectiveStrictNetwork,
                                    blockTrackers = effectiveTrackers,
                                    blockFingerprinting = effectiveFingerprinting,
                                    enableAntiAdblock = effectiveAntiAdblock
                                ),
                                null
                            )
                            view?.evaluateJavascript(
                                buildAntiAdBlockScriptlet(effectiveAntiAdblock),
                                null
                            )
                            view?.evaluateJavascript(
                                buildAntiPopupScript(
                                    blockPopups = effectivePopups,
                                    blockBgTabs = effectiveBgTabs,
                                    blockVideoAds = effectiveVideoAds,
                                    blockStrictNetwork = effectiveStrictNetwork
                                ),
                                null
                            )
                            view?.evaluateJavascript(
                                buildPrivacyShieldScript(
                                    blockTrackers = effectiveTrackers,
                                    blockFingerprinting = effectiveFingerprinting
                                ),
                                null
                            )
                            view?.evaluateJavascript(
                                buildVideoPlayAdBlockerScript(effectiveVideoAds),
                                null
                            )
                            view?.evaluateJavascript(
                                buildCosmeticAdBlockScript(effectiveAds, cosmeticSelectors),
                                null
                            )
                            view?.evaluateJavascript(buildStreamSnifferInterceptorScript(), null)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (!isIncognito) {
                                runCatching { CookieManager.getInstance().flush() }
                            }
                            controller.syncNavigationFlags()
                            val hostOrUrl = pageState.currentHost ?: url
                            val siteAllowlisted = shieldFilterProvider.isHostAllowlisted(hostOrUrl)
                            val siteShield = shieldFilterProvider.getEffectiveConfigForSite(hostOrUrl)
                            val effectiveAds = !siteAllowlisted && siteShield.blockAds
                            val effectiveAntiAdblock = !siteAllowlisted && siteShield.enableAntiAdblockDefuser
                            val effectivePopups = !siteAllowlisted && siteShield.blockPopups
                            val effectiveBgTabs = !siteAllowlisted && siteShield.blockBackgroundTabs
                            val effectiveVideoAds = !siteAllowlisted && siteShield.blockVideoPlayAds
                            val effectiveStrictNetwork = !siteAllowlisted && siteShield.blockStrictNetwork
                            val effectiveTrackers = !siteAllowlisted && siteShield.blockTrackers
                            val effectiveFingerprinting = !siteAllowlisted && siteShield.blockFingerprinting
                            val cosmeticSelectors = if (effectiveAds) {
                                shieldFilterProvider.getCosmeticSelectorsForSite(hostOrUrl)
                            } else {
                                emptyList()
                            }
                            view?.evaluateJavascript(buildBridgeShimScript(), null)
                            view?.evaluateJavascript(
                                buildAntiAdBlockScriptlet(effectiveAntiAdblock),
                                null
                            )
                            view?.evaluateJavascript(
                                buildAntiPopupScript(
                                    blockPopups = effectivePopups,
                                    blockBgTabs = effectiveBgTabs,
                                    blockVideoAds = effectiveVideoAds,
                                    blockStrictNetwork = effectiveStrictNetwork
                                ),
                                null
                            )
                            view?.evaluateJavascript(
                                buildPrivacyShieldScript(
                                    blockTrackers = effectiveTrackers,
                                    blockFingerprinting = effectiveFingerprinting
                                ),
                                null
                            )
                            view?.evaluateJavascript(
                                buildVideoPlayAdBlockerScript(effectiveVideoAds),
                                null
                            )
                            view?.evaluateJavascript(
                                buildCosmeticAdBlockScript(effectiveAds, cosmeticSelectors),
                                null
                            )
                            view?.evaluateJavascript(buildSpaObserverScript(), null)
                            view?.evaluateJavascript(buildSocialPostObserverScript(), null)
                            view?.evaluateJavascript(buildStreamSnifferInterceptorScript(), null)
                            view?.evaluateJavascript(buildPassiveMediaObserverScript(), null)
                            view?.evaluateJavascript(
                                buildInternalVideoPlayerScript(useInternalVideoPlayer),
                                null
                            )
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: android.webkit.WebResourceError?
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                val classification = if (error?.errorCode == -6) {
                                    "conexión remota rechazada"
                                } else {
                                    "error de carga WebView"
                                }
                                DiagnosticLogger.record(
                                    "WebView",
                                    "$classification (${error?.errorCode ?: -1}); detalle omitido por privacidad"
                                )
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?
                        ) {
                            super.onReceivedHttpError(view, request, errorResponse)
                            if (request?.isForMainFrame == true && errorResponse != null) {
                                onHttpErrorReceived(errorResponse.statusCode, request.url.toString())
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            val didCrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                detail?.didCrash() == true
                            DiagnosticLogger.record(
                                "WebView",
                                "El proceso de renderizado terminó (crash=$didCrash)"
                            )
                            onHideCustomViewCallback()
                            jsBridge.clearPendingBlobs()
                            pendingTempCleanups.toList().forEach { cleanup -> runCatching { cleanup() } }
                            pendingTempCleanups.clear()
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                runCatching { documentStartHandler.value?.remove() }
                            }
                            documentStartHandler.value = null
                            runCatching {
                                view?.stopLoading()
                                view?.let(::removePlexohMessageListener)
                                (view?.parent as? ViewGroup)?.removeView(view)
                                view?.destroy()
                            }
                            if (controller.webView === view) {
                                controller.webView = null
                            }

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastRenderCrashAtMillis.value
                            lastRenderCrashAtMillis.value = now
                            val canAutoRecover = elapsed >= 10_000L
                            onRenderProcessCrashed(!canAutoRecover)
                            if (canAutoRecover) {
                                mainHandler.post {
                                    isCrashRecovering.value = true
                                    webViewRecreateNonce += 1
                                }
                            }
                            return true
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView?,
                            url: String?,
                            isReload: Boolean
                        ) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            controller.syncNavigationFlags()
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString() ?: return null
                            val scheme = request.url.scheme?.lowercase()
                            if (scheme != "http" && scheme != "https") {
                                return null
                            }

                            val requestRefererUrl = request.requestHeaders?.entries
                                ?.firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                                ?.value
                            // shouldInterceptRequest runs off the UI thread: never read WebView properties here.
                            val requestPageUrl = resolveRequestPageUrl(
                                refererUrl = requestRefererUrl,
                                trackedPageUrl = null,
                                fallbackPageUrl = pageState.currentUrl
                            )
                            val pageHost = DomainUtils.extractHost(requestPageUrl)
                                ?: pageState.currentHost
                            val reqHost = DomainUtils.extractHost(reqUrl)
                            val isThirdParty = pageHost != null && reqHost != null &&
                                DomainUtils.registrableDomain(pageHost) != DomainUtils.registrableDomain(reqHost)
                            val siteAllowlisted = shieldFilterProvider.isHostAllowlisted(pageHost)
                            val acceptHeader = request.requestHeaders?.entries
                                ?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }
                                ?.value?.lowercase().orEmpty()
                            val secFetchDest = request.requestHeaders?.entries
                                ?.firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }
                                ?.value?.lowercase().orEmpty()
                            val secFetchMode = request.requestHeaders?.entries
                                ?.firstOrNull { it.key.equals("Sec-Fetch-Mode", ignoreCase = true) }
                                ?.value?.lowercase().orEmpty()
                            val xRequestedWith = request.requestHeaders?.entries
                                ?.firstOrNull { it.key.equals("X-Requested-With", ignoreCase = true) }
                                ?.value?.lowercase().orEmpty()
                            val reqPathLower = request.url.encodedPath?.lowercase().orEmpty()
                            val expectsJson = acceptHeader.contains("application/json") ||
                                acceptHeader.contains("+json") ||
                                reqPathLower.endsWith(".json")
                            val isIframeSubdocument = secFetchDest == "iframe" ||
                                secFetchDest == "frame" ||
                                secFetchDest == "fencedframe"
                            val isXhrOrFetch = secFetchDest == "empty" ||
                                secFetchMode == "cors" ||
                                secFetchMode == "same-origin" ||
                                xRequestedWith == "xmlhttprequest"
                            val resourceType = when {
                                isIframeSubdocument -> ShieldResourceType.SUBDOCUMENT
                                secFetchDest == "script" || reqPathLower.endsWith(".js") || reqPathLower.endsWith(".mjs") ->
                                    ShieldResourceType.SCRIPT
                                secFetchDest == "style" || reqPathLower.endsWith(".css") ->
                                    ShieldResourceType.STYLESHEET
                                secFetchDest == "font" ||
                                    reqPathLower.endsWith(".woff") ||
                                    reqPathLower.endsWith(".woff2") ||
                                    reqPathLower.endsWith(".ttf") ||
                                    reqPathLower.endsWith(".otf") ||
                                    reqPathLower.endsWith(".eot") ->
                                    ShieldResourceType.FONT
                                secFetchDest == "video" || secFetchDest == "audio" || isMediaAssetForShieldProtection(reqPathLower) ->
                                    ShieldResourceType.MEDIA
                                secFetchDest == "image" ||
                                    reqPathLower.endsWith(".png") ||
                                    reqPathLower.endsWith(".jpg") ||
                                    reqPathLower.endsWith(".jpeg") ||
                                    reqPathLower.endsWith(".gif") ||
                                    reqPathLower.endsWith(".webp") ||
                                    reqPathLower.endsWith(".svg") ||
                                    reqPathLower.endsWith(".avif") ->
                                    ShieldResourceType.IMAGE
                                isXhrOrFetch -> ShieldResourceType.XMLHTTPREQUEST
                                else -> ShieldResourceType.OTHER
                            }
                            val isStreamingMediaAsset = resourceType == ShieldResourceType.MEDIA ||
                                isMediaAssetForShieldProtection(reqPathLower)
                            val isSameSiteApiOrJson = !isThirdParty && (expectsJson || isXhrOrFetch || reqPathLower.contains("/api/"))

                            val siteShield = shieldFilterProvider.getEffectiveConfigForSite(pageHost)
                            val isExternalFetchOrXhr = isThirdParty && (isXhrOrFetch || expectsJson)
                            val bypassExternalFetchXhr = isExternalFetchOrXhr && !siteShield.blockStrictNetwork

                            if (!request.isForMainFrame && !siteAllowlisted && !isSameSiteApiOrJson && !bypassExternalFetchXhr) {
                                // 1. VIDEO-PLAY AD-BLOCK (per-page toggleable)
                                if (siteShield.blockVideoPlayAds) {
                                    val videoAdEvaluation = shieldFilterProvider.evaluateVideoAdRequest(
                                        url = reqUrl,
                                        pageHost = pageHost,
                                        isThirdParty = isThirdParty
                                    )
                                    if (videoAdEvaluation.shouldBlock) {
                                        shieldFilterProvider.recordBlockedEvent(BlockReason.VIDEO_AD, reqUrl)
                                        val lowerReq = reqUrl.lowercase()
                                        val isVastOrXml = lowerReq.contains("vast") ||
                                            lowerReq.contains("vmap") ||
                                            lowerReq.endsWith(".xml")
                                        return buildBlockedResponse(
                                            resourceType = resourceType,
                                            expectsJson = expectsJson,
                                            isIframeSubdocument = isIframeSubdocument,
                                            isVastOrXml = isVastOrXml
                                        )
                                    }
                                }

                                if (!isStreamingMediaAsset) {
                                    // 2. AD-BLOCK (includes $third-party, $script, $image, $subdocument, $xmlhttprequest)
                                    if (siteShield.blockAds) {
                                        val evaluation = shieldFilterProvider.evaluateRequest(
                                            url = reqUrl,
                                            pageHost = pageHost,
                                            isThirdParty = isThirdParty,
                                            resourceType = resourceType
                                        )
                                        val blockAdIframe = !evaluation.shouldBlock &&
                                            isIframeSubdocument &&
                                            isThirdParty &&
                                            isLikelyAdIframeUrl(reqUrl, reqPathLower)
                                        if (evaluation.shouldBlock || blockAdIframe) {
                                            val recordedReason = if (isExternalFetchOrXhr) {
                                                BlockReason.STRICT_NETWORK
                                            } else {
                                                evaluation.reason.takeIf { it != BlockReason.ALLOWED } ?: BlockReason.AD_HOST
                                            }
                                            shieldFilterProvider.recordBlockedEvent(recordedReason, reqUrl)
                                            return buildBlockedResponse(
                                                resourceType = resourceType,
                                                expectsJson = expectsJson,
                                                isIframeSubdocument = isIframeSubdocument,
                                                isVastOrXml = false
                                            )
                                        }
                                    }

                                    // 3. TRACKER BLOCKER & STRICT NETWORK FETCH/XHR
                                    if (siteShield.blockTrackers) {
                                        val trackerEvaluation = shieldFilterProvider.evaluateTrackerRequest(
                                            url = reqUrl,
                                            pageHost = pageHost,
                                            isThirdParty = isThirdParty
                                        )
                                        if (trackerEvaluation.shouldBlock) {
                                            val recordedReason = if (isExternalFetchOrXhr) {
                                                BlockReason.STRICT_NETWORK
                                            } else {
                                                BlockReason.TRACKER
                                            }
                                            shieldFilterProvider.recordBlockedEvent(recordedReason, reqUrl)
                                            return buildBlockedResponse(
                                                resourceType = resourceType,
                                                expectsJson = expectsJson,
                                                isIframeSubdocument = isIframeSubdocument,
                                                isVastOrXml = false
                                            )
                                        }
                                    }

                                    if (isExternalFetchOrXhr &&
                                        siteShield.blockStrictNetwork &&
                                        !isSocialInternalCdn(reqUrl, requestPageUrl) &&
                                        isStrictExternalFetchOrXhr(reqUrl, reqPathLower)
                                    ) {
                                        shieldFilterProvider.recordBlockedEvent(BlockReason.STRICT_NETWORK, reqUrl)
                                        return buildBlockedResponse(
                                            resourceType = resourceType,
                                            expectsJson = expectsJson,
                                            isIframeSubdocument = isIframeSubdocument,
                                            isVastOrXml = false
                                        )
                                    }

                                    // 4. ADGUARD DNS-OVER-HTTPS (DoH) THIRD-PARTY HOST CHECK
                                    if (siteShield.dohMode == ShieldDohMode.ADGUARD_DOH &&
                                        isThirdParty &&
                                        shieldFilterProvider.isHostBlockedByDoh(reqHost, pageHost, isThirdParty)
                                    ) {
                                        shieldFilterProvider.recordBlockedEvent(BlockReason.AD_HOST, reqUrl)
                                        return buildBlockedResponse(
                                            resourceType = resourceType,
                                            expectsJson = expectsJson,
                                            isIframeSubdocument = isIframeSubdocument,
                                            isVastOrXml = false
                                        )
                                    }
                                }
                            }

                            // 4. Pre-filter static assets & media segments before CookieManager IPC & Sniffer
                            val reqPath = request.url.encodedPath?.lowercase().orEmpty()
                            if (isStaticAssetPath(reqPath) ||
                                shouldSkipSnifferSegmentInWebView(reqUrl, reqPath, pageState) ||
                                isLikelyUiImageAsset(reqUrl, reqPath) ||
                                isSocialInternalCdn(reqUrl, requestPageUrl)
                            ) {
                                return super.shouldInterceptRequest(view, request)
                            }

                            // 5. STREAM SNIFFER (Parallel, enriched with Referer, Origin, User-Agent, and Cookie)
                            val enrichedHeaders = LinkedHashMap<String, String>()
                            request.requestHeaders?.forEach { (k, v) ->
                                val lower = k.lowercase()
                                val isVolatile = lower == "range" || lower == "host" ||
                                    lower == "content-length" || lower == "connection" ||
                                    lower == "accept-encoding" || lower == "transfer-encoding" ||
                                    lower == "upgrade-insecure-requests" || lower == "priority" ||
                                    lower.startsWith("if-") || lower.startsWith("sec-")
                                if (!isVolatile && v.isNotBlank()) {
                                    enrichedHeaders[k] = v
                                }
                            }
                            requestPageUrl?.takeIf { it.isNotBlank() && it != "about:blank" }?.let { ref ->
                                if (enrichedHeaders.keys.none { it.equals("Referer", ignoreCase = true) }) {
                                    enrichedHeaders["Referer"] = ref
                                }
                                if (enrichedHeaders.keys.none { it.equals("Origin", ignoreCase = true) }) {
                                    runCatching { java.net.URI(ref) }.getOrNull()?.let { uri ->
                                        if (!uri.scheme.isNullOrBlank() && !uri.authority.isNullOrBlank()) {
                                            enrichedHeaders["Origin"] = "${uri.scheme}://${uri.authority}"
                                        }
                                    }
                                }
                            }
                            pageState.currentUserAgent?.takeIf { it.isNotBlank() }?.let { ua ->
                                if (enrichedHeaders.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                                    enrichedHeaders["User-Agent"] = ua
                                }
                            }
                            try {
                                CookieManager.getInstance().getCookie(reqUrl)
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { cookie ->
                                        if (enrichedHeaders.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                                            enrichedHeaders["Cookie"] = cookie
                                        }
                                    }
                            } catch (_: SecurityException) {
                                // Ignore cookie access errors on restricted origins
                            }

                            streamSnifferEngine.inspectNetworkRequest(
                                url = reqUrl,
                                mimeType = enrichedHeaders["Content-Type"]
                                    ?: enrichedHeaders["content-type"],
                                headers = enrichedHeaders,
                                sourceTitle = pageState.currentTitle
                            )

                            return super.shouldInterceptRequest(view, request)
                        }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val req = request ?: return false
                        if (!req.isForMainFrame) return false

                        val nextUrl = req.url.toString()
                        val scheme = req.url.scheme?.lowercase().orEmpty()
                        if (scheme == "http" || scheme == "https") {
                            val webContext = view?.context ?: controller.webView?.context ?: return false
                            val desiredUserAgent = resolveUserAgent(
                                userAgentMode,
                                WebSettings.getDefaultUserAgent(webContext),
                                nextUrl
                            )
                            if (view?.settings?.userAgentString != desiredUserAgent) {
                                view?.settings?.userAgentString = desiredUserAgent
                                pageState.currentUserAgent = desiredUserAgent
                            }
                        }

                        val siteSourceUrl = pageState.currentUrl ?: pageState.currentHost
                        if (shieldFilterProvider.consumeTemporaryRedirectIfAllowed(nextUrl) ||
                            shieldFilterProvider.isPersistentRedirectAllowed(siteSourceUrl, nextUrl)
                        ) {
                            return false
                        }

                        val pendingBar = controller.pendingUserUrl
                        if (pendingBar != null &&
                            DomainUtils.extractHost(pendingBar) == DomainUtils.extractHost(nextUrl)
                        ) {
                            return false
                        }

                        val siteShield = shieldFilterProvider.getEffectiveConfigForSite(pageState.currentHost ?: pageState.currentUrl)

                        if (scheme != "http" && scheme != "https" && scheme != "about") {
                            if (siteShield.blockClickRedirects) {
                                shieldFilterProvider.recordBlockedEvent(BlockReason.CLICK_REDIRECT, nextUrl)
                                onShieldBlockedNotice(BlockReason.CLICK_REDIRECT, nextUrl)
                                return true
                            }
                            try {
                                val intent = if (scheme == "intent") {
                                    Intent.parseUri(nextUrl, Intent.URI_INTENT_SCHEME)
                                } else {
                                    Intent(Intent.ACTION_VIEW, req.url)
                                }
                                view?.context?.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                // Ignore unhandled external schemes
                            } catch (_: URISyntaxException) {
                                // Ignore malformed intent URIs
                            }
                            return true
                        }

                        if (siteShield.blockClickRedirects) {
                            val currentRoot = DomainUtils.registrableDomain(pageState.currentHost)
                            val targetRoot = DomainUtils.registrableDomain(DomainUtils.extractHost(nextUrl))
                            val isCrossDomain = currentRoot != null && targetRoot != null && currentRoot != targetRoot
                            val matchesBlacklist = shieldFilterProvider.evaluateRedirect(
                                sourceUrl = pageState.currentUrl.orEmpty(),
                                targetUrl = nextUrl,
                                hasUserGesture = req.hasGesture()
                            )

                            if (matchesBlacklist || (isCrossDomain && (req.isRedirect || !req.hasGesture()))) {
                                shieldFilterProvider.recordBlockedEvent(BlockReason.CLICK_REDIRECT, nextUrl)
                                onShieldBlockedNotice(BlockReason.CLICK_REDIRECT, nextUrl)
                                return true
                            }
                        }

                        return false
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgressChanged(newProgress)
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        pageState.currentTitle = title
                        onTitleChanged(title.orEmpty())
                    }

                    override fun onShowCustomView(
                        customView: View?,
                        callback: CustomViewCallback?
                    ) {
                        if (customView == null || callback == null) {
                            callback?.onCustomViewHidden()
                            return
                        }
                        onShowCustomViewCallback(customView, callback)
                    }

                    override fun onHideCustomView() {
                        onHideCustomViewCallback()
                    }

                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?
                    ): Boolean {
                        if (resultMsg == null) return false

                        val ctx = view?.context ?: return false
                        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                        var tempDestroyed = false
                        // shouldInterceptRequest runs on a resource thread; keep popup navigation state thread-safe.
                        val popupPageUrl = AtomicReference<String?>(null)
                        lateinit var tempWebView: WebView
                        lateinit var timeoutRunnable: Runnable
                        lateinit var cleanup: () -> Unit
                        cleanup = {
                            if (!tempDestroyed) {
                                tempDestroyed = true
                                tempWebView.removeCallbacks(timeoutRunnable)
                                pendingTempCleanups.remove(cleanup)
                                runCatching {
                                    tempWebView.stopLoading()
                                    removePlexohMessageListener(tempWebView)
                                    tempWebView.destroy()
                                }
                            }
                        }
                        timeoutRunnable = Runnable { cleanup() }
                        tempWebView = WebView(ctx).apply {
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                            settings.javaScriptEnabled = true
                            // Popup documents are web content too; keep local app files/providers inaccessible.
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            view.settings.userAgentString?.let { settings.userAgentString = it }
                            setDownloadListener { rawUrl, userAgent, contentDisposition, mimeType, _ ->
                                dispatchWebViewDownload(
                                    hostWebView = this,
                                    rawUrl = rawUrl,
                                    userAgent = userAgent,
                                    contentDisposition = contentDisposition,
                                    mimeType = mimeType
                                )
                                // A blob URL belongs to this popup's document. Keep its
                                // WebView alive while the JS bridge transfers the payload;
                                // the bounded timeout below remains the final cleanup guard.
                                if (!rawUrl.orEmpty().startsWith("blob:", ignoreCase = true)) {
                                    cleanup()
                                }
                            }
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                                runCatching {
                                    WebViewCompat.addWebMessageListener(
                                        this,
                                        "PlexohNativeBridge",
                                        PLEXOH_WEB_MESSAGE_ORIGIN_RULES
                                    ) { popupWebView, message, sourceOrigin, isMainFrame, replyProxy ->
                                        jsBridge.dispatchMessage(
                                            message.data.orEmpty(),
                                            sourceOrigin,
                                            isMainFrame,
                                            replyProxy,
                                            pageUrl = popupWebView.url,
                                            popupContext = true,
                                            onBlobTransferActivity = {
                                                popupWebView.post {
                                                    if (!tempDestroyed) {
                                                        popupWebView.removeCallbacks(timeoutRunnable)
                                                        popupWebView.postDelayed(timeoutRunnable, 30_000L)
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }.onFailure {
                                    DiagnosticLogger.record(
                                        "WebViewBridge",
                                        "No se pudo registrar el canal seguro en ventana emergente"
                                    )
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    wv: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val req = request ?: return null
                                    val requestUrl = req.url.toString()
                                    val scheme = req.url.scheme?.lowercase()
                                    if (scheme != "http" && scheme != "https") return null

                                    // Apply native Shield network rules to popup subresources too.
                                    // Keep main-frame navigation under shouldOverrideUrlLoading.
                                    if (req.isForMainFrame) return null
                                    val referer = req.requestHeaders.entries
                                        .firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                                        ?.value
                                    val documentUrl = resolveRequestPageUrl(
                                        refererUrl = referer,
                                        trackedPageUrl = popupPageUrl.get(),
                                        fallbackPageUrl = null
                                    )
                                    val pageHost = DomainUtils.extractHost(documentUrl)
                                    val requestHost = DomainUtils.extractHost(requestUrl)
                                    val isThirdParty = pageHost != null && requestHost != null &&
                                        DomainUtils.registrableDomain(pageHost) !=
                                        DomainUtils.registrableDomain(requestHost)
                                    val allowlisted = shieldFilterProvider.isHostAllowlisted(pageHost)
                                    if (allowlisted) return null

                                    val headers = req.requestHeaders
                                    fun header(name: String) = headers.entries
                                        .firstOrNull { it.key.equals(name, ignoreCase = true) }
                                        ?.value.orEmpty().lowercase()
                                    val path = req.url.encodedPath?.lowercase().orEmpty()
                                    val accept = header("Accept")
                                    val destination = header("Sec-Fetch-Dest")
                                    val mode = header("Sec-Fetch-Mode")
                                    val xhrHeader = header("X-Requested-With")
                                    val expectsJson = accept.contains("application/json") ||
                                        accept.contains("+json") || path.endsWith(".json")
                                    val iframe = destination in setOf("iframe", "frame", "fencedframe")
                                    val xhr = destination == "empty" || mode == "cors" ||
                                        mode == "same-origin" || xhrHeader == "xmlhttprequest"
                                    val resourceType = when {
                                        iframe -> ShieldResourceType.SUBDOCUMENT
                                        destination == "script" || path.endsWith(".js") || path.endsWith(".mjs") ->
                                            ShieldResourceType.SCRIPT
                                        destination == "style" || path.endsWith(".css") ->
                                            ShieldResourceType.STYLESHEET
                                        destination == "font" || listOf(".woff", ".woff2", ".ttf", ".otf", ".eot").any(path::endsWith) ->
                                            ShieldResourceType.FONT
                                        destination == "image" || listOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".avif").any(path::endsWith) ->
                                            ShieldResourceType.IMAGE
                                        destination == "audio" || destination == "video" || isMediaAssetForShieldProtection(path) ->
                                            ShieldResourceType.MEDIA
                                        xhr -> ShieldResourceType.XMLHTTPREQUEST
                                        else -> ShieldResourceType.OTHER
                                    }
                                    val streamingMedia = resourceType == ShieldResourceType.MEDIA ||
                                        isMediaAssetForShieldProtection(path)
                                    val sameSiteApiOrJson = !isThirdParty &&
                                        (expectsJson || xhr || path.contains("/api/"))
                                    val shield = shieldFilterProvider.getEffectiveConfigForSite(pageHost)
                                    val externalFetch = isThirdParty && (xhr || expectsJson)
                                    val bypassExternalFetch = externalFetch && !shield.blockStrictNetwork

                                    if (!sameSiteApiOrJson && !bypassExternalFetch) {
                                        if (shield.blockVideoPlayAds) {
                                            val evaluation = shieldFilterProvider.evaluateVideoAdRequest(
                                                url = requestUrl,
                                                pageHost = pageHost,
                                                isThirdParty = isThirdParty
                                            )
                                            if (evaluation.shouldBlock) {
                                                shieldFilterProvider.recordBlockedEvent(BlockReason.VIDEO_AD, requestUrl)
                                                val lowerUrl = requestUrl.lowercase()
                                                return buildBlockedResponse(
                                                    resourceType = resourceType,
                                                    expectsJson = expectsJson,
                                                    isIframeSubdocument = iframe,
                                                    isVastOrXml = lowerUrl.contains("vast") ||
                                                        lowerUrl.contains("vmap") || lowerUrl.endsWith(".xml")
                                                )
                                            }
                                        }
                                        if (!streamingMedia && shield.blockAds) {
                                            val evaluation = shieldFilterProvider.evaluateRequest(
                                                url = requestUrl,
                                                pageHost = pageHost,
                                                isThirdParty = isThirdParty,
                                                resourceType = resourceType
                                            )
                                            val adIframe = !evaluation.shouldBlock && iframe && isThirdParty &&
                                                isLikelyAdIframeUrl(requestUrl, path)
                                            if (evaluation.shouldBlock || adIframe) {
                                                shieldFilterProvider.recordBlockedEvent(
                                                    if (externalFetch) BlockReason.STRICT_NETWORK
                                                    else evaluation.reason.takeIf { it != BlockReason.ALLOWED }
                                                        ?: BlockReason.AD_HOST,
                                                    requestUrl
                                                )
                                                return buildBlockedResponse(
                                                    resourceType = resourceType,
                                                    expectsJson = expectsJson,
                                                    isIframeSubdocument = iframe,
                                                    isVastOrXml = false
                                                )
                                            }
                                        }
                                        if (!streamingMedia && shield.blockTrackers) {
                                            val evaluation = shieldFilterProvider.evaluateTrackerRequest(
                                                url = requestUrl,
                                                pageHost = pageHost,
                                                isThirdParty = isThirdParty
                                            )
                                            if (evaluation.shouldBlock) {
                                                shieldFilterProvider.recordBlockedEvent(
                                                    if (externalFetch) BlockReason.STRICT_NETWORK else BlockReason.TRACKER,
                                                    requestUrl
                                                )
                                                return buildBlockedResponse(
                                                    resourceType = resourceType,
                                                    expectsJson = expectsJson,
                                                    isIframeSubdocument = iframe,
                                                    isVastOrXml = false
                                                )
                                            }
                                        }
                                        if (!streamingMedia && externalFetch && shield.blockStrictNetwork &&
                                            !isSocialInternalCdn(requestUrl, documentUrl) &&
                                            isStrictExternalFetchOrXhr(requestUrl, path)
                                        ) {
                                            shieldFilterProvider.recordBlockedEvent(BlockReason.STRICT_NETWORK, requestUrl)
                                            return buildBlockedResponse(
                                                resourceType = resourceType,
                                                expectsJson = expectsJson,
                                                isIframeSubdocument = iframe,
                                                isVastOrXml = false
                                            )
                                        }
                                        if (!streamingMedia && shield.dohMode == ShieldDohMode.ADGUARD_DOH &&
                                            isThirdParty &&
                                            shieldFilterProvider.isHostBlockedByDoh(requestHost, pageHost, isThirdParty)
                                        ) {
                                            shieldFilterProvider.recordBlockedEvent(BlockReason.AD_HOST, requestUrl)
                                            return buildBlockedResponse(
                                                resourceType = resourceType,
                                                expectsJson = expectsJson,
                                                isIframeSubdocument = iframe,
                                                isVastOrXml = false
                                            )
                                        }
                                    }
                                    return null
                                }

                                override fun onPageStarted(wv: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(wv, url, favicon)
                                    popupPageUrl.set(url?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) })
                                }

                                override fun onPageFinished(wv: WebView?, url: String?) {
                                    super.onPageFinished(wv, url)
                                    popupPageUrl.set(url?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) })
                                    // Keep popup documents under the same DOM-level shield.
                                    // The native bridge still performs exact origin validation.
                                    wv?.evaluateJavascript(buildBridgeShimScript(), null)
                                    val popupHost = DomainUtils.extractHost(url)
                                    val popupAllowlisted = shieldFilterProvider.isHostAllowlisted(popupHost)
                                    val popupShield = shieldFilterProvider.getEffectiveConfigForSite(popupHost)
                                    val popupAds = !popupAllowlisted && popupShield.blockAds
                                    val popupPopups = !popupAllowlisted && popupShield.blockPopups
                                    val popupBackgroundTabs = !popupAllowlisted && popupShield.blockBackgroundTabs
                                    val popupVideoAds = !popupAllowlisted && popupShield.blockVideoPlayAds
                                    val popupStrictNetwork = !popupAllowlisted && popupShield.blockStrictNetwork
                                    val popupTrackers = !popupAllowlisted && popupShield.blockTrackers
                                    val popupFingerprinting = !popupAllowlisted && popupShield.blockFingerprinting
                                    val popupAntiAdblock = !popupAllowlisted && popupShield.enableAntiAdblockDefuser
                                    val popupSelectors = if (popupAds) {
                                        shieldFilterProvider.getCosmeticSelectorsForSite(popupHost)
                                    } else {
                                        emptyList()
                                    }
                                    wv?.evaluateJavascript(
                                        buildFlagSyncScript(
                                            blockAds = popupAds,
                                            blockPopups = popupPopups,
                                            blockBgTabs = popupBackgroundTabs,
                                            blockVideoAds = popupVideoAds,
                                            blockStrictNetwork = popupStrictNetwork,
                                            blockTrackers = popupTrackers,
                                            blockFingerprinting = popupFingerprinting,
                                            enableAntiAdblock = popupAntiAdblock
                                        ),
                                        null
                                    )
                                    wv?.evaluateJavascript(buildAntiAdBlockScriptlet(popupAntiAdblock), null)
                                    wv?.evaluateJavascript(
                                        buildAntiPopupScript(
                                            blockPopups = popupPopups,
                                            blockBgTabs = popupBackgroundTabs,
                                            blockVideoAds = popupVideoAds,
                                            blockStrictNetwork = popupStrictNetwork
                                        ),
                                        null
                                    )
                                    wv?.evaluateJavascript(
                                        buildPrivacyShieldScript(
                                            blockTrackers = popupTrackers,
                                            blockFingerprinting = popupFingerprinting
                                        ),
                                        null
                                    )
                                    wv?.evaluateJavascript(buildVideoPlayAdBlockerScript(popupVideoAds), null)
                                    wv?.evaluateJavascript(buildCosmeticAdBlockScript(popupAds, popupSelectors), null)
                                }
                                override fun shouldOverrideUrlLoading(
                                    wv: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val urlToOpen = request?.url?.toString()?.trim().orEmpty()
                                    if (urlToOpen.isBlank()) {
                                        cleanup()
                                        return true
                                    }

                                    // Keep popup redirect decisions bound to the popup's own document.
                                    // The main tab may already be navigating on an unrelated origin.
                                    val hostOrUrl = resolveRequestPageUrl(
                                        refererUrl = popupPageUrl.get(),
                                        trackedPageUrl = null,
                                        fallbackPageUrl = null
                                    )
                                    val popupPageHost = DomainUtils.extractHost(hostOrUrl)
                                    val siteAllowlisted = shieldFilterProvider.isHostAllowlisted(popupPageHost)
                                    val redirectPersistentlyAllowed =
                                        shieldFilterProvider.consumeTemporaryRedirectIfAllowed(urlToOpen) ||
                                            shieldFilterProvider.isPersistentRedirectAllowed(hostOrUrl, urlToOpen)
                                    val siteShield = shieldFilterProvider.getEffectiveConfigForSite(hostOrUrl)
                                    val targetScheme = request?.url?.scheme?.lowercase().orEmpty()
                                    val isBlankWindow = urlToOpen.equals("about:blank", ignoreCase = true)
                                    val isSameOriginOrLocal = isSameSiteOrLocalUrl(urlToOpen, popupPageHost)
                                    val isDirectDownload = targetScheme == "blob" ||
                                        targetScheme == "data" ||
                                        isLikelyDownloadTarget(urlToOpen)

                                    if (isBlankWindow &&
                                        !siteAllowlisted &&
                                        (siteShield.blockPopups || siteShield.blockStrictNetwork || siteShield.blockBackgroundTabs)
                                    ) {
                                        val reason = if (isUserGesture) BlockReason.POPUP else BlockReason.BACKGROUND_TAB
                                        shieldFilterProvider.recordBlockedEvent(reason, urlToOpen)
                                        onShieldBlockedNotice(reason, urlToOpen)
                                        cleanup()
                                        return true
                                    }

                                    if (!siteAllowlisted &&
                                        !redirectPersistentlyAllowed &&
                                        isSameOriginOrLocal &&
                                        !isDirectDownload
                                    ) {
                                        val isBlockableSameOrigin =
                                            (siteShield.blockStrictNetwork && !isUserGesture) ||
                                                (!isUserGesture && (siteShield.blockPopups || siteShield.blockBackgroundTabs)) ||
                                                shieldFilterProvider.evaluateRedirect(
                                                    sourceUrl = hostOrUrl.orEmpty(),
                                                    targetUrl = urlToOpen,
                                                    hasUserGesture = isUserGesture
                                                )
                                        if (isBlockableSameOrigin) {
                                            val reason = when {
                                                siteShield.blockStrictNetwork && !isUserGesture -> BlockReason.STRICT_NETWORK
                                                isUserGesture -> BlockReason.POPUP
                                                else -> BlockReason.BACKGROUND_TAB
                                            }
                                            shieldFilterProvider.recordBlockedEvent(reason, urlToOpen)
                                            onShieldBlockedNotice(reason, urlToOpen)
                                            cleanup()
                                            return true
                                        }
                                    }

                                    if (!siteAllowlisted &&
                                        !redirectPersistentlyAllowed &&
                                        !isSameOriginOrLocal &&
                                        !isDirectDownload &&
                                        (siteShield.blockPopups || (!isUserGesture && siteShield.blockBackgroundTabs))
                                    ) {
                                        val reason = if (isUserGesture) BlockReason.POPUP else BlockReason.BACKGROUND_TAB
                                        shieldFilterProvider.recordBlockedEvent(reason, urlToOpen)
                                        onShieldBlockedNotice(reason, urlToOpen)
                                        cleanup()
                                        return true
                                    }

                                    if (isDirectDownload) {
                                        dispatchWebViewDownload(
                                            hostWebView = wv ?: tempWebView,
                                            rawUrl = urlToOpen,
                                            userAgent = wv?.settings?.userAgentString ?: pageState.currentUserAgent,
                                            contentDisposition = null,
                                            mimeType = null
                                        )
                                    } else {
                                        onOpenUrlInNewTab(urlToOpen)
                                    }
                                    // Blob data must be read in the WebView that owns its
                                    // origin. Keep that temporary document briefly for the
                                    // bridge transfer; ordinary links still clean up at once.
                                    if (targetScheme != "blob") cleanup()
                                    return true
                                }
                            }
                        }
                        // Ensure window.close() releases the temporary popup immediately.
                        // The timeout remains a fallback for pages that never close themselves.
                        tempWebView.webChromeClient = object : WebChromeClient() {
                            override fun onCloseWindow(window: WebView?) {
                                if (window == null || window === tempWebView) cleanup()
                            }
                        }
                        pendingTempCleanups.add(cleanup)
                        tempWebView.postDelayed(timeoutRunnable, 30_000L)
                        transport.webView = tempWebView
                        resultMsg.sendToTarget()
                        return true
                    }
                }

                controller.webView = this
                val recoverUrl = if (isCrashRecovering.value) {
                    isCrashRecovering.value = false
                    pageState.currentUrl?.takeIf { it.startsWith("http", true) } ?: targetUrl
                } else {
                    null
                }
                if (existingWebView != null && recoverUrl == null) {
                    // This is the same live page returning from another app screen.
                    // Do not restore a Bundle or call loadUrl: both can reload it.
                    pageState.currentUrl = url?.takeIf { it.startsWith("http", true) }
                    pageState.currentHost = pageState.currentUrl?.let(DomainUtils::extractHost)
                    pageState.currentTitle = title
                    lastHandledNonce.value = loadNonce
                    controller.syncNavigationFlags()
                } else if (recoverUrl != null) {
                    lastHandledNonce.value = loadNonce
                    controller.loadUrl(recoverUrl)
                } else if (savedStateBundle != null && !savedStateBundle.isEmpty) {
                    val restored = runCatching { restoreState(savedStateBundle) }.getOrNull()
                    lastHandledNonce.value = loadNonce
                    if (restored == null && targetUrl.isNotBlank()) {
                        controller.loadUrl(targetUrl)
                    }
                    controller.syncNavigationFlags()
                } else if (targetUrl.isNotBlank()) {
                    lastHandledNonce.value = loadNonce
                    controller.loadUrl(targetUrl)
                }
            }
        }
        )
    }
}

private fun resolveUserAgent(
    mode: UserAgentMode,
    defaultMobileUa: String,
    targetUrl: String? = null
): String = when (mode) {
    UserAgentMode.MOBILE -> if (isYouTubeShortUrl(targetUrl)) {
        defaultMobileUa.replace("; wv", "").replace(" Version/4.0", "")
    } else {
        defaultMobileUa
    }
    UserAgentMode.DESKTOP ->
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
}

private fun isYouTubeShortUrl(url: String?): Boolean =
    url?.contains("youtube.com/shorts/", ignoreCase = true) == true

private fun isStaticAssetPath(path: String): Boolean =
    STATIC_ASSET_EXTENSIONS.any { ext -> path.endsWith(ext) }

private fun isSnifferSkippedSegmentPath(path: String): Boolean =
    SNIFFER_SKIP_EXTENSIONS.any { ext -> path.endsWith(ext) }

private fun shouldSkipSnifferSegmentInWebView(
    url: String,
    pathLower: String,
    pageState: WebPageState
): Boolean {
    if (pathLower.endsWith(".vtt") ||
        pathLower.endsWith(".srt") ||
        pathLower.endsWith(".cmfv") ||
        pathLower.endsWith(".cmfa")
    ) {
        return true
    }
    val fileName = pathLower.substringAfterLast('/')
    val isInitMp4 = fileName.startsWith("init") && pathLower.endsWith(".mp4")
    val isNumberedOrNamedTsSegment = pathLower.endsWith(".ts") &&
        SNIFFER_TS_SEGMENT_NAME_REGEX.containsMatchIn(fileName)
    if (pathLower.endsWith(".m4s") || isInitMp4 || isNumberedOrNamedTsSegment) {
        return !pageState.markSegmentDirOnce(url)
    }
    return false
}

private val SNIFFER_TS_SEGMENT_NAME_REGEX = Regex(
    """^(?:seg|segment|chunk|frag|fragment|part|init|\d+|.*[_-]\d+).*\.ts$""",
    RegexOption.IGNORE_CASE
)

private fun isLikelyUiImageAsset(url: String, path: String): Boolean {
    val isImg = path.endsWith(".jpg") || path.endsWith(".jpeg") ||
        path.endsWith(".png") || path.endsWith(".webp") || path.endsWith(".avif")
    if (!isImg) return false
    val lower = url.lowercase()
    return UI_IMAGE_NOISE_TOKENS.any { lower.contains(it) }
}

private val STATIC_ASSET_EXTENSIONS = listOf(
    ".css", ".js", ".mjs", ".map",
    ".gif", ".svg", ".ico",
    ".woff", ".woff2", ".ttf", ".otf", ".eot"
)

private val SNIFFER_SKIP_EXTENSIONS = listOf(
    ".ts", ".m4s", ".cmfv", ".cmfa", ".vtt", ".srt"
)

private val UI_IMAGE_NOISE_TOKENS = listOf(
    "favicon", "apple-touch-icon", "sprite", "emoji", "twemoji",
    "16x16", "24x24", "32x32", "48x48", "64x64", "96x96",
    "s150x150", "p50x50", "p40x40", "profile_pic", "/avatar",
    "tracking", "analytics", "pixel"
)

private val SPA_INSTAGRAM_PATH_REGEX = Regex("""/(reel|reels|p|tv)/""")
private val SPA_FACEBOOK_PATH_REGEX = Regex("""/(reel|reels|watch|videos|share)/|fb\.watch/""")

private fun isSocialInternalCdn(resourceUrl: String, pageUrl: String?): Boolean {
    val pageHost = runCatching { java.net.URI(pageUrl).host?.lowercase() }.getOrNull().orEmpty()
    val resourceHost = runCatching { java.net.URI(resourceUrl).host?.lowercase() }.getOrNull().orEmpty()
    val isSocialPage = listOf("youtube.com", "youtu.be", "instagram.com", "facebook.com", "fb.watch")
        .any { pageHost == it || pageHost.endsWith(".$it") }
    if (!isSocialPage) return false
    return listOf("googlevideo.com", "fbcdn.net", "cdninstagram.com").any {
        resourceHost == it || resourceHost.endsWith(".$it")
    }
}

private fun isLikelyAdIframeUrl(url: String, pathLower: String): Boolean {
    val lower = url.lowercase(Locale.ROOT)
    return AD_IFRAME_URL_REGEX.containsMatchIn(lower) ||
        pathLower.contains("/adframe") ||
        pathLower.contains("/adbox") ||
        pathLower.contains("/popunder")
}

private fun isStrictExternalFetchOrXhr(url: String, pathLower: String): Boolean {
    if (SNIFFER_SKIP_EXTENSIONS.any { pathLower.endsWith(it) } ||
        pathLower.endsWith(".m3u8") ||
        pathLower.endsWith(".mpd") ||
        pathLower.endsWith(".mp4") ||
        pathLower.endsWith(".webm") ||
        pathLower.endsWith(".mp3") ||
        pathLower.endsWith(".m4a")
    ) {
        return false
    }
    val lower = url.lowercase(Locale.ROOT)
    return STRICT_FETCH_XHR_REGEX.containsMatchIn(lower)
}

private val AD_IFRAME_URL_REGEX = Regex(
    """(?:doubleclick\.net|googlesyndication\.com|popads\.net|popcash\.net|propellerads\.com|exoclick\.com|adsterra\.com|taboola\.com|outbrain\.com|mgid\.com|realsrv\.com|trafficjunky\.net|juicyads\.com|/(?:adframe|adbox|ads|banner|popunder|vast)[/?._-])"""
)

private val STRICT_FETCH_XHR_REGEX = Regex(
    """(?:doubleclick\.net|googlesyndication\.com|google-analytics\.com|googletagmanager\.com|hotjar\.|mixpanel\.com|segment\.(?:io|com)|amplitude\.com|clarity\.ms|popads\.net|popcash\.net|propellerads\.com|exoclick\.com|adsterra\.com|taboola\.com|outbrain\.com|mgid\.com|criteo\.|pubmatic\.com|rubiconproject\.com|openx\.net|adnxs\.com|/(?:collect|beacon|telemetry|pixel|prebid|adserver|pagead|popunder|vast)(?:[/?#._-]|$))"""
)

private val TRANSPARENT_GIF_BYTES = byteArrayOf(
    0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00,
    0x01, 0x00, 0x80.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00,
    0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x21, 0xF9.toByte(), 0x04,
    0x01, 0x00, 0x00, 0x00, 0x00, 0x2C, 0x00, 0x00,
    0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x02,
    0x01, 0x44, 0x00, 0x3B
)

private val SHIELD_PROTECTED_MEDIA_EXTENSIONS = listOf(
    ".m3u8", ".mpd", ".mp4", ".webm", ".mkv", ".ts", ".m4s",
    ".cmfv", ".cmfa", ".key", ".vtt", ".srt", ".mp3", ".m4a",
    ".aac", ".flac", ".wav", ".ogg", ".opus"
)

private fun isMediaAssetForShieldProtection(pathLower: String): Boolean =
    SHIELD_PROTECTED_MEDIA_EXTENSIONS.any { pathLower.endsWith(it) }

private fun buildBlockedResponse(
    resourceType: ShieldResourceType,
    expectsJson: Boolean,
    isIframeSubdocument: Boolean,
    isVastOrXml: Boolean
): WebResourceResponse = when {
    expectsJson -> WebResourceResponse(
        "application/json",
        "utf-8",
        ByteArrayInputStream("{}".toByteArray(Charsets.UTF_8))
    )
    isIframeSubdocument || resourceType == ShieldResourceType.SUBDOCUMENT -> WebResourceResponse(
        "text/html",
        "utf-8",
        ByteArrayInputStream("<!doctype html><html><head></head><body></body></html>".toByteArray(Charsets.UTF_8))
    )
    isVastOrXml -> WebResourceResponse(
        "application/xml",
        "utf-8",
        ByteArrayInputStream("<VAST version=\"3.0\"></VAST>".toByteArray(Charsets.UTF_8))
    )
    resourceType == ShieldResourceType.SCRIPT -> WebResourceResponse(
        "application/javascript",
        "utf-8",
        ByteArrayInputStream("/* blocked by Plexoh Shield */".toByteArray(Charsets.UTF_8))
    )
    resourceType == ShieldResourceType.IMAGE -> WebResourceResponse(
        "image/gif",
        null,
        ByteArrayInputStream(TRANSPARENT_GIF_BYTES)
    )
    resourceType == ShieldResourceType.STYLESHEET -> WebResourceResponse(
        "text/css",
        "utf-8",
        ByteArrayInputStream("/* blocked by Plexoh Shield */".toByteArray(Charsets.UTF_8))
    )
    else -> WebResourceResponse(
        "text/plain",
        "utf-8",
        ByteArrayInputStream(ByteArray(0))
    )
}

private fun registerDocumentStartShieldScripts(
    webView: WebView,
    previousHandler: ScriptHandler?,
    blockAds: Boolean,
    blockPopups: Boolean,
    blockBgTabs: Boolean,
    blockVideoAds: Boolean,
    blockStrictNetwork: Boolean,
    blockTrackers: Boolean,
    blockFingerprinting: Boolean,
    cosmeticSelectors: List<String>,
    enableAntiAdblock: Boolean = true
): ScriptHandler? {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        runCatching { previousHandler?.remove() }
        val combinedScript = buildDocumentStartShieldScript(
            blockAds = blockAds,
            blockPopups = blockPopups,
            blockBgTabs = blockBgTabs,
            blockVideoAds = blockVideoAds,
            blockStrictNetwork = blockStrictNetwork,
            blockTrackers = blockTrackers,
            blockFingerprinting = blockFingerprinting,
            cosmeticSelectors = cosmeticSelectors,
            enableAntiAdblock = enableAntiAdblock
        )
        return runCatching {
            WebViewCompat.addDocumentStartJavaScript(webView, combinedScript, setOf("*"))
        }.getOrNull()
    }
    return null
}

internal fun isSameWebViewSite(pageUrl: String?, targetUrl: String?): Boolean {
    val pageHost = DomainUtils.extractHost(pageUrl) ?: return false
    val targetHost = DomainUtils.extractHost(targetUrl) ?: return false
    if (pageHost.equals(targetHost, ignoreCase = true)) return true
    if (isIpLiteralWebHost(pageHost) || isIpLiteralWebHost(targetHost)) return false
    val pageDomain = DomainUtils.registrableDomain(pageHost) ?: return false
    val targetDomain = DomainUtils.registrableDomain(targetHost) ?: return false
    return pageDomain.equals(targetDomain, ignoreCase = true)
}

private fun isIpLiteralWebHost(host: String): Boolean =
    host.contains(':') || IPV4_LITERAL_PATTERN.matches(host)

private val IPV4_LITERAL_PATTERN = Regex("""(?:\d{1,3}\.){3}\d{1,3}""")

/** Limit bridge injection to web origins; native callbacks still validate the exact origin. */
internal val PLEXOH_WEB_MESSAGE_ORIGIN_RULES: Set<String> = setOf("http://*", "https://*")

internal fun isAllowedPopupBridgeMethod(method: String): Boolean = method in setOf(
    "onPopupBlocked",
    "onBackgroundTabBlocked",
    "onVideoAdBlocked",
    "onStrictNetworkBlocked",
    "onTrackerBlocked",
    "onBlobDataDownloaded",
    "onBlobChunkStarted",
    "onBlobChunkPart",
    "onBlobChunkCompleted",
    "onBlobChunkAborted",
    "onBlobDownloadFailed"
)

internal fun isTrustedWebViewBridgeCaller(
    pageUrl: String?,
    sourceOrigin: String?,
    isMainFrame: Boolean,
    method: String
): Boolean {
    val pageOrigin = normalizedWebViewOrigin(pageUrl) ?: return false
    val callerOrigin = normalizedWebViewOrigin(sourceOrigin) ?: return false
    if (pageOrigin != callerOrigin) return false
    if (isMainFrame) return true
    return method in setOf(
        "onPopupBlocked", "onBackgroundTabBlocked", "onVideoAdBlocked",
        "onStrictNetworkBlocked", "onTrackerBlocked", "onDomMediaDetected", "onJsMediaDetected"
    )
}

private fun normalizedWebViewOrigin(rawUrl: String?): String? {
    val uri = rawUrl?.let { runCatching { java.net.URI(it) }.getOrNull() } ?: return null
    val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
    if (scheme != "http" && scheme != "https") return null
    if (uri.rawUserInfo != null) return null
    val host = uri.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return null
    val port = when {
        uri.port >= 0 -> uri.port
        scheme == "https" -> 443
        else -> 80
    }
    if (port !in 1..65_535) return null
    return "$scheme://$host:$port"
}

private fun removePlexohMessageListener(webView: WebView?) {
    if (webView == null || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
    runCatching { WebViewCompat.removeWebMessageListener(webView, "PlexohNativeBridge") }
}

internal fun buildBridgeShimScript(): String = """
    (function() {
        if (window.__plexohBridgeFacadeInstalled) return;
        var nativeBridge = window.PlexohNativeBridge;
        if (!nativeBridge || typeof nativeBridge.postMessage !== 'function') return;
        var pending = Object.create(null);
        var sequence = 0;
        window.addEventListener('message', function(event) {
            var reply = event.data;
            if (typeof reply === 'string') {
                try { reply = JSON.parse(reply); } catch (ignored) { return; }
            }
            if (!reply || reply.__plexohNativeReply !== true || !reply.id) return;
            var entry = pending[reply.id];
            if (!entry) return;
            delete pending[reply.id];
            window.clearTimeout(entry.timer);
            entry.resolve(reply);
        });
        function send(method, args) {
            if (Object.keys(pending).length >= 128) return Promise.resolve({ ok: false });
            var id = 'p' + Date.now().toString(36) + '_' + (++sequence).toString(36) + '_' + Math.random().toString(36).slice(2);
            return new Promise(function(resolve) {
                var timer = window.setTimeout(function() {
                    var entry = pending[id];
                    if (!entry) return;
                    delete pending[id];
                    entry.resolve({ ok: false });
                }, 15000);
                pending[id] = { resolve: resolve, timer: timer };
                try {
                    var activeBridge = window.PlexohNativeBridge;
                    if (!activeBridge || typeof activeBridge.postMessage !== 'function') throw new Error('Bridge unavailable');
                    activeBridge.postMessage(JSON.stringify({ id: id, method: method, args: args }));
                } catch (ignored) {
                    window.clearTimeout(timer);
                    delete pending[id];
                    resolve({ ok: false });
                }
            });
        }
        var facade = {};
        [
            'onPopupBlocked', 'onBackgroundTabBlocked', 'onVideoAdBlocked', 'onStrictNetworkBlocked',
            'onTrackerBlocked', 'onSpaUrlChanged', 'onSocialPostViewed', 'onPageMetadataDetected',
            'onDomMediaDetected', 'onJsMediaDetected', 'onBlobDataDownloaded', 'onBlobChunkStarted',
            'onBlobChunkPart', 'onBlobChunkCompleted', 'onBlobChunkAborted', 'onBlobDownloadFailed'
        ].forEach(function(method) {
            facade[method] = function() { return send(method, Array.prototype.slice.call(arguments)); };
        });
        facade.onInternalVideoPlayRequested = function(url) {
            return send('onInternalVideoPlayRequested', [url]).then(function(reply) {
                return !!(reply && reply.ok && reply.result);
            });
        };
        try {
            Object.defineProperty(window, 'PlexohShieldBridge', {
                configurable: false, enumerable: false, writable: false, value: facade
            });
            window.__plexohBridgeFacadeInstalled = true;
        } catch (ignored) {}
    })();
""".trimIndent()

internal fun buildDocumentStartShieldScript(
    blockAds: Boolean,
    blockPopups: Boolean,
    blockBgTabs: Boolean,
    blockVideoAds: Boolean,
    blockStrictNetwork: Boolean,
    blockTrackers: Boolean,
    blockFingerprinting: Boolean,
    cosmeticSelectors: List<String> = emptyList(),
    enableAntiAdblock: Boolean = true
): String = buildString {
    appendLine(buildBridgeShimScript())
    appendLine(
        buildFlagSyncScript(
            blockAds = blockAds,
            blockPopups = blockPopups,
            blockBgTabs = blockBgTabs,
            blockVideoAds = blockVideoAds,
            blockStrictNetwork = blockStrictNetwork,
            blockTrackers = blockTrackers,
            blockFingerprinting = blockFingerprinting,
            enableAntiAdblock = enableAntiAdblock
        )
    )
    appendLine(buildAntiAdBlockScriptlet(enableAntiAdblock))
    appendLine(
        buildAntiPopupScript(
            blockPopups = blockPopups,
            blockBgTabs = blockBgTabs,
            blockVideoAds = blockVideoAds,
            blockStrictNetwork = blockStrictNetwork
        )
    )
    appendLine(
        buildPrivacyShieldScript(
            blockTrackers = blockTrackers,
            blockFingerprinting = blockFingerprinting
        )
    )
    appendLine(buildVideoPlayAdBlockerScript(blockVideoAds))
    appendLine(buildCosmeticAdBlockScript(blockAds, cosmeticSelectors))
    appendLine(buildStreamSnifferInterceptorScript())
}

internal fun buildStreamSnifferInterceptorScript(): String = """
    (function() {
        if (window.__plexohStreamSnifferInstalled) return;
        window.__plexohStreamSnifferInstalled = true;

        var reported = new Set();
        var NON_MEDIA_EXT_RE = /\.(?:css|js|mjs|map|woff2?|ttf|otf|eot|svg|ico|vtt|srt|png|jpe?g|gif|webp|avif)(?:[?#]|$)/i;
        var MEDIA_MIME_RE = /(?:mpegurl|dash\+xml|application\/ogg|video\/|audio\/|mp2t)/i;
        var MEDIA_URL_RE = /\.(?:m3u8|mpd|mp4|webm|mkv|m4a|mp3|aac|flac|wav|ogg|oga|opus|ts|m4s)(?:[?#]|$)|(?:llhls\.m3u8|master\.m3u8|playlist\.m3u8|index\.m3u8|chunklist|manifest\(format=|[?&]format=(?:m3u8|mpd|hls)|\/manifest(?:\.xml)?(?:[?#]|$))/i;

        function resolveAbs(rawUrl) {
            if (!rawUrl || typeof rawUrl !== 'string') return null;
            var trimmed = rawUrl.trim();
            if (!trimmed || trimmed.indexOf('blob:') === 0 || trimmed.indexOf('data:') === 0) return null;
            try {
                var u = new URL(trimmed, window.location.href);
                if (u.protocol !== 'http:' && u.protocol !== 'https:') return null;
                return u.href;
            } catch (e) {
                return null;
            }
        }

        function shouldReport(absUrl, contentType) {
            var ct = (contentType || '').toLowerCase();
            if (ct && MEDIA_MIME_RE.test(ct)) return true;
            if (NON_MEDIA_EXT_RE.test(absUrl)) return false;
            return MEDIA_URL_RE.test(absUrl);
        }

        function notifyMedia(rawUrl, contentType, sourceKind) {
            try {
                if (!window.PlexohShieldBridge || !window.PlexohShieldBridge.onJsMediaDetected) return;
                var abs = resolveAbs(rawUrl);
                if (!abs) return;
                var ct = (contentType || '').split(';')[0].trim().toLowerCase();
                if (!shouldReport(abs, ct)) return;
                var key = abs + '|' + ct;
                if (reported.has(key)) return;
                reported.add(key);
                if (reported.size > 250) {
                    var count = 0;
                    for (var it = reported.values(), step = it.next(); !step.done && count < 80; step = it.next()) {
                        reported.delete(step.value);
                        count++;
                    }
                }
                window.PlexohShieldBridge.onJsMediaDetected(
                    abs,
                    ct,
                    sourceKind || 'js',
                    document.title || ''
                );
            } catch (e) {}
        }

        function scanPerformanceResources() {
            try {
                if (!window.performance || typeof performance.getEntriesByType !== 'function') return;
                var entries = performance.getEntriesByType('resource');
                if (!entries || !entries.length) return;
                var start = Math.max(0, entries.length - 60);
                for (var i = start; i < entries.length; i++) {
                    var entry = entries[i];
                    if (entry && entry.name) {
                        notifyMedia(entry.name, '', 'mse_perf');
                    }
                }
            } catch (e) {}
        }

        function inspectMediaElement(el) {
            try {
                if (!el) return;
                var direct = el.currentSrc || el.getAttribute('src') || '';
                if (direct) {
                    if (direct.indexOf('blob:') === 0) {
                        scanPerformanceResources();
                    } else {
                        notifyMedia(direct, '', 'media_element');
                    }
                }
                if (typeof el.querySelectorAll === 'function') {
                    var sources = el.querySelectorAll('source');
                    for (var i = 0; i < sources.length; i++) {
                        var sUrl = sources[i].getAttribute('src') || sources[i].getAttribute('data-src') || '';
                        var sType = sources[i].getAttribute('type') || '';
                        if (sUrl) notifyMedia(sUrl, sType, 'media_source_tag');
                    }
                }
            } catch (e) {}
        }

        try {
            if (typeof window.fetch === 'function') {
                var origFetch = window.fetch;
                window.fetch = function(input, init) {
                    var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                    notifyMedia(reqUrl, '', 'fetch_req');
                    var p = origFetch.apply(this, arguments);
                    if (p && typeof p.then === 'function') {
                        return p.then(function(resp) {
                            try {
                                if (resp) {
                                    var rUrl = resp.url || reqUrl;
                                    var ct = (resp.headers && resp.headers.get) ? (resp.headers.get('content-type') || '') : '';
                                    notifyMedia(rUrl, ct, 'fetch');
                                }
                            } catch (e) {}
                            return resp;
                        });
                    }
                    return p;
                };
            }
        } catch (e) {}

        try {
            if (window.XMLHttpRequest && XMLHttpRequest.prototype) {
                var origXhrOpen = XMLHttpRequest.prototype.open;
                var origXhrSend = XMLHttpRequest.prototype.send;
                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__plexohSniffUrl = url ? String(url) : '';
                    return origXhrOpen.apply(this, arguments);
                };
                XMLHttpRequest.prototype.send = function() {
                    var xhr = this;
                    if (xhr.__plexohSniffUrl) {
                        notifyMedia(xhr.__plexohSniffUrl, '', 'xhr_req');
                    }
                    if (!xhr.__plexohSniffBound) {
                        xhr.__plexohSniffBound = true;
                        xhr.addEventListener('readystatechange', function() {
                            if (xhr.readyState >= 2) {
                                var ct = '';
                                try { ct = xhr.getResponseHeader('content-type') || ''; } catch (e) {}
                                notifyMedia(xhr.responseURL || xhr.__plexohSniffUrl || '', ct, 'xhr');
                            }
                        });
                    }
                    return origXhrSend.apply(this, arguments);
                };
            }
        } catch (e) {}

        try {
            if (window.MediaSource && MediaSource.prototype && MediaSource.prototype.addSourceBuffer) {
                var origAddSb = MediaSource.prototype.addSourceBuffer;
                MediaSource.prototype.addSourceBuffer = function() {
                    scanPerformanceResources();
                    setTimeout(scanPerformanceResources, 350);
                    return origAddSb.apply(this, arguments);
                };
            }
            if (window.SourceBuffer && SourceBuffer.prototype && SourceBuffer.prototype.appendBuffer) {
                var origAppend = SourceBuffer.prototype.appendBuffer;
                var lastMseSweep = 0;
                SourceBuffer.prototype.appendBuffer = function() {
                    var now = Date.now();
                    if (now - lastMseSweep > 1500) {
                        lastMseSweep = now;
                        scanPerformanceResources();
                    }
                    return origAppend.apply(this, arguments);
                };
            }
        } catch (e) {}

        try {
            if (window.HTMLMediaElement && HTMLMediaElement.prototype) {
                var desc = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'src');
                if (desc && desc.set && desc.configurable !== false) {
                    Object.defineProperty(HTMLMediaElement.prototype, 'src', {
                        configurable: true,
                        enumerable: desc.enumerable,
                        get: desc.get,
                        set: function(val) {
                            var s = val ? String(val) : '';
                            if (s.indexOf('blob:') === 0) {
                                setTimeout(scanPerformanceResources, 150);
                            } else if (s) {
                                notifyMedia(s, '', 'media_src_prop');
                            }
                            return desc.set.call(this, val);
                        }
                    });
                }
                var origSetAttr = Element.prototype.setAttribute;
                Element.prototype.setAttribute = function(name, val) {
                    if (name && String(name).toLowerCase() === 'src' &&
                        (this.tagName === 'VIDEO' || this.tagName === 'AUDIO' || this.tagName === 'SOURCE')) {
                        var s = val ? String(val) : '';
                        if (s.indexOf('blob:') === 0) {
                            setTimeout(scanPerformanceResources, 150);
                        } else if (s) {
                            notifyMedia(s, this.getAttribute ? (this.getAttribute('type') || '') : '', 'media_attr');
                        }
                    }
                    return origSetAttr.apply(this, arguments);
                };
            }
            document.addEventListener('loadstart', function(ev) {
                if (ev && ev.target && (ev.target.tagName === 'VIDEO' || ev.target.tagName === 'AUDIO')) {
                    inspectMediaElement(ev.target);
                }
            }, true);
            document.addEventListener('loadedmetadata', function(ev) {
                if (ev && ev.target && (ev.target.tagName === 'VIDEO' || ev.target.tagName === 'AUDIO')) {
                    inspectMediaElement(ev.target);
                }
            }, true);
            document.addEventListener('play', function(ev) {
                if (ev && ev.target && (ev.target.tagName === 'VIDEO' || ev.target.tagName === 'AUDIO')) {
                    inspectMediaElement(ev.target);
                }
            }, true);
        } catch (e) {}
    })();
""".trimIndent()

internal fun buildFlagSyncScript(
    blockAds: Boolean = true,
    blockPopups: Boolean,
    blockBgTabs: Boolean,
    blockVideoAds: Boolean,
    blockStrictNetwork: Boolean,
    blockTrackers: Boolean,
    blockFingerprinting: Boolean,
    enableAntiAdblock: Boolean = true
): String = """
    (function() {
        window.__plexohBlockAds = $blockAds;
        window.__plexohEnableAntiAdblock = $enableAntiAdblock;
        window.__plexohBlockPopups = $blockPopups;
        window.__plexohBlockBgTabs = $blockBgTabs;
        window.__plexohBlockVideoAds = $blockVideoAds;
        window.__plexohBlockStrictNetwork = $blockStrictNetwork;
        window.__plexohBlockTrackers = $blockTrackers;
        window.__plexohBlockFingerprinting = $blockFingerprinting;
        var cosmeticStyle = document.getElementById('__plexoh_cosmetic_style');
        if (cosmeticStyle) {
            cosmeticStyle.disabled = !$blockAds;
        }
        if (!window.__plexohBlockAds && typeof window.__plexohRestoreCosmeticHidden === 'function') {
            window.__plexohRestoreCosmeticHidden();
        }
        if (!window.__plexohBlockVideoAds && typeof window.__plexohRestoreVideoOverlays === 'function') {
            window.__plexohRestoreVideoOverlays();
        }
    })();
""".trimIndent()

internal fun buildAntiAdBlockScriptlet(enableAntiAdblock: Boolean): String = """
    (function() {
        window.__plexohEnableAntiAdblock = $enableAntiAdblock;
        if (!window.__plexohEnableAntiAdblock || window.__plexohAntiAdblockInstalled) return;
        window.__plexohAntiAdblockInstalled = true;

        try {
            window.canRunAds = true;
            window.isAdBlockActive = false;
            window.adblockDetected = false;
            window.hasAdBlock = false;
            window.adsEnabled = true;
        } catch (e) {}

        try {
            var noop = function() {};
            var createBlockAdBlockStub = function() {
                return {
                    on: function(detected, fn) {
                        if (!detected && typeof fn === 'function') {
                            try { setTimeout(fn, 0); } catch (e) {}
                        }
                        return this;
                    },
                    onDetected: function() { return this; },
                    onNotDetected: function(fn) {
                        if (typeof fn === 'function') {
                            try { setTimeout(fn, 0); } catch (e) {}
                        }
                        return this;
                    },
                    check: function() { return false; },
                    emitEvent: function() { return this; },
                    clearEvent: noop,
                    setOption: noop
                };
            };
            if (!window.blockAdBlock) window.blockAdBlock = createBlockAdBlockStub();
            if (!window.fuckAdBlock) window.fuckAdBlock = createBlockAdBlockStub();
            if (!window.sniffAdBlock) window.sniffAdBlock = createBlockAdBlockStub();
            if (typeof window.BlockAdBlock !== 'function') {
                window.BlockAdBlock = function() { return createBlockAdBlockStub(); };
            }
            if (typeof window.FuckAdBlock !== 'function') {
                window.FuckAdBlock = function() { return createBlockAdBlockStub(); };
            }
        } catch (e) {}

        try {
            if (!window.adsbygoogle) {
                var adsStub = [];
                adsStub.loaded = true;
                adsStub.push = function() { return 0; };
                window.adsbygoogle = adsStub;
            }
        } catch (e) {}

        try {
            if (!window.googletag) {
                var slotStub = {
                    addService: function() { return slotStub; },
                    setTargeting: function() { return slotStub; },
                    setCollapseEmptyDiv: function() { return slotStub; },
                    defineSizeMapping: function() { return slotStub; },
                    clearTargeting: function() { return slotStub; }
                };
                var pubadsStub = {
                    addEventListener: function() {},
                    removeEventListener: function() {},
                    enableSingleRequest: function() {},
                    collapseEmptyDivs: function() {},
                    setTargeting: function() { return pubadsStub; },
                    refresh: function() {},
                    disableInitialLoad: function() {},
                    getSlots: function() { return []; }
                };
                var gt = {
                    apiReady: true,
                    pubadsReady: true,
                    cmd: {
                        push: function(fn) {
                            if (typeof fn === 'function') {
                                try { fn(); } catch (e) {}
                            }
                            return 0;
                        }
                    },
                    pubads: function() { return pubadsStub; },
                    sizeMapping: function() {
                        var sm = { addSize: function() { return sm; }, build: function() { return []; } };
                        return sm;
                    },
                    defineSlot: function() { return slotStub; },
                    defineOutOfPageSlot: function() { return slotStub; },
                    enableServices: function() {},
                    display: function() {},
                    destroySlots: function() {}
                };
                window.googletag = gt;
            }
        } catch (e) {}
    })();
""".trimIndent()

internal fun buildCosmeticAdBlockScript(
    blockAds: Boolean,
    extraSelectors: List<String> = emptyList()
): String {
    val strictAdSelectors = listOf(
        "ins.adsbygoogle",
        ".adsbygoogle",
        "[id^=\"google_ads_\"]",
        "[id^=\"div-gpt-ad\"]",
        "[data-ad-slot]",
        ".taboola-widget",
        "[id*=\"taboola\"]",
        ".OUTBRAIN",
        ".ob-widget",
        "[class*=\"mgbox\"]",
        ".popunder-overlay",
        "iframe[src*=\"doubleclick.net\"]",
        "iframe[src*=\"googlesyndication.com\"]",
        "iframe[src*=\"popads.net\"]",
        "iframe[src*=\"exoclick.com\"]"
    )
    val sanitizedExtraSelectors = extraSelectors
        .map { it.trim() }
        .filter {
            it.isNotEmpty() &&
                !it.contains("{") &&
                !it.contains("}") &&
                !it.contains("</") &&
                !it.contains("main-content", ignoreCase = true) &&
                !it.contains("article", ignoreCase = true)
        }
        .distinct()
        .take(250)
    val cssRule = "${strictAdSelectors.joinToString(", ")} { display: none !important; }"
    val escapedCss = cssRule
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\r", "\\r")
        .replace("\n", "\\n")
    val guardedSelectorsJson = org.json.JSONArray(sanitizedExtraSelectors).toString()
    return """
    (function() {
        window.__plexohBlockAds = $blockAds;
        var styleId = '__plexoh_cosmetic_style';
        var cssText = '$escapedCss';
        var guardedSelectors = $guardedSelectorsJson;

        function containsProtectedMediaOrPlayer(el) {
            if (!el || !el.tagName) return true;
            var tag = el.tagName.toUpperCase();
            if (tag === 'BODY' || tag === 'HTML' || tag === 'MAIN' || tag === 'HEADER' || tag === 'NAV' ||
                tag === 'ARTICLE' || tag === 'SECTION' || tag === 'VIDEO' || tag === 'AUDIO' || tag === 'PICTURE') {
                return true;
            }
            if (el.id && /main-content|player|video|movie|stream/i.test(el.id)) return true;
            var cls = typeof el.className === 'string' ? el.className : '';
            if (cls && /player|video-js|jwplayer|plyr|artplayer|dplayer|thumb|poster|card|grid|episode/i.test(cls)) {
                return true;
            }
            if (el.querySelector && el.querySelector('video,audio,iframe[src*="player"],iframe[src*="embed"],.video-js,.jwplayer,.plyr,.artplayer-app,.dplayer,[poster],[class*="player" i],[id*="player" i]')) {
                return true;
            }
            if (el.querySelectorAll) {
                var imgs = el.querySelectorAll('img');
                for (var i = 0; i < imgs.length && i < 6; i++) {
                    var rect = imgs[i].getBoundingClientRect ? imgs[i].getBoundingClientRect() : null;
                    if ((rect && rect.width >= 90 && rect.height >= 60) || imgs[i].naturalWidth >= 120) {
                        return true;
                    }
                }
            }
            return false;
        }

        window.__plexohRestoreCosmeticHidden = function() {
            var hiddenNodes = document.querySelectorAll('[data-plexoh-hidden="1"]');
            for (var i = 0; i < hiddenNodes.length; i++) {
                try {
                    hiddenNodes[i].style.removeProperty('display');
                    hiddenNodes[i].removeAttribute('data-plexoh-hidden');
                } catch (e) {}
            }
        };

        function applyGuardedExtraSelectors() {
            if (!window.__plexohBlockAds || !guardedSelectors || !guardedSelectors.length) return;
            for (var i = 0; i < guardedSelectors.length; i++) {
                try {
                    var nodes = document.querySelectorAll(guardedSelectors[i]);
                    for (var j = 0; j < nodes.length; j++) {
                        var el = nodes[j];
                        if (el.getAttribute('data-plexoh-hidden') === '1') continue;
                        if (!containsProtectedMediaOrPlayer(el)) {
                            el.setAttribute('data-plexoh-hidden', '1');
                            el.style.setProperty('display', 'none', 'important');
                        }
                    }
                } catch (e) {}
            }
        }

        function applyCosmeticStyle() {
            var existing = document.getElementById(styleId);
            if (!window.__plexohBlockAds) {
                if (existing) existing.disabled = true;
                window.__plexohRestoreCosmeticHidden();
                return false;
            }
            if (!existing) {
                existing = document.createElement('style');
                existing.id = styleId;
                existing.type = 'text/css';
                existing.textContent = cssText;
                var host = document.head || document.documentElement;
                if (host) {
                    host.appendChild(existing);
                } else {
                    return false;
                }
            } else if (existing.textContent !== cssText) {
                existing.textContent = cssText;
            }
            if (existing) existing.disabled = false;
            applyGuardedExtraSelectors();
            return true;
        }

        if (!$blockAds) {
            var existingDisabled = document.getElementById(styleId);
            if (existingDisabled) existingDisabled.disabled = true;
            window.__plexohRestoreCosmeticHidden();
            return;
        }
        if (!applyCosmeticStyle()) {
            var onEarlyReady = function() {
                if (applyCosmeticStyle()) {
                    document.removeEventListener('readystatechange', onEarlyReady);
                }
            };
            document.addEventListener('readystatechange', onEarlyReady);
            document.addEventListener('DOMContentLoaded', applyCosmeticStyle, { once: true });
        }
        if (guardedSelectors.length > 0 && !window.__plexohCosmeticObserverInstalled && document.documentElement) {
            window.__plexohCosmeticObserverInstalled = true;
            var cosmeticTimer = null;
            new MutationObserver(function(mutations) {
                if (!window.__plexohBlockAds || cosmeticTimer !== null) return;
                for (var m = 0; m < mutations.length; m++) {
                    if (mutations[m].addedNodes && mutations[m].addedNodes.length > 0) {
                        cosmeticTimer = window.setTimeout(function() {
                            cosmeticTimer = null;
                            applyGuardedExtraSelectors();
                        }, 300);
                        break;
                    }
                }
            }).observe(document.documentElement, { subtree: true, childList: true });
        }
    })();
    """.trimIndent()
}

private fun buildSpaObserverScript(): String = """
    (function() {
        if (window.__plexohSpaObserverActive) return;
        window.__plexohSpaObserverActive = true;
        var lastHref = window.location.href;
        function notifyUrlChanged() {
            if (lastHref === window.location.href) return;
            lastHref = window.location.href;
            if (window.PlexohShieldBridge) {
                window.PlexohShieldBridge.onSpaUrlChanged(lastHref);
            }
        }
        ['pushState', 'replaceState'].forEach(function(method) {
            var original = window.history[method];
            window.history[method] = function() {
                var result = original.apply(this, arguments);
                notifyUrlChanged();
                return result;
            };
        });
        window.addEventListener('popstate', notifyUrlChanged);
        window.addEventListener('hashchange', notifyUrlChanged);
        window.addEventListener('yt-navigate-finish', notifyUrlChanged);
    })();
""".trimIndent()

private fun buildSocialPostObserverScript(): String = """
    (function() {
        function platformForHost(host) {
            host = (host || '').toLowerCase();
            if (host === 'youtube.com' || host.endsWith('.youtube.com') || host === 'youtu.be') return 'YouTube';
            if (host === 'instagram.com' || host.endsWith('.instagram.com')) return 'Instagram';
            if (host === 'facebook.com' || host.endsWith('.facebook.com') || host === 'fb.watch') return 'Facebook';
            if (host === 'tiktok.com' || host.endsWith('.tiktok.com')) return 'TikTok';
            return '';
        }

        if (!platformForHost(window.location.hostname)) return;
        if (window.__plexohSocialCollectorActive) return;
        window.__plexohSocialCollectorActive = true;
        var lastSentByUrl = new Map();

        function cleanPostUrl(raw, platform) {
            try {
                var url = new URL(raw, window.location.href);
                var path = url.pathname;
                var valid = false;
                if (platform === 'YouTube') {
                    if (url.hostname === 'youtu.be') valid = path.length > 1;
                    else if (/\/shorts\/[^/]+/i.test(path)) valid = true;
                    else if (/\/watch$/i.test(path) && url.searchParams.has('v')) valid = true;
                    if (valid && /\/watch$/i.test(path)) {
                        return 'https://www.youtube.com/watch?v=' + encodeURIComponent(url.searchParams.get('v'));
                    }
                } else if (platform === 'Instagram') {
                    valid = /\/(reel|reels|p|tv)\/[^/]+/i.test(path);
                } else if (platform === 'Facebook') {
                    valid = (url.hostname === 'fb.watch' && path.length > 1) ||
                        /\/(reel|reels|videos|posts|watch|share\/[rv]|share)\/[^/]+/i.test(path) ||
                        (/\/watch$/i.test(path) && url.searchParams.has('v')) ||
                        (/\/story\.php$/i.test(path) && url.searchParams.has('story_fbid'));
                } else if (platform === 'TikTok') {
                    valid = /\/video\/\d+/i.test(path) || /^\/t\/[^/]+/i.test(path);
                }
                if (!valid) return '';
                url.hash = '';
                ['fqnt', 'mibextid', 'rdid', 'share_url', 'ref', 'ref_src', 's', 'app', '__tn__', 'fbclid', 'igsh', 'igshid', 'feature', 'si', 'range', 'bytestart', 'byteend', '__cft__'].forEach(function(key) {
                    url.searchParams.delete(key);
                });
                Array.from(url.searchParams.keys()).forEach(function(key) {
                    if (key.toLowerCase().startsWith('utm_') || key.toLowerCase().startsWith('__cft__')) {
                        url.searchParams.delete(key);
                    }
                });
                return url.origin + url.pathname + (url.searchParams.toString() ? '?' + url.searchParams.toString() : '');
            } catch (e) {
                return '';
            }
        }

        function usefulText(value, maxLength) {
            value = (value || '').replace(/\s+/g, ' ').trim();
            if (!value || value.length > maxLength) return '';
            if (/^(facebook|instagram|youtube|tiktok)(\s+\d+)?$/i.test(value)) return '';
            if (/^video by /i.test(value)) return '';
            return value;
        }

        function titleFor(article, platform) {
            var meta = document.querySelector('meta[property="og:title"]');
            var candidates = [
                article && article.querySelector('h1,h2,[data-ad-preview="message"]') &&
                    article.querySelector('h1,h2,[data-ad-preview="message"]').innerText,
                document.querySelector('h1') && document.querySelector('h1').innerText,
                meta && meta.content,
                document.title
            ];
            for (var i = 0; i < candidates.length; i++) {
                var candidate = usefulText(candidates[i], 240);
                if (candidate) return candidate;
            }
            return platform;
        }

        function authorFor(article) {
            if (!article) return '';
            var anchors = Array.from(article.querySelectorAll('a[href]'));
            for (var i = 0; i < anchors.length; i++) {
                var text = usefulText(anchors[i].innerText || anchors[i].getAttribute('aria-label'), 80);
                if (text && !/^(like|comment|share|follow|more)$/i.test(text)) return text;
            }
            return '';
        }

        function send(rawUrl, article) {
            var platform = platformForHost(window.location.hostname);
            if (!platform || !window.PlexohShieldBridge) return;
            var canonical = cleanPostUrl(rawUrl, platform);
            if (!canonical) return;
            var resolvedTitle = titleFor(article, platform);
            var resolvedAuthor = authorFor(article);
            var sig = resolvedTitle + '|' + resolvedAuthor;
            if (lastSentByUrl.get(canonical) === sig) return;
            if (lastSentByUrl.size > 120) {
                var firstKey = lastSentByUrl.keys().next().value;
                if (firstKey !== undefined) lastSentByUrl.delete(firstKey);
            }
            lastSentByUrl.set(canonical, sig);
            window.PlexohShieldBridge.onSocialPostViewed(
                canonical,
                resolvedTitle,
                resolvedAuthor,
                platform
            );
        }

        function collectVisiblePosts() {
            var platform = platformForHost(window.location.hostname);
            if (!platform) return;
            send(
                window.location.href,
                document.querySelector('article,[role="article"],ytd-watch-metadata,#shorts-container')
            );
            var selector = platform === 'Instagram'
                ? 'a[href*="/reel/"],a[href*="/reels/"],a[href*="/p/"],a[href*="/tv/"]'
                : platform === 'Facebook'
                    ? 'a[href*="/reel/"],a[href*="/reels/"],a[href*="/videos/"],a[href*="/posts/"],a[href*="/watch/"],a[href*="/share/"]'
                    : platform === 'YouTube'
                        ? 'a#video-title[href],a[href*="/shorts/"]'
                        : 'a[href*="/video/"],a[href^="/t/"]';
            var links = document.querySelectorAll(selector);
            var count = 0;
            for (var i = 0; i < links.length && count < 30; i++) {
                var link = links[i];
                var rect = link.getBoundingClientRect();
                if (rect.bottom < 0 || rect.top > window.innerHeight) continue;
                var article = link.closest('article,[role="article"],ytd-rich-item-renderer,ytd-reel-item-renderer') || link;
                send(link.href, article);
                count++;
            }
        }

        var timer = null;
        var rafScheduled = false;
        function scheduleCollection() {
            if (timer !== null || rafScheduled) return;
            rafScheduled = true;
            var run = function() {
                rafScheduled = false;
                timer = window.setTimeout(function() {
                    timer = null;
                    collectVisiblePosts();
                }, 550);
            };
            if (typeof window.requestAnimationFrame === 'function') {
                window.requestAnimationFrame(run);
            } else {
                run();
            }
        }
        window.addEventListener('scroll', scheduleCollection, { passive: true, capture: true });
        document.addEventListener('scroll', scheduleCollection, { passive: true, capture: true });
        window.addEventListener('yt-navigate-finish', scheduleCollection);
        if (document.documentElement) {
            new MutationObserver(function(mutations) {
                for (var i = 0; i < mutations.length; i++) {
                    if (mutations[i].addedNodes && mutations[i].addedNodes.length > 0) {
                        scheduleCollection();
                        break;
                    }
                }
            }).observe(document.documentElement, { subtree: true, childList: true });
        }
        scheduleCollection();
    })();
""".trimIndent()

private fun resolveDownloadFileName(
    downloadUrl: String,
    contentDisposition: String?,
    mimeType: String?
): String {
    val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        ?: if (downloadUrl.startsWith("data:", ignoreCase = true)) {
            downloadUrl.substringAfter("data:", "")
                .substringBefore(',')
                .substringBefore(';')
                .trim()
                .lowercase(Locale.ROOT)
                .takeIf { it.contains('/') }
        } else {
            null
        }
    val guessed = if (downloadUrl.startsWith("data:", ignoreCase = true)) {
        val ext = cleanMime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        if (!ext.isNullOrBlank()) "descarga.$ext" else "descarga.bin"
    } else {
        URLUtil.guessFileName(downloadUrl, contentDisposition, cleanMime)
    }
    val sanitized = guessed
        .substringAfterLast('/')
        .replace(Regex("""[\\/:*?"<>|]"""), "_")
        .take(180)
        .let { if (it.isBlank() || it in setOf(".", "..")) "descarga" else it }

    val mimeExt = cleanMime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
    if (!mimeExt.isNullOrBlank() &&
        (sanitized.endsWith(".bin", ignoreCase = true) || !sanitized.contains('.'))
    ) {
        val base = sanitized.substringBeforeLast('.').ifBlank { "descarga" }
        return "$base.$mimeExt"
    }
    return sanitized
}

private fun isSameSiteOrLocalUrl(targetUrl: String, currentHost: String?): Boolean {
    val lower = targetUrl.trim().lowercase(Locale.ROOT)
    if (lower.startsWith("blob:") || lower.startsWith("data:")) return true
    if (currentHost.isNullOrBlank()) return false
    val targetHost = DomainUtils.extractHost(targetUrl) ?: return false
    val currentDomain = DomainUtils.registrableDomain(currentHost) ?: currentHost.lowercase(Locale.ROOT)
    val targetDomain = DomainUtils.registrableDomain(targetHost) ?: targetHost.lowercase(Locale.ROOT)
    return currentDomain == targetDomain
}

private fun isLikelyDownloadTarget(url: String): Boolean {
    val clean = url.substringBefore('#').lowercase(Locale.ROOT)
    if (clean.startsWith("blob:") || clean.startsWith("data:")) return true
    val path = clean.substringBefore('?')
    val hasDownloadExt = DOWNLOAD_FILE_EXTENSIONS.any { path.endsWith(it) }
    if (hasDownloadExt) return true
    return clean.contains("response-content-disposition=attachment") ||
        clean.contains("content-disposition=attachment") ||
        clean.contains("&download=") ||
        clean.contains("?download=")
}

private val DOWNLOAD_FILE_EXTENSIONS = listOf(
    ".mp3", ".m4a", ".flac", ".wav", ".ogg", ".opus", ".aac",
    ".mp4", ".mkv", ".webm", ".mov", ".avi", ".zip", ".rar", ".7z",
    ".tar", ".gz", ".pdf", ".apk", ".json", ".txt", ".csv"
)

private fun buildBlobFetchScript(
    blobUrl: String,
    fallbackFileName: String,
    fallbackMimeType: String
): String {
    val quotedUrl = JSONObject.quote(blobUrl)
    val quotedName = JSONObject.quote(fallbackFileName)
    val quotedMime = JSONObject.quote(fallbackMimeType)
    return """
        (function() {
            var targetUrl = $quotedUrl;
            var resolvedName = $quotedName;
            var fallbackMime = $quotedMime;
            try {
                var anchors = document.querySelectorAll('a[download]');
                for (var i = 0; i < anchors.length; i++) {
                    var href = anchors[i].href || anchors[i].getAttribute('href') || '';
                    if (href === targetUrl) {
                        var attrName = (anchors[i].getAttribute('download') || '').trim();
                        if (attrName && (!resolvedName || resolvedName === 'descarga' || /^downloadfile(\.bin)?$/i.test(resolvedName))) {
                            resolvedName = attrName;
                        }
                        break;
                    }
                }
            } catch (e) {}

            fetch(targetUrl)
                .then(function(resp) {
                    if (!resp.ok) throw new Error('HTTP ' + resp.status);
                    return resp.blob();
                })
                .then(function(blob) {
                    var bridge = window.PlexohShieldBridge;
                    if (!blob || typeof blob.size !== 'number' || blob.size > 24000000) {
                        if (bridge && bridge.onBlobDownloadFailed) {
                            bridge.onBlobDownloadFailed('El archivo blob supera el límite de 24 MB.');
                        }
                        return;
                    }
                    var resolvedMime = (blob && blob.type) ? blob.type : fallbackMime;
                    var reader = new FileReader();
                    reader.onloadend = function() {
                        var dataUrl = reader.result ? String(reader.result) : '';
                        var bridge = window.PlexohShieldBridge;
                        if (!bridge) return;
                        var commaIdx = dataUrl.indexOf(',');
                        var payload = commaIdx >= 0 ? dataUrl.substring(commaIdx + 1) : dataUrl;
                        if (!payload) {
                            if (bridge.onBlobDownloadFailed) bridge.onBlobDownloadFailed('El archivo blob está vacío.');
                            return;
                        }
                        if (payload.length <= 150000 || !bridge.onBlobChunkStarted || !bridge.onBlobChunkPart || !bridge.onBlobChunkCompleted) {
                            if (bridge.onBlobDataDownloaded) {
                                bridge.onBlobDataDownloaded(dataUrl, resolvedName, resolvedMime);
                            }
                            return;
                        }
                        var transferId = 'blob_' + Date.now() + '_' + Math.floor(Math.random() * 100000);
                        var chunkSize = 120000;
                        var transferStarted = false;
                        function abortTransfer(chunkErr) {
                            if (transferStarted && bridge.onBlobChunkAborted) {
                                bridge.onBlobChunkAborted(transferId, (chunkErr && chunkErr.message) ? String(chunkErr.message) : 'Error transfiriendo blob');
                            }
                        }
                        function sendChunk(offset) {
                            if (offset >= payload.length) {
                                return bridge.onBlobChunkCompleted(transferId).then(function(result) {
                                    if (!result || !result.ok || result.result !== true) throw new Error('No se pudo finalizar la transferencia blob.');
                                });
                            }
                            return bridge.onBlobChunkPart(transferId, payload.substring(offset, offset + chunkSize)).then(function(result) {
                                if (!result || !result.ok || result.result !== true) throw new Error('No se pudo transferir un fragmento blob.');
                                return sendChunk(offset + chunkSize);
                            });
                        }
                        bridge.onBlobChunkStarted(transferId, resolvedName, resolvedMime)
                            .then(function(result) {
                                if (!result || !result.ok || result.result !== true) throw new Error('No se pudo iniciar la transferencia blob.');
                                transferStarted = true;
                                return sendChunk(0);
                            })
                            .catch(abortTransfer);
                    };
                    reader.onerror = function() {
                        if (window.PlexohShieldBridge && window.PlexohShieldBridge.onBlobDownloadFailed) {
                            window.PlexohShieldBridge.onBlobDownloadFailed('No se pudo leer el archivo blob.');
                        }
                    };
                    reader.readAsDataURL(blob);
                })
                .catch(function(err) {
                    if (window.PlexohShieldBridge && window.PlexohShieldBridge.onBlobDownloadFailed) {
                        var msg = (err && err.message) ? String(err.message) : 'Error al procesar descarga blob';
                        window.PlexohShieldBridge.onBlobDownloadFailed(msg);
                    }
                });
        })();
    """.trimIndent()
}

private fun buildPrivacyShieldScript(
    blockTrackers: Boolean,
    blockFingerprinting: Boolean
): String = """
    (function() {
        window.__plexohBlockTrackers = $blockTrackers;
        window.__plexohBlockFingerprinting = $blockFingerprinting;
        if (window.__plexohPrivacyShieldInstalled) return;
        window.__plexohPrivacyShieldInstalled = true;

        var TRACKER_RE = /(?:google-analytics\.com|analytics\.google\.com|googletagmanager\.com|hotjar\.|mixpanel\.com|segment\.(?:io|com)|amplitude\.com|clarity\.ms|sentry\.io|newrelic\.com|connect\.facebook\.net|mc\.yandex\.ru|onesignal\.com|scorecardresearch\.com|quantserve\.com|fingerprintjs\.com|fpjs\.io|analytics\.tiktok\.com|\/(?:collect|beacon|telemetry|pixel)(?:[/?#]|$))/i;

        try {
            if (typeof navigator.sendBeacon === 'function') {
                var origBeacon = navigator.sendBeacon.bind(navigator);
                navigator.sendBeacon = function(url, data) {
                    if (window.__plexohBlockTrackers && url && TRACKER_RE.test(String(url))) {
                        try {
                            if (window.PlexohShieldBridge && window.PlexohShieldBridge.onTrackerBlocked) {
                                window.PlexohShieldBridge.onTrackerBlocked(String(url));
                            }
                        } catch (e) {}
                        return true;
                    }
                    return origBeacon(url, data);
                };
            }
        } catch (e) {}

        var noiseSeed = ((Math.random() * 6) | 0) + 1;

        function isBlockedIceCandidateString(candStr) {
            if (!candStr) return false;
            var s = String(candStr);
            if (s.indexOf(' typ host') !== -1 || s.indexOf('.local') !== -1) return true;
            return /\b(?:10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(?:1[6-9]|2\d|3[01])\.\d+\.\d+|127\.\d+\.\d+\.\d+)\b/.test(s);
        }

        function sanitizeSdpDescription(desc) {
            if (!desc || !desc.sdp || !window.__plexohBlockFingerprinting) return desc;
            try {
                var lines = String(desc.sdp).split(/\r?\n/);
                var filtered = [];
                for (var i = 0; i < lines.length; i++) {
                    var line = lines[i];
                    if (line.indexOf('a=candidate:') === 0 && isBlockedIceCandidateString(line)) {
                        continue;
                    }
                    filtered.push(line);
                }
                return { type: desc.type, sdp: filtered.join('\r\n') };
            } catch (e) {
                return desc;
            }
        }

        try {
            var NativeRTCPC = window.RTCPeerConnection || window.webkitRTCPeerConnection;
            if (NativeRTCPC) {
                var WrappedRTCPC = function(config, constraints) {
                    var nextConfig = config;
                    if (window.__plexohBlockFingerprinting && config && Array.isArray(config.iceServers)) {
                        var hasTurn = config.iceServers.some(function(srv) {
                            var urls = srv && srv.urls ? (Array.isArray(srv.urls) ? srv.urls : [srv.urls]) : [];
                            return urls.some(function(u) {
                                return typeof u === 'string' && (u.indexOf('turn:') === 0 || u.indexOf('turns:') === 0);
                            });
                        });
                        if (hasTurn) {
                            nextConfig = Object.assign({}, config);
                            nextConfig.iceTransportPolicy = 'relay';
                        }
                    }
                    var pc = constraints !== undefined ? new NativeRTCPC(nextConfig, constraints) : new NativeRTCPC(nextConfig);
                    if (window.__plexohBlockFingerprinting) {
                        var origAddEvent = pc.addEventListener.bind(pc);
                        pc.addEventListener = function(type, listener, options) {
                            if (type === 'icecandidate' && typeof listener === 'function') {
                                var filtered = function(ev) {
                                    if (window.__plexohBlockFingerprinting && ev && ev.candidate && ev.candidate.candidate) {
                                        if (isBlockedIceCandidateString(ev.candidate.candidate)) {
                                            return;
                                        }
                                    }
                                    return listener.call(this, ev);
                                };
                                return origAddEvent(type, filtered, options);
                            }
                            return origAddEvent(type, listener, options);
                        };

                        try {
                            var userOnIce = null;
                            var onIceDesc = Object.getOwnPropertyDescriptor(NativeRTCPC.prototype, 'onicecandidate');
                            if (onIceDesc && typeof onIceDesc.set === 'function') {
                                Object.defineProperty(pc, 'onicecandidate', {
                                    configurable: true,
                                    get: function() { return userOnIce; },
                                    set: function(fn) {
                                        userOnIce = typeof fn === 'function' ? fn : null;
                                        var wrappedHandler = userOnIce ? function(ev) {
                                            if (window.__plexohBlockFingerprinting && ev && ev.candidate && ev.candidate.candidate) {
                                                if (isBlockedIceCandidateString(ev.candidate.candidate)) {
                                                    return;
                                                }
                                            }
                                            return userOnIce.call(this, ev);
                                        } : null;
                                        onIceDesc.set.call(pc, wrappedHandler);
                                    }
                                });
                            }
                        } catch (e) {}

                        if (typeof pc.createOffer === 'function') {
                            var origCreateOffer = pc.createOffer.bind(pc);
                            pc.createOffer = function() {
                                return origCreateOffer.apply(pc, arguments).then(sanitizeSdpDescription);
                            };
                        }
                        if (typeof pc.createAnswer === 'function') {
                            var origCreateAnswer = pc.createAnswer.bind(pc);
                            pc.createAnswer = function() {
                                return origCreateAnswer.apply(pc, arguments).then(sanitizeSdpDescription);
                            };
                        }
                        ['localDescription', 'currentLocalDescription', 'pendingLocalDescription'].forEach(function(propName) {
                            try {
                                var descProp = Object.getOwnPropertyDescriptor(NativeRTCPC.prototype, propName);
                                if (descProp && typeof descProp.get === 'function') {
                                    Object.defineProperty(pc, propName, {
                                        configurable: true,
                                        get: function() {
                                            return sanitizeSdpDescription(descProp.get.call(pc));
                                        }
                                    });
                                }
                            } catch (e) {}
                        });
                    }
                    return pc;
                };
                WrappedRTCPC.prototype = NativeRTCPC.prototype;
                window.RTCPeerConnection = WrappedRTCPC;
                if (window.webkitRTCPeerConnection) {
                    window.webkitRTCPeerConnection = WrappedRTCPC;
                }
            }
        } catch (e) {}

        try {
            if (window.navigator) {
                var hwDesc = Object.getOwnPropertyDescriptor(Navigator.prototype, 'hardwareConcurrency');
                if (!hwDesc || hwDesc.configurable) {
                    var origHw = navigator.hardwareConcurrency;
                    Object.defineProperty(navigator, 'hardwareConcurrency', {
                        configurable: true,
                        get: function() { return window.__plexohBlockFingerprinting ? 4 : origHw; }
                    });
                }
                if ('deviceMemory' in navigator) {
                    var dmDesc = Object.getOwnPropertyDescriptor(Navigator.prototype, 'deviceMemory');
                    if (!dmDesc || dmDesc.configurable) {
                        var origDm = navigator.deviceMemory;
                        Object.defineProperty(navigator, 'deviceMemory', {
                            configurable: true,
                            get: function() { return window.__plexohBlockFingerprinting ? 4 : origDm; }
                        });
                    }
                }
                if (typeof navigator.getBattery === 'function') {
                    var origGetBattery = navigator.getBattery.bind(navigator);
                    navigator.getBattery = function() {
                        if (window.__plexohBlockFingerprinting) {
                            return Promise.resolve({
                                charging: true,
                                chargingTime: 0,
                                dischargingTime: Infinity,
                                level: 1.0,
                                addEventListener: function() {},
                                removeEventListener: function() {}
                            });
                        }
                        return origGetBattery();
                    };
                }
            }
        } catch (e) {}

        function applySubtleCanvasNoise(canvas) {
            if (!window.__plexohBlockFingerprinting || !canvas) return;
            if (canvas.width <= 0 || canvas.height <= 0 || (canvas.width * canvas.height) > 262144) return;
            try {
                var ctx = canvas.getContext('2d');
                if (ctx) {
                    var img = ctx.getImageData(0, 0, 1, 1);
                    if (img && img.data && img.data.length >= 4) {
                        img.data[0] = (img.data[0] ^ (noiseSeed & 1));
                        ctx.putImageData(img, 0, 0);
                    }
                }
            } catch (e) {}
        }

        try {
            var origToDataURL = HTMLCanvasElement.prototype.toDataURL;
            HTMLCanvasElement.prototype.toDataURL = function() {
                applySubtleCanvasNoise(this);
                return origToDataURL.apply(this, arguments);
            };
            if (typeof HTMLCanvasElement.prototype.toBlob === 'function') {
                var origToBlob = HTMLCanvasElement.prototype.toBlob;
                HTMLCanvasElement.prototype.toBlob = function() {
                    applySubtleCanvasNoise(this);
                    return origToBlob.apply(this, arguments);
                };
            }
            if (window.CanvasRenderingContext2D && typeof CanvasRenderingContext2D.prototype.getImageData === 'function') {
                var origGetImageData = CanvasRenderingContext2D.prototype.getImageData;
                CanvasRenderingContext2D.prototype.getImageData = function(sx, sy, sw, sh) {
                    var imgData = origGetImageData.apply(this, arguments);
                    if (window.__plexohBlockFingerprinting && imgData && imgData.data && imgData.data.length >= 4 && (sw * sh) <= 262144) {
                        imgData.data[0] = (imgData.data[0] ^ (noiseSeed & 1));
                    }
                    return imgData;
                };
            }
        } catch (e) {}

        try {
            [window.WebGLRenderingContext, window.WebGL2RenderingContext].forEach(function(GLCtx) {
                if (!GLCtx || !GLCtx.prototype) return;
                if (typeof GLCtx.prototype.getParameter === 'function') {
                    var origGetParam = GLCtx.prototype.getParameter;
                    GLCtx.prototype.getParameter = function(pname) {
                        if (window.__plexohBlockFingerprinting) {
                            if (pname === 0x9245) return 'Google Inc.';
                            if (pname === 0x9246) return 'ANGLE (Generic Renderer)';
                        }
                        return origGetParam.apply(this, arguments);
                    };
                }
                if (typeof GLCtx.prototype.readPixels === 'function') {
                    var origReadPixels = GLCtx.prototype.readPixels;
                    GLCtx.prototype.readPixels = function(x, y, w, h, format, type, pixels) {
                        var res = origReadPixels.apply(this, arguments);
                        if (window.__plexohBlockFingerprinting && pixels && pixels.length > 0 && (w * h) <= 262144) {
                            try { pixels[0] = pixels[0] ^ (noiseSeed & 1); } catch (e) {}
                        }
                        return res;
                    };
                }
            });
        } catch (e) {}

        try {
            if (window.AudioBuffer && typeof AudioBuffer.prototype.getChannelData === 'function') {
                var origGetChannelData = AudioBuffer.prototype.getChannelData;
                AudioBuffer.prototype.getChannelData = function() {
                    var data = origGetChannelData.apply(this, arguments);
                    if (window.__plexohBlockFingerprinting && data && data.length > 0 && !data.__plexohNoised) {
                        data.__plexohNoised = true;
                        data[0] = data[0] + (noiseSeed * 1e-7);
                    }
                    return data;
                };
            }
            if (window.AnalyserNode && typeof AnalyserNode.prototype.getFloatFrequencyData === 'function') {
                var origGetFreq = AnalyserNode.prototype.getFloatFrequencyData;
                AnalyserNode.prototype.getFloatFrequencyData = function(array) {
                    var res = origGetFreq.apply(this, arguments);
                    if (window.__plexohBlockFingerprinting && array && array.length > 0) {
                        array[0] = array[0] + (noiseSeed * 1e-4);
                    }
                    return res;
                };
            }
        } catch (e) {}
    })();
""".trimIndent()

private fun buildAntiPopupScript(
    blockPopups: Boolean,
    blockBgTabs: Boolean,
    blockVideoAds: Boolean,
    blockStrictNetwork: Boolean
): String = """
    (function() {
        window.__plexohBlockPopups = $blockPopups;
        window.__plexohBlockBgTabs = $blockBgTabs;
        window.__plexohBlockVideoAds = $blockVideoAds;
        window.__plexohBlockStrictNetwork = $blockStrictNetwork;
        if (window.__plexohShieldInstalled) return;
        window.__plexohShieldInstalled = true;
        window.__plexohLastVideoPlayAt = 0;

        function isLocalBlobOrData(rawUrl) {
            if (!rawUrl || typeof rawUrl !== 'string') return false;
            var trimmed = rawUrl.trim().toLowerCase();
            return trimmed.indexOf('blob:') === 0 || trimmed.indexOf('data:') === 0;
        }

        function isBlankOrAbout(rawUrl) {
            if (rawUrl === undefined || rawUrl === null) return true;
            var trimmed = String(rawUrl).trim().toLowerCase();
            return !trimmed || trimmed === 'about:blank' || trimmed === 'about:srcdoc';
        }

        function isSameOriginResource(rawUrl) {
            if (!rawUrl || typeof rawUrl !== 'string') return false;
            var trimmed = rawUrl.trim();
            if (!trimmed || isLocalBlobOrData(trimmed) || trimmed.indexOf('javascript:') === 0 || trimmed.indexOf('about:') === 0) {
                return false;
            }
            try {
                var target = new URL(trimmed, window.location.href);
                if (target.protocol !== 'http:' && target.protocol !== 'https:') return false;
                return target.origin === window.location.origin;
            } catch (e) {
                return false;
            }
        }

        function isMediaStreamAsset(rawUrl) {
            return /\.(?:m3u8|mpd|mp4|webm|mkv|ts|m4s|mp3|m4a|flac|wav|ogg)(?:[?#]|$)/i.test(rawUrl) ||
                /(?:googlevideo\.com|fbcdn\.net|cdninstagram\.com)/i.test(rawUrl);
        }

        var STRICT_NET_JS_RE = /(?:doubleclick\.net|googlesyndication\.com|google-analytics\.com|googletagmanager\.com|hotjar\.|mixpanel\.com|segment\.(?:io|com)|amplitude\.com|clarity\.ms|popads\.net|popcash\.net|propellerads\.com|exoclick\.com|adsterra\.com|taboola\.com|outbrain\.com|mgid\.com|criteo\.|pubmatic\.com|rubiconproject\.com|openx\.net|adnxs\.com|imasdk\.googleapis\.com|springserve\.com|spotx|teads\.tv|vidazoo\.com|connatix\.com|aniview\.com|innovid\.com|\/(?:collect|beacon|telemetry|pixel|prebid|adserver|pagead|popunder|vast|vmap)(?:[/?#._-]|$))/i;

        function shouldBlockStrictFetchOrXhr(rawUrl) {
            if (!window.__plexohBlockStrictNetwork || !rawUrl) return false;
            try {
                var resolved = new URL(String(rawUrl), window.location.href);
                if (resolved.protocol !== 'http:' && resolved.protocol !== 'https:') return false;
                if (resolved.origin === window.location.origin) return false;
                if (isMediaStreamAsset(resolved.href)) return false;
                return STRICT_NET_JS_RE.test(resolved.href);
            } catch (e) {
                return false;
            }
        }

        try {
            if (typeof window.fetch === 'function') {
                var origFetch = window.fetch.bind(window);
                window.fetch = function(input, init) {
                    var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                    if (shouldBlockStrictFetchOrXhr(reqUrl)) {
                        try {
                            if (window.PlexohShieldBridge && window.PlexohShieldBridge.onStrictNetworkBlocked) {
                                window.PlexohShieldBridge.onStrictNetworkBlocked(String(reqUrl));
                            }
                        } catch (e) {}
                        if (typeof Response === 'function') {
                            return Promise.resolve(new Response('', { status: 204, statusText: 'No Content' }));
                        }
                        return Promise.reject(new Error('Blocked by Plexoh Shield'));
                    }
                    return origFetch.apply(window, arguments);
                };
            }
        } catch (e) {}

        try {
            if (window.XMLHttpRequest && XMLHttpRequest.prototype) {
                var origXhrOpen = XMLHttpRequest.prototype.open;
                var origXhrSend = XMLHttpRequest.prototype.send;
                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__plexohXhrUrl = url ? String(url) : '';
                    this.__plexohXhrBlocked = shouldBlockStrictFetchOrXhr(this.__plexohXhrUrl);
                    return origXhrOpen.apply(this, arguments);
                };
                XMLHttpRequest.prototype.send = function() {
                    if (this.__plexohXhrBlocked) {
                        try {
                            if (window.PlexohShieldBridge && window.PlexohShieldBridge.onStrictNetworkBlocked) {
                                window.PlexohShieldBridge.onStrictNetworkBlocked(this.__plexohXhrUrl || 'xhr_blocked');
                            }
                        } catch (e) {}
                        try { this.abort(); } catch (e) {}
                        return;
                    }
                    return origXhrSend.apply(this, arguments);
                };
            }
        } catch (e) {}

        function reportBlockedNavigation(kind, detail) {
            try {
                if (!window.PlexohShieldBridge) return;
                if (kind === 'video') {
                    window.PlexohShieldBridge.onVideoAdBlocked(detail || 'popup_on_play');
                } else if (kind === 'strict' && window.PlexohShieldBridge.onStrictNetworkBlocked) {
                    window.PlexohShieldBridge.onStrictNetworkBlocked(detail || window.location.origin);
                } else if (kind === 'bg') {
                    window.PlexohShieldBridge.onBackgroundTabBlocked(detail || '');
                } else {
                    window.PlexohShieldBridge.onPopupBlocked(detail || '');
                }
            } catch (e) {}
        }

        var originalOpen = window.open;
        window.open = function(url, target, features) {
            var rawStr = (url === undefined || url === null) ? '' : String(url);
            var hasActivation = navigator.userActivation ? navigator.userActivation.isActive : false;
            var recentVideoTap = window.__plexohBlockVideoAds &&
                (Date.now() - (window.__plexohLastVideoPlayAt || 0) < 1800);

            if (isLocalBlobOrData(rawStr)) {
                if (!window.__plexohBlockStrictNetwork || (hasActivation && !recentVideoTap)) {
                    return originalOpen ? originalOpen.apply(window, arguments) : null;
                }
                reportBlockedNavigation('strict', rawStr);
                return null;
            }

            if (isBlankOrAbout(rawStr)) {
                if (window.__plexohBlockPopups || recentVideoTap || (!hasActivation && window.__plexohBlockBgTabs) || (window.__plexohBlockStrictNetwork && !hasActivation)) {
                    reportBlockedNavigation(recentVideoTap ? 'video' : (hasActivation ? 'popup' : 'bg'), rawStr || 'about:blank');
                    return null;
                }
                return originalOpen ? originalOpen.apply(window, arguments) : null;
            }

            if (isSameOriginResource(rawStr)) {
                if (!window.__plexohBlockStrictNetwork || (hasActivation && !recentVideoTap)) {
                    return originalOpen ? originalOpen.apply(window, arguments) : null;
                }
                reportBlockedNavigation(recentVideoTap ? 'video' : 'strict', rawStr);
                return null;
            }

            if (recentVideoTap || window.__plexohBlockPopups || (!hasActivation && window.__plexohBlockBgTabs)) {
                reportBlockedNavigation(recentVideoTap ? 'video' : (!hasActivation && window.__plexohBlockBgTabs ? 'bg' : 'popup'), rawStr);
                return null;
            }
            return originalOpen ? originalOpen.apply(window, arguments) : null;
        };

        function evaluateAnchorAction(anchor, isTrustedClick) {
            if (!anchor) return false;
            var hasDownload = anchor.hasAttribute && anchor.hasAttribute('download');
            var rawHref = (anchor.getAttribute && anchor.getAttribute('href')) || anchor.href || '';
            var targetAttr = ((anchor.getAttribute && anchor.getAttribute('target')) || anchor.target || '').toLowerCase();
            var isNewTabTarget = targetAttr === '_blank' || targetAttr === '_new';
            var isDetached = !anchor.isConnected;
            var recentVideoTap = window.__plexohBlockVideoAds &&
                (Date.now() - (window.__plexohLastVideoPlayAt || 0) < 1800);
            var hasActivation = navigator.userActivation ? navigator.userActivation.isActive : false;

            if (hasDownload) {
                if (window.__plexohBlockStrictNetwork && (!isTrustedClick || isDetached)) {
                    reportBlockedNavigation('strict', rawHref || 'synthetic_download');
                    return true;
                }
                return false;
            }

            if (!isNewTabTarget && !isDetached) return false;

            if (isBlankOrAbout(rawHref)) {
                if (window.__plexohBlockPopups || recentVideoTap || !hasActivation) {
                    reportBlockedNavigation(recentVideoTap ? 'video' : 'popup', rawHref || 'about:blank');
                    return true;
                }
                return false;
            }

            var isSameOrigin = isSameOriginResource(rawHref) || isLocalBlobOrData(rawHref);
            if (isSameOrigin) {
                if (window.__plexohBlockStrictNetwork && (!isTrustedClick || isDetached || !hasActivation)) {
                    reportBlockedNavigation('strict', anchor.href || rawHref);
                    return true;
                }
                return false;
            }

            if (recentVideoTap ||
                (isDetached && (window.__plexohBlockPopups || window.__plexohBlockBgTabs)) ||
                ((window.__plexohBlockBgTabs || window.__plexohBlockPopups) && (!isTrustedClick || !hasActivation))
            ) {
                reportBlockedNavigation(recentVideoTap ? 'video' : (hasActivation ? 'popup' : 'bg'), anchor.href || rawHref);
                return true;
            }
            return false;
        }

        try {
            if (window.HTMLAnchorElement && HTMLAnchorElement.prototype && typeof HTMLAnchorElement.prototype.click === 'function') {
                var origAnchorClick = HTMLAnchorElement.prototype.click;
                HTMLAnchorElement.prototype.click = function() {
                    if (evaluateAnchorAction(this, false)) {
                        return;
                    }
                    return origAnchorClick.apply(this, arguments);
                };
            }
        } catch (e) {}

        function evaluateBlankFormSubmit(form, isTrustedSubmit) {
            if (!form) return false;
            var targetAttr = ((form.getAttribute && form.getAttribute('target')) || form.target || '').toLowerCase();
            if (targetAttr !== '_blank' && targetAttr !== '_new') return false;
            var actionUrl = (form.getAttribute && form.getAttribute('action')) || form.action || window.location.href;
            var recentVideoTap = window.__plexohBlockVideoAds &&
                (Date.now() - (window.__plexohLastVideoPlayAt || 0) < 1800);
            var hasActivation = navigator.userActivation ? navigator.userActivation.isActive : false;
            var isSameOrigin = isSameOriginResource(actionUrl);

            if ((!isSameOrigin && (recentVideoTap || window.__plexohBlockPopups || (!hasActivation && window.__plexohBlockBgTabs))) ||
                (isSameOrigin && window.__plexohBlockStrictNetwork && (!isTrustedSubmit || !hasActivation))
            ) {
                reportBlockedNavigation(!isSameOrigin && recentVideoTap ? 'video' : (hasActivation ? 'popup' : 'bg'), actionUrl);
                return true;
            }
            return false;
        }

        try {
            if (window.HTMLFormElement && HTMLFormElement.prototype && typeof HTMLFormElement.prototype.submit === 'function') {
                var origFormSubmit = HTMLFormElement.prototype.submit;
                HTMLFormElement.prototype.submit = function() {
                    if (evaluateBlankFormSubmit(this, false)) {
                        return;
                    }
                    return origFormSubmit.apply(this, arguments);
                };
            }
        } catch (e) {}

        document.addEventListener('submit', function(ev) {
            if (evaluateBlankFormSubmit(ev.target, !!ev.isTrusted)) {
                ev.preventDefault();
                ev.stopPropagation();
            }
        }, true);

        document.addEventListener('click', function(ev) {
            var anchor = ev.target && ev.target.closest ? ev.target.closest('a[target="_blank"], a[download]') : null;
            if (!anchor) return;
            if (evaluateAnchorAction(anchor, !!ev.isTrusted)) {
                ev.preventDefault();
                ev.stopPropagation();
            }
        }, true);
    })();
""".trimIndent()

private fun buildVideoPlayAdBlockerScript(blockVideoAds: Boolean): String = """
    (function() {
        window.__plexohBlockVideoAds = $blockVideoAds;
        if (!window.__plexohBlockVideoAds && typeof window.__plexohRestoreVideoOverlays === 'function') {
            window.__plexohRestoreVideoOverlays();
        }
        if (window.__plexohVideoAdBlockerActive) return;
        window.__plexohVideoAdBlockerActive = true;

        var neutralizedOverlays = [];
        var lastNoticeAt = 0;
        var __plexohMutating = false;

        window.__plexohRestoreVideoOverlays = function() {
            __plexohMutating = true;
            try {
                for (var i = 0; i < neutralizedOverlays.length; i++) {
                    try {
                        neutralizedOverlays[i].style.pointerEvents = '';
                        neutralizedOverlays[i].removeAttribute('data-plexoh-neutralized');
                    } catch (e) {}
                }
                neutralizedOverlays = [];
            } finally {
                __plexohMutating = false;
            }
        };

        function reportVideoAdBlocked(detail) {
            var now = Date.now();
            if (now - lastNoticeAt < 2500) return;
            lastNoticeAt = now;
            try {
                if (window.PlexohShieldBridge && window.PlexohShieldBridge.onVideoAdBlocked) {
                    window.PlexohShieldBridge.onVideoAdBlocked(detail || 'video_ad');
                }
            } catch (e) {}
        }

        function isNearVideoPlayer(target) {
            if (!target || !target.closest) return false;
            if (target.closest('video,[class*="player" i],[id*="player" i],.video-js,.jwplayer,.plyr')) {
                return true;
            }
            var videos = document.querySelectorAll('video');
            if (!videos.length || !target.getBoundingClientRect) return false;
            var tr = target.getBoundingClientRect();
            for (var i = 0; i < videos.length; i++) {
                var vr = videos[i].getBoundingClientRect();
                if (vr.width < 40 || vr.height < 40) continue;
                if (tr.right >= vr.left && tr.left <= vr.right && tr.bottom >= vr.top && tr.top <= vr.bottom) {
                    return true;
                }
            }
            return false;
        }

        function isTransparentOverlayOverVideo(el) {
            if (!el || el.tagName === 'VIDEO' || el.tagName === 'BUTTON' || el.tagName === 'INPUT' || el.tagName === 'SVG' || el.tagName === 'PATH') return false;
            if (el.getAttribute && el.getAttribute('data-plexoh-neutralized') === '1') return false;
            if (el.closest && el.closest('button,[role="button"],[class*="control" i],[class*="ytp-"],[class*="play" i],[id*="play" i],[class*="poster" i],[class*="thumb" i],[class*="vjs-"],[class*="jw-"],[class*="plyr"],[class*="art-"],[class*="dplayer"],[class*="shaka"],[aria-label],svg')) return false;
            if (typeof el.onclick === 'function' || (el.hasAttribute && (el.hasAttribute('onclick') || el.getAttribute('tabindex') === '0'))) return false;
            if (el.querySelector && el.querySelector('video,button,input,svg,img,[class*="play" i]')) return false;
            var videos = document.querySelectorAll('video');
            if (!videos.length || !el.getBoundingClientRect) return false;
            var er = el.getBoundingClientRect();
            if (er.width < 60 || er.height < 60) return false;

            var overlapsVideo = false;
            for (var i = 0; i < videos.length; i++) {
                var vr = videos[i].getBoundingClientRect();
                if (vr.width < 60 || vr.height < 60) continue;
                var overlapW = Math.min(er.right, vr.right) - Math.max(er.left, vr.left);
                var overlapH = Math.min(er.bottom, vr.bottom) - Math.max(er.top, vr.top);
                if (overlapW > vr.width * 0.65 && overlapH > vr.height * 0.65) {
                    overlapsVideo = true;
                    break;
                }
            }
            if (!overlapsVideo) return false;

            if (el.tagName === 'A') {
                var href = el.getAttribute('href') || '';
                if (!href || href === '#' || el.getAttribute('target') === '_blank' || href.indexOf('javascript:') === 0) {
                    return true;
                }
                try {
                    var linkHost = new URL(href, window.location.href).hostname;
                    if (linkHost && linkHost !== window.location.hostname) return true;
                } catch (e) {}
            }

            var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
            var text = (el.innerText || '').trim();
            if (style && !text) {
                var bg = style.backgroundColor || '';
                var transparent = style.opacity === '0' || bg === 'transparent' || bg === 'rgba(0, 0, 0, 0)';
                if (transparent && (style.position === 'absolute' || style.position === 'fixed')) {
                    return true;
                }
            }
            return false;
        }

        function handlePlayerInteraction(ev) {
            if (!window.__plexohBlockVideoAds) return;
            var target = ev.target;
            if (isNearVideoPlayer(target)) {
                window.__plexohLastVideoPlayAt = Date.now();
            }
            if (isTransparentOverlayOverVideo(target)) {
                ev.preventDefault();
                ev.stopPropagation();
                ev.stopImmediatePropagation();
                __plexohMutating = true;
                try {
                    target.setAttribute('data-plexoh-neutralized', '1');
                    target.style.pointerEvents = 'none';
                    neutralizedOverlays.push(target);
                } catch (e) {}
                __plexohMutating = false;
                reportVideoAdBlocked('overlay_on_play');
                var videos = document.querySelectorAll('video');
                for (var i = 0; i < videos.length; i++) {
                    var vr = videos[i].getBoundingClientRect();
                    if (vr.width >= 60 && vr.height >= 60 && videos[i].paused) {
                        try { videos[i].play(); } catch (e) {}
                        break;
                    }
                }
            }
        }

        document.addEventListener('pointerdown', handlePlayerInteraction, true);
        document.addEventListener('touchstart', handlePlayerInteraction, true);
        document.addEventListener('click', handlePlayerInteraction, true);

        var AD_VIDEO_URL_RE = /(?:doubleclick\.net|googlesyndication\.com|2mdn\.net|imasdk\.googleapis\.com|springserve\.com|spotx|teads\.tv|vidazoo\.com|connatix\.com|aniview\.com|innovid\.com|vidoomy\.com|exoclick\.com|adsterra\.com|propellerads\.com|trafficjunky\.net|juicyads\.com|\/(?:vast|vmap|preroll|midroll|postroll|advideo|ads)\/|[&?](?:adformat|oad|ad_type=video))/i;

        function isAdVideoElement(video) {
            if (!video) return false;
            var ytPlayer = document.getElementById('movie_player');
            if (ytPlayer && (ytPlayer.classList.contains('ad-showing') || ytPlayer.classList.contains('ad-interrupting')) && ytPlayer.contains(video)) {
                return true;
            }
            if (video.closest && video.closest('.ima-ad-container,[class*="vast-" i],[class*="preroll" i],[id*="ima_" i],[data-ad-slot]')) {
                return true;
            }
            var src = video.currentSrc || video.getAttribute('src') || '';
            return !!(src && AD_VIDEO_URL_RE.test(src));
        }

        var lastSkipCheckAt = 0;
        function clickSkipButtons() {
            if (!window.__plexohBlockVideoAds) return;
            var now = Date.now();
            if (now - lastSkipCheckAt < 350) return;
            lastSkipCheckAt = now;
            var selectors = [
                '.ytp-ad-skip-button',
                '.ytp-ad-skip-button-modern',
                '.ytp-skip-ad-button',
                '.vjs-ad-skip',
                '.jw-skip',
                '[class*="skip-ad" i]',
                '[class*="skipAd" i]'
            ];
            for (var s = 0; s < selectors.length; s++) {
                var btn = document.querySelector(selectors[s]);
                if (btn && btn.offsetParent !== null) {
                    try {
                        btn.click();
                        reportVideoAdBlocked('skip_button');
                    } catch (e) {}
                }
            }
        }

        function handleAdVideo(video, fromTimeUpdate) {
            if (!window.__plexohBlockVideoAds || !video) return;
            var now = Date.now();
            if (fromTimeUpdate && video.__plexohLastAdCheckAt && (now - video.__plexohLastAdCheckAt < 450)) {
                return;
            }
            video.__plexohLastAdCheckAt = now;
            if (!isAdVideoElement(video)) return;
            try {
                video.muted = true;
                if (isFinite(video.duration) && video.duration > 0 && video.duration <= 180) {
                    if (video.currentTime < video.duration - 0.15) {
                        video.currentTime = video.duration;
                    }
                } else if (!video.closest || !video.closest('#movie_player')) {
                    video.pause();
                }
                clickSkipButtons();
                reportVideoAdBlocked(video.currentSrc || 'preroll_video_ad');
            } catch (e) {}
        }

        ['play', 'playing', 'loadedmetadata', 'timeupdate'].forEach(function(evt) {
            var isTimeUpdate = (evt === 'timeupdate');
            document.addEventListener(evt, function(e) {
                if (e.target && e.target.tagName === 'VIDEO') {
                    handleAdVideo(e.target, isTimeUpdate);
                }
            }, true);
        });

        var ytObserverTimer = null;
        var ytRafScheduled = false;
        function scheduleAdCheck() {
            if (!window.__plexohBlockVideoAds || ytObserverTimer !== null || ytRafScheduled) return;
            ytRafScheduled = true;
            var run = function() {
                ytRafScheduled = false;
                ytObserverTimer = window.setTimeout(function() {
                    ytObserverTimer = null;
                    var vids = document.querySelectorAll('video');
                    if (!vids.length) return;
                    clickSkipButtons();
                    for (var i = 0; i < vids.length; i++) {
                        handleAdVideo(vids[i], false);
                    }
                }, 400);
            };
            if (typeof window.requestAnimationFrame === 'function') {
                window.requestAnimationFrame(run);
            } else {
                run();
            }
        }

        function isRelevantAdMutation(mutation) {
            var t = mutation.target;
            if (t && t.getAttribute && t.getAttribute('data-plexoh-neutralized') === '1') return false;
            if (mutation.type === 'attributes') {
                if (!t || !t.tagName) return false;
                var tag = t.tagName;
                if (tag === 'VIDEO' || tag === 'IFRAME' || t.id === 'movie_player') return true;
                var cls = typeof t.className === 'string' ? t.className : '';
                return /(?:ad|vast|preroll|skip|player|ima)/i.test(cls);
            }
            if (mutation.type === 'childList' && mutation.addedNodes && mutation.addedNodes.length > 0) {
                for (var i = 0; i < mutation.addedNodes.length; i++) {
                    var node = mutation.addedNodes[i];
                    if (node.nodeType === 1) return true;
                }
            }
            return false;
        }

        if (document.documentElement) {
            new MutationObserver(function(mutations) {
                if (__plexohMutating || !window.__plexohBlockVideoAds) return;
                for (var i = 0; i < mutations.length; i++) {
                    if (isRelevantAdMutation(mutations[i])) {
                        scheduleAdCheck();
                        break;
                    }
                }
            }).observe(document.documentElement, {
                subtree: true,
                childList: true,
                attributes: true,
                attributeFilter: ['class', 'src']
            });
        }
    })();
""".trimIndent()

private fun buildInternalVideoPlayerScript(enabled: Boolean): String = """
    (function() {
        window.__plexohInternalPlayerEnabled = $enabled;
        if (!$enabled || window.__plexohInternalPlayerInstalled) return;
        window.__plexohInternalPlayerInstalled = true;

        function attach(video) {
            if (!video || video.__plexohInternalPlayerBound) return;
            video.__plexohInternalPlayerBound = true;
            video.addEventListener('play', function() {
                if (!window.__plexohInternalPlayerEnabled) return;
                var now = Date.now();
                if (video.__plexohInternalPlayerLastRequest && now - video.__plexohInternalPlayerLastRequest < 1500) return;
                var mediaUrl = video.currentSrc || video.src || '';
                if (!/^https?:\\/\\//i.test(mediaUrl)) return;
                video.__plexohInternalPlayerLastRequest = now;
                try {
                    var bridge = window.PlexohShieldBridge;
                    if (bridge && typeof bridge.onInternalVideoPlayRequested === 'function') {
                        Promise.resolve(bridge.onInternalVideoPlayRequested(mediaUrl)).then(function(handled) {
                            if (handled) {
                                try { video.pause(); } catch (ignored) {}
                            }
                        });
                    }
                } catch (ignored) {}
            }, true);
        }

        function scan(root) {
            if (!root) return;
            if (root.tagName && root.tagName.toLowerCase() === 'video') attach(root);
            if (root.querySelectorAll) {
                var videos = root.querySelectorAll('video');
                for (var i = 0; i < videos.length; i++) attach(videos[i]);
            }
        }

        scan(document);
        try {
            new MutationObserver(function(records) {
                for (var i = 0; i < records.length; i++) {
                    var nodes = records[i].addedNodes || [];
                    for (var j = 0; j < nodes.length; j++) {
                        if (nodes[j].nodeType === 1) scan(nodes[j]);
                    }
                }
            }).observe(document.documentElement || document, { childList: true, subtree: true });
        } catch (ignored) {}
    })();
""".trimIndent()

private fun buildPassiveMediaObserverScript(): String = """
    (function() {
        if (window.__plexohPassiveScannerActive) return;
        window.__plexohPassiveScannerActive = true;
        var reported = new Set();

        function toAbsUrl(raw) {
            if (!raw || typeof raw !== 'string') return '';
            var trimmed = raw.trim();
            if (!trimmed || trimmed.startsWith('data:') || trimmed.startsWith('blob:') || trimmed.startsWith('javascript:')) return '';
            try {
                var u = new URL(trimmed, window.location.href);
                if (u.protocol !== 'http:' && u.protocol !== 'https:') return '';
                return u.href;
            } catch (e) {
                return '';
            }
        }

        function resolveBestFromSrcset(srcset) {
            if (!srcset) return '';
            var parts = srcset.split(',');
            var bestUrl = '';
            var bestScore = 0;
            for (var i = 0; i < parts.length; i++) {
                var tokens = parts[i].trim().split(/\s+/);
                if (!tokens[0]) continue;
                var candidate = toAbsUrl(tokens[0]);
                if (!candidate) continue;
                var descriptor = tokens[1] || '';
                var score = 1;
                if (/(\d+)w$/i.test(descriptor)) {
                    score = parseInt(descriptor, 10) || 1;
                } else if (/([\d.]+)x$/i.test(descriptor)) {
                    score = Math.round((parseFloat(descriptor) || 1) * 1000);
                }
                if (score >= bestScore) {
                    bestScore = score;
                    bestUrl = candidate;
                }
            }
            return bestUrl;
        }

        function emit(url, kind, title, mime, thumb, w, h, durationSec) {
            var abs = toAbsUrl(url);
            if (!abs || !window.PlexohShieldBridge) return;
            var key = kind + '|' + abs + '|' + (w || 0) + 'x' + (h || 0) + '|' + (durationSec || 0);
            if (reported.has(key)) return;
            reported.add(key);
            if (reported.size > 400) {
                var trimmed = 0;
                for (var iter = reported.values(), step = iter.next(); !step.done && trimmed < 150; step = iter.next()) {
                    reported.delete(step.value);
                    trimmed++;
                }
            }
            window.PlexohShieldBridge.onDomMediaDetected(
                abs,
                kind,
                title || document.title || '',
                mime || '',
                toAbsUrl(thumb) || '',
                w || 0,
                h || 0,
                durationSec || 0
            );
        }

        function getPagePoster() {
            var ogImg = document.querySelector('meta[property="og:image"],meta[name="twitter:image"],link[rel="image_src"]');
            var ogUrl = ogImg ? (ogImg.content || ogImg.href || '') : '';
            var firstVideo = document.querySelector('video[poster]');
            var vPoster = firstVideo ? (firstVideo.getAttribute('poster') || '') : '';
            var resolved = toAbsUrl(vPoster) || toAbsUrl(ogUrl);
            if (resolved && window.PlexohShieldBridge) {
                window.PlexohShieldBridge.onPageMetadataDetected(resolved);
            }
            return resolved;
        }

        var passiveTimer = null;
        var passiveRaf = false;
        function scheduleScan() {
            if (passiveTimer !== null || passiveRaf) return;
            passiveRaf = true;
            var run = function() {
                passiveRaf = false;
                passiveTimer = window.setTimeout(function() {
                    passiveTimer = null;
                    scanDomMedia();
                }, 700);
            };
            if (typeof window.requestAnimationFrame === 'function') {
                window.requestAnimationFrame(run);
            } else {
                run();
            }
        }

        function scanDomMedia() {
            var pagePoster = getPagePoster();

            // 1. OpenGraph & Twitter video meta tags
            var videoMetas = document.querySelectorAll('meta[property="og:video"],meta[property="og:video:url"],meta[property="og:video:secure_url"],meta[name="twitter:player:stream"]');
            for (var i = 0; i < videoMetas.length; i++) {
                var content = videoMetas[i].content;
                if (content) emit(content, 'VIDEO', document.title, '', pagePoster, 0, 0, 0);
            }

            // 2. HTML5 <video> elements & nested <source> tags (even before clicking Play!)
            var videos = document.querySelectorAll('video');
            for (var vIdx = 0; vIdx < videos.length; vIdx++) {
                var v = videos[vIdx];
                if (!v.__plexohBound) {
                    v.__plexohBound = true;
                    v.addEventListener('loadedmetadata', scheduleScan);
                }
                var vTitle = v.getAttribute('title') || v.getAttribute('aria-label') || document.title;
                var vPoster = v.getAttribute('poster') || pagePoster;
                var vW = v.videoWidth || parseInt(v.getAttribute('width') || '0', 10) || 0;
                var vH = v.videoHeight || parseInt(v.getAttribute('height') || '0', 10) || 0;
                var vDur = (isFinite(v.duration) && v.duration > 0) ? Math.round(v.duration) : 0;

                var directSources = [v.currentSrc, v.getAttribute('src'), v.getAttribute('data-src')];
                for (var sIdx = 0; sIdx < directSources.length; sIdx++) {
                    if (directSources[sIdx]) {
                        emit(directSources[sIdx], 'VIDEO', vTitle, '', vPoster, vW, vH, vDur);
                    }
                }
                var childSources = v.querySelectorAll('source');
                for (var cIdx = 0; cIdx < childSources.length; cIdx++) {
                    var cs = childSources[cIdx];
                    var cSrc = cs.getAttribute('src') || cs.getAttribute('data-src');
                    if (cSrc) {
                        emit(cSrc, 'VIDEO', vTitle, cs.getAttribute('type') || '', vPoster, vW, vH, vDur);
                    }
                }
            }

            // 3. HTML5 <audio> elements
            var audios = document.querySelectorAll('audio');
            for (var aIdx = 0; aIdx < audios.length; aIdx++) {
                var a = audios[aIdx];
                var aDur = (isFinite(a.duration) && a.duration > 0) ? Math.round(a.duration) : 0;
                var aSrc = a.currentSrc || a.getAttribute('src') || a.getAttribute('data-src');
                if (aSrc) emit(aSrc, 'AUDIO', a.getAttribute('title') || document.title, '', pagePoster, 0, 0, aDur);
                var aChildren = a.querySelectorAll('source');
                for (var ac = 0; ac < aChildren.length; ac++) {
                    var acSrc = aChildren[ac].getAttribute('src');
                    if (acSrc) emit(acSrc, 'AUDIO', document.title, aChildren[ac].getAttribute('type') || '', pagePoster, 0, 0, aDur);
                }
            }

            // 4. JSON-LD & inline player manifests (.m3u8, .mpd, .mp4)
            var jsonLds = document.querySelectorAll('script[type="application/ld+json"]');
            for (var j = 0; j < jsonLds.length; j++) {
                var ldNode = jsonLds[j];
                if (ldNode.__plexohJsonScanned) continue;
                ldNode.__plexohJsonScanned = true;
                try {
                    var rawJson = ldNode.textContent || '';
                    if (rawJson.length > 120000) continue;
                    var urlMatches = rawJson.match(/https?:\/\/[^"'\s<>\\]+\.(?:m3u8|mpd|mp4|webm|m4a|mp3)(?:\?[^"'\s<>\\]*)?/gi);
                    if (urlMatches) {
                        for (var m = 0; m < Math.min(urlMatches.length, 10); m++) {
                            emit(urlMatches[m], 'VIDEO', document.title, '', pagePoster, 0, 0, 0);
                        }
                    }
                } catch (e) {}
            }

            // 5. High-resolution <img>, srcset & <picture> images
            var imgs = document.querySelectorAll('img');
            var imgCount = 0;
            for (var imIdx = 0; imIdx < imgs.length && imgCount < 60; imIdx++) {
                var img = imgs[imIdx];
                if (!img.__plexohImgBound) {
                    img.__plexohImgBound = true;
                    img.addEventListener('load', scheduleScan);
                }
                var nw = img.naturalWidth || parseInt(img.getAttribute('width') || '0', 10) || 0;
                var nh = img.naturalHeight || parseInt(img.getAttribute('height') || '0', 10) || 0;
                var bestSrc = resolveBestFromSrcset(img.getAttribute('srcset') || img.getAttribute('data-srcset')) ||
                    img.getAttribute('data-original') ||
                    img.getAttribute('data-full-url') ||
                    img.getAttribute('data-src') ||
                    img.currentSrc ||
                    img.getAttribute('src') || '';
                if (!bestSrc) continue;
                var maxSide = Math.max(nw, nh);
                var minSide = Math.min(nw, nh);
                if (nw > 0 && nh > 0 && (maxSide < 320 || minSide < 220)) continue;
                var imgTitle = (img.getAttribute('alt') || img.getAttribute('title') || document.title || '').trim();
                emit(bestSrc, 'IMAGE', imgTitle, '', bestSrc, nw, nh, 0);
                imgCount++;
            }
        }

        function isMediaMutation(mutation) {
            if (mutation.type === 'attributes') {
                var t = mutation.target;
                return !!(t && (t.tagName === 'VIDEO' || t.tagName === 'AUDIO' || t.tagName === 'SOURCE' || t.tagName === 'IMG'));
            }
            if (mutation.addedNodes && mutation.addedNodes.length > 0) {
                for (var i = 0; i < mutation.addedNodes.length; i++) {
                    var n = mutation.addedNodes[i];
                    if (n.nodeType === 1) return true;
                }
            }
            return false;
        }

        window.addEventListener('scroll', scheduleScan, { passive: true, capture: true });
        window.addEventListener('yt-navigate-finish', scheduleScan);
        if (document.documentElement) {
            new MutationObserver(function(mutations) {
                for (var i = 0; i < mutations.length; i++) {
                    if (isMediaMutation(mutations[i])) {
                        scheduleScan();
                        break;
                    }
                }
            }).observe(document.documentElement, {
                subtree: true,
                childList: true,
                attributes: true,
                attributeFilter: ['src', 'srcset', 'poster']
            });
        }
        scanDomMedia();
    })();
""".trimIndent()
