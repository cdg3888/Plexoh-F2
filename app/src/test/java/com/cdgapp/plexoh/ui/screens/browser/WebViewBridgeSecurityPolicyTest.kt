package com.cdgapp.plexoh.ui.screens.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewBridgeSecurityPolicyTest {
    @Test
    fun bridgeIsInjectedOnlyIntoHttpAndHttpsOrigins() {
        assertTrue(PLEXOH_WEB_MESSAGE_ORIGIN_RULES.contains("http://*"))
        assertTrue(PLEXOH_WEB_MESSAGE_ORIGIN_RULES.contains("https://*"))
        assertFalse(PLEXOH_WEB_MESSAGE_ORIGIN_RULES.contains("*"))
        assertFalse(PLEXOH_WEB_MESSAGE_ORIGIN_RULES.contains("file://*"))
        assertFalse(PLEXOH_WEB_MESSAGE_ORIGIN_RULES.contains("content://*"))
    }

    @Test
    fun acceptsMatchingMainFrameOriginAndDefaultPorts() {
        assertTrue(isTrustedWebViewBridgeCaller("https://EXAMPLE.com/watch?v=1", "https://example.com", true, "onBlobChunkStarted"))
        assertTrue(isTrustedWebViewBridgeCaller("https://example.com:443/watch", "https://example.com", true, "onInternalVideoPlayRequested"))
    }

    @Test
    fun rejectsCrossOriginSchemeHostAndPort() {
        val page = "https://example.com/watch"
        assertFalse(isTrustedWebViewBridgeCaller(page, "http://example.com", true, "onInternalVideoPlayRequested"))
        assertFalse(isTrustedWebViewBridgeCaller(page, "https://sub.example.com", true, "onInternalVideoPlayRequested"))
        assertFalse(isTrustedWebViewBridgeCaller(page, "https://attacker.example", true, "onInternalVideoPlayRequested"))
        assertFalse(isTrustedWebViewBridgeCaller(page, "https://example.com:8443", true, "onInternalVideoPlayRequested"))
    }

    @Test
    fun onlyPassiveMediaAndShieldEventsAreAllowedFromSameOriginIframes() {
        assertTrue(isTrustedWebViewBridgeCaller("https://example.com/watch", "https://example.com", false, "onDomMediaDetected"))
        assertFalse(isTrustedWebViewBridgeCaller("https://example.com/watch", "https://example.com", false, "onInternalVideoPlayRequested"))
        assertFalse(isTrustedWebViewBridgeCaller("https://example.com/watch", "https://example.com", false, "onBlobChunkPart"))
    }

    @Test
    fun onlyForwardsCookiesWithinTheSameSiteAndDoesNotMergeDifferentIpHosts() {
        assertTrue(isSameWebViewSite("https://www.example.com/watch", "https://cdn.example.com/video.mp4"))
        assertTrue(isSameWebViewSite("https://www.example.co.uk/watch", "https://cdn.example.co.uk/video.mp4"))
        assertFalse(isSameWebViewSite("https://evil.example", "https://instagram.com/p/123"))
        assertFalse(isSameWebViewSite("http://127.0.0.1:8080/", "http://127.0.0.2:8080/video"))
        assertTrue(isSameWebViewSite("http://127.0.0.1:8080/", "http://127.0.0.1:8080/video"))
        assertFalse(isSameWebViewSite("about:blank", "https://example.com/video"))
    }

    @Test
    fun popupBridgeAllowsBlobTransferButNotMainTabStateMutation() {
        assertTrue(isAllowedPopupBridgeMethod("onBlobChunkPart"))
        assertTrue(isAllowedPopupBridgeMethod("onBlobChunkCompleted"))
        assertTrue(isAllowedPopupBridgeMethod("onPopupBlocked"))
        assertFalse(isAllowedPopupBridgeMethod("onSpaUrlChanged"))
        assertFalse(isAllowedPopupBridgeMethod("onInternalVideoPlayRequested"))
        assertFalse(isAllowedPopupBridgeMethod("onDomMediaDetected"))
    }

    @Test
    fun popupOriginIsValidatedAgainstItsOwnDocument() {
        assertTrue(
            isTrustedWebViewBridgeCaller(
                pageUrl = "https://download.example/file",
                sourceOrigin = "https://download.example",
                isMainFrame = true,
                method = "onBlobChunkStarted"
            )
        )
    }

    @Test
    fun rejectsOpaqueInvalidAndCredentialBearingOrigins() {
        assertFalse(isTrustedWebViewBridgeCaller(null, "https://example.com", true, "onInternalVideoPlayRequested"))
        assertFalse(isTrustedWebViewBridgeCaller("about:blank", "null", true, "onInternalVideoPlayRequested"))
        assertFalse(isTrustedWebViewBridgeCaller("https://user:pass@example.com/", "https://example.com", true, "onInternalVideoPlayRequested"))
        assertFalse(isTrustedWebViewBridgeCaller("https://example.com/", "javascript://example.com", true, "onInternalVideoPlayRequested"))
    }

    @Test
    fun bridgeShimGuardsNativePostMessageWithMatchingTryCatch() {
        val script = buildBridgeShimScript()
        val bridgeDeclaration = script.indexOf("var activeBridge = window.PlexohNativeBridge;")
        val nativeCall = script.indexOf(
            "activeBridge.postMessage(JSON.stringify({ id: id, method: method, args: args }));"
        )
        val catchBlock = script.indexOf("} catch (ignored) {", nativeCall)

        assertTrue("Native bridge declaration must exist", bridgeDeclaration >= 0)
        assertTrue("Native bridge call must exist after its declaration", nativeCall > bridgeDeclaration)
        assertTrue("Native bridge call must be inside a try block", script.lastIndexOf("try {", bridgeDeclaration) >= 0)
        assertTrue("Native bridge failure handler must follow the call", catchBlock > nativeCall)
    }
}
