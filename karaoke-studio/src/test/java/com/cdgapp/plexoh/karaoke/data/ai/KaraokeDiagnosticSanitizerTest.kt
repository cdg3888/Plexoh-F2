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
}
