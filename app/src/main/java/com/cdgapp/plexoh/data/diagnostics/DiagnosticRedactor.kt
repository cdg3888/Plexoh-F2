package com.cdgapp.plexoh.data.diagnostics

/**
 * Redacts common credentials and session material before diagnostics are stored or exported.
 * Ordinary URLs and non-sensitive query parameters remain useful for troubleshooting.
 */
internal object DiagnosticRedactor {
    private val authorizationHeader = Regex("""(?i)\b(authorization|proxy-authorization)\s*[:=]\s*(?:(?:bearer|basic)\s+)?[^\s,;]+""")
    private val setCookieHeader = Regex("""(?i)\b(set-cookie)\s*[:=]\s*[^\r\n]*""")
    private val cookieHeader = Regex("""(?i)\b(cookie)\s*[:=]\s*[^\r\n]*""")
    private val sensitiveAssignment = Regex(
        """(?i)(["']?)(password|passwd|pwd|token|access[_-]?token|refresh[_-]?token|id[_-]?token|auth[_-]?token|bearer[_-]?token|oauth[_-]?token|api[_-]?token|x-api-token|client[_-]?secret|secret|credential|credentials|ticket|session(?:[_-]?(?:id|token|key))?|sid|api[_-]?key|apikey|auth|authorization|proxy-authorization|set-cookie|cookie|(?:x-amz|x-goog)-[a-z0-9_-]+|sig|signature|policy|key-pair-id|hdnea|hdnts|auth[_-]?key|jwt)\1(\s*[:=]\s*)("[^"]*"|'[^']*'|[^\s,;&}]+)"""
    )
    private val urlCredentials = Regex("""(?i)(https?://)[^/@\s:]+:[^/@\s]+@""")

    fun redact(value: String): String {
        if (value.isEmpty()) return value
        return value
            .replace(urlCredentials) { it.groupValues[1] + "[REDACTED]@" }
            .replace(authorizationHeader) { it.groupValues[1] + ": [REDACTED]" }
            .replace(setCookieHeader) { it.groupValues[1] + ": [REDACTED]" }
            .replace(cookieHeader) { it.groupValues[1] + ": [REDACTED]" }
            .replace(sensitiveAssignment) {
                val keyQuote = it.groupValues[1]
                val key = it.groupValues[2]
                val separator = it.groupValues[3]
                val value = it.groupValues[4]
                val redactedValue = when {
                    value.startsWith("\"") -> "\"[REDACTED]\""
                    value.startsWith("'") -> "'[REDACTED]'"
                    else -> "[REDACTED]"
                }
                keyQuote + key + keyQuote + separator + redactedValue
            }
    }
}
