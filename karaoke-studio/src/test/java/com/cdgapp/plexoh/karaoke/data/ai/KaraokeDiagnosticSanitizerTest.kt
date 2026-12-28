package com.cdgapp.plexoh.karaoke.data.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeDiagnosticSanitizerTest {
    @Test
    fun redactsUrlsSecretsAndCommonLocalPaths() {
        val raw = "GET https://media.example/stream?token=private " +
            "Cookie: session=private /storage/emulated/0/Download/Plexoh/song.flac"

        val safe = sanitizeKaraokeDiagnosticText(raw)

        assertFalse(safe.contains("media.example"))
        assertFalse(safe.contains("token=private"))
        assertFalse(safe.contains("session=private"))
        assertFalse(safe.contains("/storage/emulated/0/Download"))
        assertTrue(safe.contains("[URL]"))
        assertTrue(safe.contains("[RUTA_LOCAL]"))
        assertTrue(safe.contains("[REDACTED]"))
    }

    @Test
    fun redactsBearerTokenAndProxyAuthorizationValue() {
        val safe = sanitizeKaraokeDiagnosticText(
            "Authorization: Bearer bearer-secret Proxy-Authorization: Basic proxy-secret"
        )

        assertFalse(safe.contains("bearer-secret"))
        assertFalse(safe.contains("proxy-secret"))
        assertTrue(safe.contains("Authorization=[REDACTED]"))
        assertTrue(safe.contains("Proxy-Authorization=[REDACTED]"))
    }

    @Test
    fun redactsAllCookiePairsWithoutHidingFollowingLocalPath() {
        val safe = sanitizeKaraokeDiagnosticText(
            "Cookie: session=private; theme=secret /storage/emulated/0/Download/song.flac"
        )

        assertFalse(safe.contains("session=private"))
        assertFalse(safe.contains("theme=secret"))
        assertTrue(safe.contains("[REDACTED]"))
        assertTrue(safe.contains("[RUTA_LOCAL]"))
    }
}
