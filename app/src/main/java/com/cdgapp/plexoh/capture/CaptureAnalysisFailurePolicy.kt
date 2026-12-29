package com.cdgapp.plexoh.capture

import com.cdgapp.plexoh.data.diagnostics.DiagnosticRedactor
import kotlinx.coroutines.CancellationException

/**
 * Builds a safe persisted analysis error. Cancellation is control flow, not a failed analysis.
 */
internal object CaptureAnalysisFailurePolicy {
    /** Reverts only the attempt owned by the cancelled analysis, preserving earlier failures. */
    fun rollbackAttempt(attempts: MutableMap<String, Int>, id: String, attempt: Int) {
        if (attempt <= 0) return
        synchronized(attempts) {
            if (attempts[id] != attempt) return
            if (attempt == 1) attempts.remove(id) else attempts[id] = attempt - 1
        }
    }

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
