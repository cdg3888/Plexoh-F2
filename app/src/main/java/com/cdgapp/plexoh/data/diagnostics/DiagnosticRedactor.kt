package com.cdgapp.plexoh.data.diagnostics

/**
 * Redacts common credentials and session material before diagnostics are stored or exported.
 * Ordinary URLs and non-sensitive query parameters remain useful for troubleshooting.
 */
internal object DiagnosticRedactor {
    private val authorizationHeader = Regex("""(?i)\b(authorization|proxy-authorization)\s*[:=]\s*(?:(?:bearer|basic)\s+)?[^\s,;]+""")
    private val setCookieHeader = Regex("""(?i)\b(set-cookie)\s*[:=]\s*[^\r\n]*""")
    private val cookieHeader = Regex("""(?i)\b(cookie)\s*[:=]\s*[^\r\n]*""")
    private val sensitiveAssignment = Regex("""(?i)\b(password|passwd|pwd|token|access[_-]?token|refresh[_-]?token|id[_-]?token|auth[_-]?token|bearer[_-]?token|oauth[_-]?token|api[_-]?token|x-api-token|client[_-]?secret|secret|credential|credentials|ticket|session(?:[_-]?(?:id|token|key))?|sid|api[_-]?key|apikey|auth|(?:x-amz|x-goog)-[a-z0-9_-]+|sig|signature|policy|key-pair-id|hdnea|hdnts|auth[_-]?key|jwt)\b(\s*[:=]\s*)(?:"[^"]*"|'[^']*'|[^\s,;&]+)""")
    private val urlCredentials = Regex("""(?i)(https?://)[^/@\s:]+:[^/@\s]+@""")

    fun redact(value: String): String {
        if (value.isEmpty()) return value
        return value
            .replace(urlCredentials) { it.groupValues[1] + "[REDACTED]@" }
            .replace(authorizationHeader) { it.groupValues[1] + ": [REDACTED]" }
            .replace(setCookieHeader) { it.groupValues[1] + ": [REDACTED]" }
            .replace(cookieHeader) { it.groupValues[1] + ": [REDACTED]" }
            .replace(sensitiveAssignment) {
                it.groupValues[1] + it.groupValues[2] + "[REDACTED]"
            }
    }
}
