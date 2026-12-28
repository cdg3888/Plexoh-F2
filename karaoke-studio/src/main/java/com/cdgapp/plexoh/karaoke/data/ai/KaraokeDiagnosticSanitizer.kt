package com.cdgapp.plexoh.karaoke.data.ai

private val diagnosticUrlPattern = Regex("""(?i)\bhttps?://[^\s"'<>]+""")
private val diagnosticPathPattern = Regex("""(?:(?:/data/(?:user|user_de)/\d+/|/storage/emulated/0/|/sdcard/)[^\s"'<>]+|[A-Za-z]:\\[^\s"'<>]+)""")
private val diagnosticCookiePattern = Regex(
    """(?i)\b(cookie|set-cookie)\b\s*[:=]\s*([^\s;]+(?:\s*;\s*[^\s;]+)*)"""
)
private val diagnosticAuthorizationPattern = Regex(
    """(?i)\\b(authorization|proxy-authorization)\\b\\s*[:=]\\s*(?:[a-z]+\\s+)?[^\\s,;]+"""
)
private val diagnosticSecretPattern = Regex(
    """(?i)\b(token|access[_-]?token|refresh[_-]?token|api[_-]?key|x-api-key|x-auth-token|signature|sig)\b\s*[:=]\s*[^\s,;]+"""
)

internal fun sanitizeKaraokeDiagnosticText(value: String): String {
    return value
        .replace(diagnosticUrlPattern, "[URL]")
        .replace(diagnosticCookiePattern) { "${it.groupValues[1]}=[REDACTED]" }
        .replace(diagnosticAuthorizationPattern) { "${it.groupValues[1]}=[REDACTED]" }
        .replace(diagnosticSecretPattern) { "${it.groupValues[1]}=[REDACTED]" }
        .replace(diagnosticPathPattern, "[RUTA_LOCAL]")
        .replace(Regex("""(?i)\bfile://\S+"""), "[RUTA_LOCAL]")
        .take(240)
}
