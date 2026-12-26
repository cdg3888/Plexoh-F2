package com.cdgapp.plexoh.capture

import com.cdgapp.plexoh.data.diagnostics.DiagnosticRedactor
import kotlinx.coroutines.CancellationException

/**
 * Builds a safe persisted analysis error. Cancellation is control flow, not a failed analysis.
 */
internal object CaptureAnalysisFailurePolicy {
    fun message(error: Throwable, exhausted: Boolean, maxAttempts: Int): String {
        if (error is CancellationException) throw error
        val cleanMessage = DiagnosticRedactor.redact(
            error.message?.takeIf { it.isNotBlank() } ?: "No se pudieron obtener metadatos"
        )
        return if (exhausted) {
            "Análisis agotado después de $maxAttempts intentos: $cleanMessage"
        } else {
            cleanMessage
        }
    }
}
