package com.cdgapp.plexoh.karaoke.data.ai

private val diagnosticUrlPattern = Regex("""(?i)\bhttps?://[^\s"'<>]+""")
private val diagnosticPathPattern = Regex("""(?:(?:/data/(?:user|user_de)/\d+/|/storage/emulated/0/|/sdcard/)[^\s"'<>]+|[A-Za-z]:\\[^\s"'<>]+)""")
private val diagnosticSecretPattern = Regex(
    """(?i)\b(cookie|set-cookie|authorization|proxy-authorization|token|access[_-]?token|refresh[_-]?token|api[_-]?key|x-api-key|x-auth-token|signature|sig)\b\s*[:=]\s*[^\s,;]+"""
)

internal fun sanitizeKaraokeDiagnosticText(value: String): String {
    return value
        .replace(diagnosticUrlPattern, "[URL]")
        .replace(diagnosticSecretPattern) { "${it.groupValues[1]}=[REDACTED]" }
        .replace(diagnosticPathPattern, "[RUTA_LOCAL]")
        .replace(Regex("""(?i)\bfile://\S+"""), "[RUTA_LOCAL]")
        .take(240)
}
