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
        val input = "Cookie: sid=secret-session; sessionid=secret-session-2; theme=dark\nnext=visible"
        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("secret-session"))
        assertFalse(output.contains("theme=dark"))
        assertTrue(output.contains("Cookie: [REDACTED]"))
        assertTrue(output.contains("next=visible"))
    }
    @Test
    fun redactsCredentialTicketSecretAndSessionAliasesButPreservesOrdinaryParameters() {
        val input = "https://example.com/video?ticket=ticket-secret&credential=credential-secret&secret=bare-secret&session=session-secret&session_token=session-token-secret&sid=sid-secret&api_token=api-token-secret&quality=720&id=123"
        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("ticket-secret"))
        assertFalse(output.contains("credential-secret"))
        assertFalse(output.contains("bare-secret"))
        assertFalse(output.contains("session-secret"))
        assertFalse(output.contains("session-token-secret"))
        assertFalse(output.contains("sid-secret"))
        assertFalse(output.contains("api-token-secret"))
        assertTrue(output.contains("ticket=[REDACTED]"))
        assertTrue(output.contains("credential=[REDACTED]"))
        assertTrue(output.contains("secret=[REDACTED]"))
        assertTrue(output.contains("session=[REDACTED]"))
        assertTrue(output.contains("session_token=[REDACTED]"))
        assertTrue(output.contains("sid=[REDACTED]"))
        assertTrue(output.contains("api_token=[REDACTED]"))
        assertTrue(output.contains("quality=720"))
        assertTrue(output.contains("id=123"))
    }


    @Test
    fun redactsSignedCredentialsFromCastErrorMessages() {
        val input = "HTTP 403 for https://cdn.example/video.m3u8?X-Amz-Signature=private-signature&hdnea=private-hdnea&quality=720 Cookie: session=private-cookie"
        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("private-signature"))
        assertFalse(output.contains("private-hdnea"))
        assertFalse(output.contains("private-cookie"))
        assertTrue(output.contains("X-Amz-Signature=[REDACTED]"))
        assertTrue(output.contains("hdnea=[REDACTED]"))
        assertTrue(output.contains("quality=720"))
        assertTrue(output.contains("Cookie: [REDACTED]"))
    }

    
    @Test
    fun redactsQuotedJsonCredentialKeysAndPreservesJsonValueQuotes() {
        val input = """{"token":"json-secret","Authorization":"Bearer json-bearer-secret","Cookie":"sid=json-cookie; theme=dark","quality":720}"""

        val output = DiagnosticRedactor.redact(input)

        assertFalse(output.contains("json-secret"))
        assertFalse(output.contains("json-bearer-secret"))
        assertFalse(output.contains("json-cookie"))
        assertFalse(output.contains("theme=dark"))
        assertTrue(output.contains("\"token\":\"[REDACTED]\""))
        assertTrue(output.contains("\"Authorization\":\"[REDACTED]\""))
        assertTrue(output.contains("\"Cookie\":\"[REDACTED]\""))
        assertTrue(output.contains("\"quality\":720"))
    }
}
