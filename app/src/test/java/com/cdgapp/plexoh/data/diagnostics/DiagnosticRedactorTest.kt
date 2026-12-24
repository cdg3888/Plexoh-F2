package com.cdgapp.plexoh.data.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticRedactorTest {
    @Test
    fun redactsAuthorizationCookiesAndCommonSecretAssignments() {
        val input = "Authorization: Bearer ghp_SecretToken Cookie: sid=secret; theme=dark api_key=abc123 password='my password'"
        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("ghp_SecretToken"))
        assertFalse(output.contains("sid=secret"))
        assertFalse(output.contains("abc123"))
        assertFalse(output.contains("my password"))
        assertFalse(output.contains("theme=dark"))
        assertTrue(output.contains("[REDACTED]"))
    }

    @Test
    fun redactsSecretsInUrlsButPreservesOrdinaryQueryParameters() {
        val input = "Request https://example.com/video?id=123&access_token=secret-value&quality=720"
        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("secret-value"))
        assertTrue(output.contains("id=123"))
        assertTrue(output.contains("quality=720"))
        assertTrue(output.contains("access_token=[REDACTED]"))
    }

    @Test
    fun redactsSignedUrlParametersAndPreservesNonSensitiveParameters() {
        val input = "https://cdn.example/video.m3u8?sig=secret-a&X-Amz-Signature=secret-b&hdnea=secret-c&quality=720"
        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("secret-a"))
        assertFalse(output.contains("secret-b"))
        assertFalse(output.contains("secret-c"))
        assertTrue(output.contains("sig=[REDACTED]"))
        assertTrue(output.contains("X-Amz-Signature=[REDACTED]"))
        assertTrue(output.contains("hdnea=[REDACTED]"))
        assertTrue(output.contains("quality=720"))
    }

    @Test
    fun redactsCredentialsEmbeddedInUrlAuthority() {
        val output = DiagnosticRedactor.redact("https://user:pass@example.com/private")
        assertEquals("https://[REDACTED]@example.com/private", output)
    }

    @Test
    fun redactsAuthAndBearerTokenQueryAliases() {
        val input = "https://example.com/video?auth_token=secret-a&bearer_token=secret-b&oauth-token=secret-c&quality=720"
        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("secret-a"))
        assertFalse(output.contains("secret-b"))
        assertFalse(output.contains("secret-c"))
        assertTrue(output.contains("auth_token=[REDACTED]"))
        assertTrue(output.contains("bearer_token=[REDACTED]"))
        assertTrue(output.contains("oauth-token=[REDACTED]"))
        assertTrue(output.contains("quality=720"))
    }

    @Test
    fun redactsEntireCookieHeaderWithoutLeakingLaterCookiePairs() {
        val input = "Cookie: sid=secret-session; sessionid=secret-session-2; theme=dark\\nnext=visible"
        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("secret-session"))
        assertFalse(output.contains("theme=dark"))
        assertTrue(output.contains("Cookie: [REDACTED]"))
        assertTrue(output.contains("next=visible"))
    }
}
