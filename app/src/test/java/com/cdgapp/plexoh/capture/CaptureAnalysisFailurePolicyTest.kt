package com.cdgapp.plexoh.capture

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class CaptureAnalysisFailurePolicyTest {
    @Test
    fun redactsSensitiveQueryValuesBeforePersistingFailure() {
        val message = CaptureAnalysisFailurePolicy.message(
            IllegalStateException("Fallo en https://media.example/video?access_token=top-secret&quality=720"),
            exhausted = false,
            maxAttempts = 3
        )

        assertFalse(message.contains("top-secret"))
        assertEquals(
            "Fallo en https://media.example/video?access_token=[REDACTED]&quality=720",
            message
        )
    }

    @Test
    fun exhaustedMessageUsesSanitizedCauseText() {
        val message = CaptureAnalysisFailurePolicy.message(
            IllegalStateException("Cookie: sid=private-session"),
            exhausted = true,
            maxAttempts = 3
        )

        assertFalse(message.contains("private-session"))
        assertEquals(
            "Análisis agotado después de 3 intentos: Cookie: [REDACTED]",
            message
        )
    }

    @Test
    fun cancellationIsPropagatedInsteadOfPersistedAsFailure() {
        try {
            CaptureAnalysisFailurePolicy.message(
                CancellationException("cancelled"),
                exhausted = false,
                maxAttempts = 3
            )
            fail("CancellationException must propagate")
        } catch (expected: CancellationException) {
            assertEquals("cancelled", expected.message)
        }
    }
}
